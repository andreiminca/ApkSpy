package dev.apkjadx.cli;

import dev.apkjadx.core.*;
import jadx.api.JavaClass;
import java.awt.*;
import java.nio.file.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.*;
import org.fife.ui.rsyntaxtextarea.*;
import org.fife.ui.rtextarea.RTextScrollPane;
import com.github.difflib.*;
import java.io.*;

public final class Studio extends JFrame {
    public Studio(Path apk,String raw) {
        this(true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        load(apk,raw);
    }
    private final RSyntaxTextArea javaPane=area(), smali=area(), diff=area();
    private final JTextArea log=new JTextArea(7,80);
    private final JTabbedPane tabs=new JTabbedPane();
    private final JTextField search=new JTextField();
    private final DefaultListModel<JavaClass> list=new DefaultListModel<>();
    private final JList<JavaClass> classes=new JList<>(list);
    private final JComboBox<SourceView.Region> methods=new JComboBox<>();
    private final JLabel status=new JLabel("Open an APK to begin");
    private final JButton open=new JButton("Open APK"), preview=new JButton("Preview Smali"),
            apply=new JButton("Apply edit"), build=new JButton("Build & sign"), reset=new JButton("Discard edit");
    private IngestionPipeline.Result session;
    private SourceView view;
    private SourceView.Region current;
    private SourceView.Change pending;
    private boolean loading,busy;

    Studio() { this(true); }
    Studio(boolean visible) {
        super("ApkStudio   /   JADX + Apktool");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        var bar=new JPanel(new FlowLayout(FlowLayout.LEFT));
        methods.setPreferredSize(new Dimension(285,30));
        for(var c:new Component[]{open,methods,reset,preview,apply,build}) bar.add(c);
        add(bar,BorderLayout.NORTH);
        var left=new JPanel(new BorderLayout());
        left.setBorder(BorderFactory.createTitledBorder("Filter classes"));
        classes.setCellRenderer(new DefaultListCellRenderer(){
            public Component getListCellRendererComponent(JList<?> l,Object value,int i,boolean selected,boolean focus){
                var cls=(JavaClass)value;
                super.getListCellRendererComponent(l,cls.getName(),i,selected,focus);
                setToolTipText(cls.getRawName());
                return this;
            }
        });
        search.setToolTipText("Filter classes by name");
        left.add(search,BorderLayout.NORTH);
        left.add(new JScrollPane(classes));
        javaPane.setSyntaxEditingStyle(SyntaxConstants.SYNTAX_STYLE_JAVA);
        javaPane.setCodeFoldingEnabled(true);
        javaPane.setAutoIndentEnabled(true);
        log.setEditable(false);
        log.setFont(new Font(Font.MONOSPACED,Font.PLAIN,13));
        diff.setEditable(false);
        tabs.addTab("Smali",wrap("Selected method",smali));
        tabs.addTab("Changes",wrap("Unified diff",diff));
        var split=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,wrap("Java  /  Edit one method body",javaPane),tabs);
        split.setResizeWeight(.54);
        var all=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,left,split);
        all.setDividerLocation(230);
        var output=new JScrollPane(log);
        output.setBorder(BorderFactory.createTitledBorder("Build and compiler diagnostics"));
        var workspace=new JSplitPane(JSplitPane.VERTICAL_SPLIT,all,output);
        workspace.setResizeWeight(.80);
        workspace.setDividerLocation(540);
        add(workspace);
        status.setBorder(BorderFactory.createEmptyBorder(7,10,7,10));
        add(status,BorderLayout.SOUTH);
        smali.setEditable(false);
        open.addActionListener(e->open());
        listen(search,()->filter());
        classes.addListSelectionListener(e->{
            var c=classes.getSelectedValue();
            if(c==null || e.getValueIsAdjusting() || busy) return;
            work("Decompiling "+c.getFullName(),()->new SourceView(session.workspace(),c),v->{view=v;showSource(0);});
        });
        methods.addActionListener(e->{if(!loading) select((SourceView.Region)methods.getSelectedItem(),true);});
        javaPane.addCaretListener(e->{
            if(loading || busy || view==null || dirty()) return;
            for(var r:view.regions()) if(e.getDot()>=r.start() && e.getDot()<r.end()) {
                if(r!=current) select(r,false);
                Integer line=view.debugLine(javaPane.getDocument().getDefaultRootElement().getElementIndex(e.getDot())+1);
                smali.getHighlighter().removeAllHighlights();
                if(line!=null) {
                    String token=".line "+line+"\n";
                    int at=smali.getText().indexOf(token);
                    if(at>=0) try {
                        smali.getHighlighter().addHighlight(at,at+token.length(),DefaultHighlighter.DefaultPainter);
                        smali.setCaretPosition(at);
                    } catch(BadLocationException error) {report(error.toString());}
                }
                break;
            }
        });
        listen(javaPane,()->{if(!loading){
            if(pending!=null) {
                smali.setText(pending.oldBlock().text());
                diff.setText("");tabs.setSelectedIndex(0);
            }
            pending=null;controls();
        }});
        reset.addActionListener(e->showSource(methods.getSelectedIndex()));
        preview.addActionListener(e->{
            String edited=javaPane.getText();
            work("Compiling with javac and D8…",()->view.preview(current,edited),p->{
                pending=p;
                var before=p.oldBlock().text().lines().toList();
                var after=p.replacement().lines().toList();
                diff.setText(String.join("\n",UnifiedDiffUtils.generateUnifiedDiff("original","proposed",
                        before,DiffUtils.diff(before,after),3)));
                diff.setCaretPosition(0);
                tabs.setSelectedIndex(1);
                smali.setText(p.replacement());
                smali.setCaretPosition(0);
                status.setText("Review the proposed method, then click Apply edit");
            });
        });
        apply.addActionListener(e->{
            int i=methods.getSelectedIndex();
            work("Saving method…",()->{view.apply(pending);return i;},this::showSource);
        });
        build.addActionListener(e->work("Rebuilding, aligning and verifying…",()->new ApktoolFacade().sign(session.workspace()),p->{
            status.setText("Verified "+p);
            JOptionPane.showMessageDialog(this,new JTextField(p.toString()),"Signed debug APK",JOptionPane.INFORMATION_MESSAGE);
        }));
        controls();
        Rectangle screen=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1380,screen.width),Math.min(900,screen.height));
        workspace.setDividerLocation((int)(getHeight()*.70));
        addWindowListener(new java.awt.event.WindowAdapter(){
            public void windowClosed(java.awt.event.WindowEvent e){
                if(session!=null) try{session.close();}catch(Exception error){report(error.toString());}
            }
        });
        setLocationRelativeTo(null);
        setVisible(visible);
    }
    private static RSyntaxTextArea area(){
        var a=new RSyntaxTextArea();
        a.setFont(new Font(Font.MONOSPACED,Font.PLAIN,14));
        a.setTabSize(4);
        a.setMargin(new Insets(8,8,8,8));
        return a;
    }
    private static JScrollPane wrap(String title,RSyntaxTextArea a){
        var scroll=new RTextScrollPane(a);
        scroll.setBorder(BorderFactory.createTitledBorder(title));
        return scroll;
    }
    private static void listen(JTextComponent c,Runnable run){
        c.getDocument().addDocumentListener(new DocumentListener(){
            public void changedUpdate(DocumentEvent e){run.run();}
            public void insertUpdate(DocumentEvent e){run.run();}
            public void removeUpdate(DocumentEvent e){run.run();}
        });
    }
    private boolean dirty(){return view!=null && !view.source().equals(javaPane.getText());}
    private void controls(){
        boolean clean=!dirty() && !busy;
        open.setEnabled(clean);
        classes.setEnabled(clean);
        search.setEnabled(clean);
        methods.setEnabled(clean);
        javaPane.setEditable(!busy && current!=null);
        preview.setEnabled(!busy && dirty() && current!=null);
        apply.setEnabled(!busy && pending!=null);
        reset.setEnabled(!busy && dirty());
        build.setEnabled(clean && session!=null);
    }
    private void open(){
        var chooser=new JFileChooser();
        if(chooser.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION) return;
        load(chooser.getSelectedFile().toPath());
    }
    void load(Path apk){
        load(apk,"");
    }
    public void focusClass(String raw){
        if(busy || dirty() || raw.isEmpty()) return;
        search.setText("");
        for(int i=0;i<list.size();i++) if(list.get(i).getRawName().equals(raw)){
            classes.setSelectedIndex(i);classes.ensureIndexIsVisible(i);return;
        }
    }
    void load(Path apk,String raw){
        setTitle("ApkStudio  •  "+apk.getFileName());
        work("Decoding "+apk,()->{
            Path base=Files.createDirectories(Path.of(System.getProperty("user.home"),"ApkStudio"));
            return new IngestionPipeline().ingest(apk,Files.createTempDirectory(base,"project-"));
        },s->{
            if(session!=null) try{session.close();}catch(Exception error){report(error.toString());}
            session=s;view=null;current=null;pending=null;
            methods.removeAllItems();javaPane.setText("");smali.setText("");
            search.setText("");filter();
            status.setText(list.size()+" classes   /   "+s.workspace().root());
            SwingUtilities.invokeLater(()->{
                for(int i=0;i<list.size();i++) if(list.get(i).getRawName().equals(raw)){
                    classes.setSelectedIndex(i);classes.ensureIndexIsVisible(i);return;
                }
                search.requestFocusInWindow();
            });
        });
    }
    private void filter(){
        list.clear();
        if(session!=null) session.jadx().getClasses().stream()
                .filter(c->c.getFullName().toLowerCase().contains(search.getText().toLowerCase())
                        || c.getRawName().toLowerCase().contains(search.getText().toLowerCase())).forEach(list::addElement);
    }
    private void showSource(int index){
        loading=true;pending=null;
        javaPane.setText(view.source());
        methods.removeAllItems();
        view.regions().forEach(methods::addItem);
        loading=false;
        select(view.regions().isEmpty()?null:view.regions().get(Math.max(0,index)),true);
        controls();
    }
    private void select(SourceView.Region r,boolean jump){
        diff.setText("");tabs.setSelectedIndex(0);
        loading=true;
        current=r;
        methods.setSelectedItem(r);
        smali.setText("");
        status.setText("No editable method found");
        if(r!=null) try {
            var b=view.block(r);
            smali.setText(b.text());smali.setCaretPosition(0);
            if(jump) {
                javaPane.setCaretPosition(r.start()+1);
                methods.setToolTipText(r.id());
                SwingUtilities.invokeLater(()->{
                    if(current!=r || dirty()) return;
                    try {
                        Rectangle box=javaPane.modelToView2D(r.start()).getBounds();
                        box.x=0;box.y=Math.max(0,box.y-48);
                        box.height=javaPane.getVisibleRect().height;
                        javaPane.scrollRectToVisible(box);
                    } catch(BadLocationException error){report(error.toString());}
                });
            }
            status.setText(b.file()+"   /   lines "+b.firstLine()+"–"+b.lastLine());
        } catch(Exception e){current=null;status.setText(e.getMessage());}
        loading=false;controls();
    }
    private void report(String text) {
        SwingUtilities.invokeLater(()->{
            log.append(text+"\n");
            log.setCaretPosition(log.getDocument().getLength());
        });
    }
    private <T> void work(String label,Callable<T> action,Consumer<T> done){
        report(label);
        busy=true;controls();status.setText(label);
        new SwingWorker<T,Void>(){
            protected T doInBackground() throws Exception{
                ApktoolFacade.events.set(Studio.this::report);
                try{return action.call();}finally{ApktoolFacade.events.remove();}
            }
            protected void done(){
                try {done.accept(get());}
                catch(Exception e){
                    Throwable error=e.getCause()==null?e:e.getCause();
                    var trace=new StringWriter();
                    error.printStackTrace(new PrintWriter(trace));
                    report(trace.toString());
                    status.setText("Operation failed");
                    var log=new JTextArea(error.toString(),16,75);
                    log.setEditable(false);
                    if(isShowing()) JOptionPane.showMessageDialog(Studio.this,new JScrollPane(log),"ApkStudio",JOptionPane.ERROR_MESSAGE);
                    else error.printStackTrace();
                } finally {busy=false;controls();}
            }
        }.execute();
    }
}

package jadx.gui.ui;

import dev.apkjadx.core.CallGraphBuilder;
import dev.apkjadx.core.ControlFlowGraphBuilder;
import dev.apkjadx.core.FridaHookGenerator;
import dev.apkjadx.core.PhantomJarBuilder;
import dev.apkjadx.core.SmaliDeobfuscator;
import dev.apkjadx.core.SmaliPatcher;
import dev.apkjadx.core.SmaliPatcher.ReturnKind;
import dev.apkjadx.core.SmaliRegisterAnalyzer;
import dev.apkjadx.core.SnippetInjector;
import dev.apkjadx.core.SourceView.Region;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import java.util.regex.*;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.*;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.RTextScrollPane;
import jadx.gui.ui.codearea.ClassCodeContentPanel;
import jadx.gui.ui.codearea.AbstractCodeArea;

/** EDT only. Positions are offsets into the two displayed documents. */
final class LinkedSmali {
    private static final Pattern DIRECTIVE=Pattern.compile("(?m)^\\h*\\.(class|method|end method|line)\\b([^\\r\\n]*)");
    private record Range(int first,int end) {
        boolean contains(int offset){return first<=offset && offset<end;}
    }
    private record Pair(String id,Range java,Range smali,Map<Integer,Range> lines){}
    private final List<Pair> pairs=new ArrayList<>();
    private final RSyntaxTextArea code,right=new RSyntaxTextArea();
    private final ClassCodeContentPanel panel;
    private final JLabel title=new JLabel(" Smali • click a method in either pane");
    private final MouseAdapter click=new MouseAdapter(){
        public void mouseClicked(MouseEvent e){
            if(!SwingUtilities.isLeftMouseButton(e))return;
            var from=(RSyntaxTextArea)e.getSource();
            int off=from.viewToModel2D(e.getPoint());
            if(e.isControlDown()){
                if(from==right)goToDefinitionAt(off);
                return;
            }
            select(from==code,off);
        }
    };
    private boolean syncing;
    private final List<Object> regHighlights=new ArrayList<>();
    private final CaretListener caret=e->{
        if(syncing)return;
        select(e.getSource()!=right,e.getDot());
        if(e.getSource()==right)highlightRegisterUsageAtCaret();
    };
    @FunctionalInterface
    interface PatchRecorder {
        void onPatched(String kind, String methodId, int line, String newSmali);
    }

    private Object leftMark,rightMark;
    private boolean original;
    private final jadx.api.JavaClass cls;
    private final PatchRecorder onSmaliEdited;

    LinkedSmali(ClassCodeContentPanel panel,jadx.api.JavaClass cls,PatchRecorder onSmaliEdited){
        this.panel=panel;this.cls=cls;this.onSmaliEdited=onSmaliEdited;code=panel.getCodeArea();
        right.setName("linked-smali");
        right.setEditable(true);right.setSyntaxEditingStyle(AbstractCodeArea.SYNTAX_STYLE_SMALI);
        right.setFont(code.getFont());right.setSyntaxScheme(code.getSyntaxScheme());
        right.setBackground(code.getBackground());right.setForeground(code.getForeground());
        right.setHighlightCurrentLine(false);
        var holder=new JPanel(new BorderLayout());
        holder.setMinimumSize(new Dimension(180,100));
        title.setBorder(BorderFactory.createEmptyBorder(4,6,4,4));
        var top=new JPanel(new BorderLayout());
        top.add(title,BorderLayout.WEST);
        var tools=new JPanel(new FlowLayout(FlowLayout.RIGHT,3,2));
        var injectBtn=miniBtn("Inject Java...",e->injectJavaSnippet());
        injectBtn.setToolTipText("Inject Java snippet at current line (Ctrl+Shift+J)");
        var replaceBtn=miniBtn("Replace Method...",e->replaceMethodWithJava());
        replaceBtn.setToolTipText("Replace entire method body with Java (Ctrl+Shift+M)");
        var constBtn=miniBtn("Edit Const",e->editConstant());
        constBtn.setToolTipText("Edit string or numeric constant (Ctrl+Shift+E)");
        tools.add(injectBtn);
        tools.add(replaceBtn);
        tools.add(constBtn);
        tools.add(miniBtn("Invert Branch",e->patchLine(true)));
        tools.add(miniBtn("NOP",e->patchLine(false)));
        tools.add(miniBtn("Ret True",e->patchReturn(ReturnKind.TRUE)));
        tools.add(miniBtn("Ret False",e->patchReturn(ReturnKind.FALSE)));
        var fridaBtn=miniBtn("Frida Hook",e->copyFridaHook());
        fridaBtn.setToolTipText("Copy Frida JS hook for current method (Ctrl+Shift+F)");
        tools.add(fridaBtn);
        tools.add(miniBtn("Live Override...",e->liveOverrideMethod()));
        tools.add(miniBtn("CFG / Calls",e->showCfgAndCalls()));
        tools.add(miniBtn("Expand EXPR",e->expandInlineExpr()));
        tools.add(miniBtn("Simplify",e->simplifySmali()));
        tools.add(miniBtn("Apply Smali",e->applyCurrentSmali("Direct Smali",caretLine())));
        top.add(tools,BorderLayout.EAST);
        holder.add(top,BorderLayout.NORTH);
        holder.add(new RTextScrollPane(right));
        panel.getMainWindow().getEditorThemeManager().apply(right);
        var menu = new JPopupMenu();
        var injectItem = new JMenuItem("Inject Java Snippet at Line...");
        injectItem.addActionListener(e -> injectJavaSnippet());
        var replaceItem = new JMenuItem("Replace Method with Java...");
        replaceItem.addActionListener(e -> replaceMethodWithJava());
        var constItem = new JMenuItem("Edit Constant (String / Number)...");
        constItem.addActionListener(e -> editConstant());
        var invItem = new JMenuItem("Invert Branch (if-eqz ↔ if-nez)");
        invItem.addActionListener(e -> patchLine(true));
        var nopItem = new JMenuItem("NOP Instruction");
        nopItem.addActionListener(e -> patchLine(false));
        var retTrue = new JMenuItem("Force Return True (1)");
        retTrue.addActionListener(e -> patchReturn(ReturnKind.TRUE));
        var retFalse = new JMenuItem("Force Return False (0)");
        retFalse.addActionListener(e -> patchReturn(ReturnKind.FALSE));
        var retVoid = new JMenuItem("Force Return Void");
        retVoid.addActionListener(e -> patchReturn(ReturnKind.VOID));
        var applyItem = new JMenuItem("Apply Smali Patch");
        applyItem.addActionListener(e -> applyCurrentSmali("Direct Smali", caretLine()));
        var xrefItem = new JMenuItem("Find XREFs in APK...");
        xrefItem.addActionListener(e -> findSmaliXref());
        var fridaItem = new JMenuItem("Copy Frida Hook (Ctrl+Shift+F)");
        fridaItem.addActionListener(e -> copyFridaHook());
        menu.add(injectItem);
        menu.add(replaceItem);
        menu.add(constItem);
        menu.addSeparator();
        menu.add(invItem);
        menu.add(nopItem);
        menu.add(retTrue);
        menu.add(retFalse);
        menu.add(retVoid);
        menu.addSeparator();
        menu.add(applyItem);
        menu.addSeparator();
        menu.add(fridaItem);
        menu.add(xrefItem);
        right.setComponentPopupMenu(menu);
        bindShortcut(right,"control shift J","apkspy.injectJava",this::injectJavaSnippet);
        bindShortcut(right,"control shift M","apkspy.replaceMethod",this::replaceMethodWithJava);
        bindShortcut(right,"control shift E","apkspy.editConst",this::editConstant);
        bindShortcut(right,"control shift X","apkspy.findXrefs",this::findSmaliXref);
        bindShortcut(right,"control shift F","apkspy.copyFrida",this::copyFridaHook);
        code.addMouseListener(click);right.addMouseListener(click);
        code.addCaretListener(caret);right.addCaretListener(caret);
        panel.showSideBySide(holder);
    }
    private static void bindShortcut(JComponent comp,String stroke,String name,Runnable action){
        comp.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(stroke),name);
        comp.getActionMap().put(name,new AbstractAction(){
            @Override public void actionPerformed(ActionEvent e){action.run();}
        });
    }
    private static JButton miniBtn(String text,ActionListener al){
        var b=new JButton(text);
        b.setMargin(new Insets(1,6,1,6));
        b.setFocusable(false);
        b.addActionListener(al);
        return b;
    }
    private void patchLine(boolean invert){
        try{
            int line=right.getLineOfOffset(right.getCaretPosition());
            int s=right.getLineStartOffset(line),e=right.getLineEndOffset(line);
            String raw=right.getText().substring(s,e);
            String nl=raw.endsWith("\n")?"\n":"";
            String clean=nl.isEmpty()?raw:raw.substring(0,raw.length()-1);
            String patched=invert?SmaliPatcher.invertBranch(clean):SmaliPatcher.nopLine(clean);
            if(patched==null){
                title.setText(invert?" Smali • caret is not on an if-* branch":" Smali • caret is not on an instruction");
                return;
            }
            syncing=true;
            try{right.replaceRange(patched+nl,s,e);right.setCaretPosition(s);}finally{syncing=false;}
            applyCurrentSmali(invert?"Invert Branch":"NOP",line+1);
        }catch(Exception ignored){}
    }
    private void patchReturn(ReturnKind kind){
        int pos=right.getCaretPosition();
        for(Pair p:pairs){
            if(!p.smali.contains(pos))continue;
            try{
                String block=right.getText().substring(p.smali.first,p.smali.end);
                String patched=SmaliPatcher.forceMethodReturn(block,kind);
                if(patched==null)return;
                syncing=true;
                try{right.replaceRange(patched,p.smali.first,p.smali.end);right.setCaretPosition(p.smali.first);}finally{syncing=false;}
                applyCurrentSmali("Ret "+kind.name(),right.getLineOfOffset(p.smali.first)+1);
            }catch(Exception ignored){}
            return;
        }
        title.setText(" Smali • click inside a .method first");
    }
    private int caretLine(){
        try{return right.getLineOfOffset(right.getCaretPosition())+1;}catch(Exception e){return 0;}
    }
    private void showCfgAndCalls(){
        int pos=right.getCaretPosition();
        for(Pair p:pairs){
            if(!p.smali.contains(pos))continue;
            String block=right.getText().substring(p.smali.first,p.smali.end);
            var cfg=ControlFlowGraphBuilder.build(block);
            var cg=new CallGraphBuilder();
            cg.indexClass(cls.getRawName(),right.getText());
            String fullId=cls.getRawName()+"->"+p.id;
            int methodStartLine=1;
            try{methodStartLine=right.getLineOfOffset(p.smali.first)+1;}catch(Exception ignored){}
            final int baseLine=methodStartLine;
            new CfgGraphDialog(panel,p.id,cfg,cg,fullId,relLine->{
                try{
                    int targetLine=Math.max(0,baseLine+relLine-2);
                    int off=right.getLineStartOffset(Math.min(targetLine,Math.max(0,right.getLineCount()-1)));
                    right.setCaretPosition(off);
                    right.requestFocusInWindow();
                }catch(Exception ignored){}
            }).setVisible(true);
            return;
        }
        title.setText(" Smali • click inside a .method first");
    }
    private void goToDefinitionAt(int offset){
        try{
            int line=right.getLineOfOffset(offset);
            int s=right.getLineStartOffset(line),e=right.getLineEndOffset(line);
            String row=right.getText(s,e-s);
            int col=Math.max(0,Math.min(row.length(),offset-s));
            Matcher m=Pattern.compile("L([A-Za-z0-9_/$]+);(?:->([A-Za-z0-9_$<>]+)(?:\\([^)]*\\)[^\\s,;]*)?)?").matcher(row);
            String rawCls=null,mthName=null;
            while(m.find()){
                if(col>=m.start() && col<=m.end()){
                    rawCls=m.group(1).replace('/','.');
                    mthName=m.group(2);
                    break;
                }
                if(rawCls==null){
                    rawCls=m.group(1).replace('/','.');
                    mthName=m.group(2);
                }
            }
            if(rawCls==null)return;
            var mw=panel.getMainWindow();
            var decompiler=mw.getWrapper().getCurrentDecompiler().orElse(null);
            if(decompiler==null)return;
            for(var jc:decompiler.getClassesWithInners()){
                if(jc.getRawName().equals(rawCls)){
                    if(mthName!=null){
                        for(var jm:jc.getMethods()){
                            if(jm.getName().equals(mthName)){
                                var node=mw.getCacheObject().getNodeCache().makeFrom(jm);
                                mw.getTabsController().codeJump(node);
                                return;
                            }
                        }
                    }
                    var node=mw.getCacheObject().getNodeCache().makeFrom(jc);
                    mw.getTabsController().codeJump(node);
                    return;
                }
            }
            title.setText(" Smali • external/SDK class: "+rawCls);
        }catch(Exception ignored){}
    }
    private void copyFridaHook(){
        int pos=right.getCaretPosition();
        for(Pair p:pairs){
            if(!p.smali.contains(pos))continue;
            try{
                String block=right.getText().substring(p.smali.first,p.smali.end);
                int nl=block.indexOf('\n');
                String header=nl>0?block.substring(0,nl).trim():block.trim();
                String hook=FridaHookGenerator.fromSmaliMethod(cls.getRawName(),header);
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(hook),null);
                title.setText(" Smali • Frida hook copied for "+p.id);
            }catch(Exception ex){
                JOptionPane.showMessageDialog(panel,"Failed to generate Frida hook: "+ex.getMessage(),"Frida Hook",JOptionPane.ERROR_MESSAGE);
            }
            return;
        }
        title.setText(" Smali • click inside a .method first");
    }
    private String methodAtCaret(){
        int pos=right.getCaretPosition();
        for(Pair p:pairs)if(p.smali.contains(pos))return p.id;
        return "";
    }
    private void applyCurrentSmali(String kind,int line){
        if(onSmaliEdited!=null) onSmaliEdited.onPatched(kind,methodAtCaret(),line,right.getText().replace("\r\n","\n"));
    }
    private void editConstant(){
        try{
            int line=right.getLineOfOffset(right.getCaretPosition());
            int s=right.getLineStartOffset(line),e=right.getLineEndOffset(line);
            String raw=right.getText().substring(s,e);
            String nl=raw.endsWith("\n")?"\n":"";
            String clean=nl.isEmpty()?raw:raw.substring(0,raw.length()-1);
            String cur=SmaliPatcher.extractConstant(clean);
            if(cur==null){
                title.setText(" Smali • caret is not on a const-string or const line");
                return;
            }
            String next=JOptionPane.showInputDialog(panel,"New constant value:",cur);
            if(next==null)return;
            String patched=SmaliPatcher.editConstant(clean,next);
            if(patched==null){
                JOptionPane.showMessageDialog(panel,"Invalid constant format.","Edit Constant",JOptionPane.WARNING_MESSAGE);
                return;
            }
            syncing=true;
            try{right.replaceRange(patched+nl,s,e);right.setCaretPosition(s);}finally{syncing=false;}
            applyCurrentSmali("Edit Const",line+1);
        }catch(Exception ignored){}
    }
    private void injectJavaSnippet(){
        int caretLine;
        try{ caretLine=right.getLineOfOffset(right.getCaretPosition()); }
        catch(Exception ex){ return; }

        String currentSmali=right.getText().replace("\r\n","\n");
        String methodHeader="";
        String[] allLines=currentSmali.split("\n",-1);
        for(int i=Math.min(caretLine,allLines.length-1);i>=0;i--){
            if(allLines[i].trim().startsWith(".method ")){ methodHeader=allLines[i].trim(); break; }
            if(allLines[i].trim().equals(".end method") && i<caretLine) break;
        }
        var ctx=SnippetInjector.parseMethodHeader(methodHeader);
        String defaultArg=ctx.params().isEmpty()?"\"HIT\"":"\"\" + "+ctx.params().get(0).reg();

        var dlg=new JDialog(SwingUtilities.getWindowAncestor(panel),"Inject Java Snippet at Smali Line "+(caretLine+1),Dialog.ModalityType.APPLICATION_MODAL);
        var templates=new JComboBox<>(new String[]{
                "Log.i(\"ApkSpy\", ...)",
                "Log Stacktrace",
                "System.out.println",
                "Throw RuntimeException"
        });
        var editor=new JTextArea("android.util.Log.i(\"ApkSpy\", " + defaultArg + ");", 8, 54);
        editor.setFont(code.getFont());
        templates.addActionListener(e->{
            switch(templates.getSelectedIndex()){
                case 0 -> editor.setText("android.util.Log.i(\"ApkSpy\", " + defaultArg + ");");
                case 1 -> editor.setText("android.util.Log.w(\"ApkSpy\", android.util.Log.getStackTraceString(new Exception(\"TRACE\")));");
                case 2 -> editor.setText("System.out.println(\"ApkSpy: \" + " + defaultArg + ");");
                case 3 -> editor.setText("if (true) throw new RuntimeException(\"Blocked by ApkSpy\");");
            }
        });
        var injectBtn=new JButton("Compile & Inject");
        var cancelBtn=new JButton("Cancel");
        cancelBtn.addActionListener(e->dlg.dispose());
        injectBtn.addActionListener(e->{
            String body=editor.getText();
            injectBtn.setEnabled(false);
            injectBtn.setText("Compiling…");
            new Thread(()->{
                try{
                    java.nio.file.Path phantom=resolvePhantomJar();
                    var snip=SnippetInjector.compileContextSnippet(body,ctx,phantom);
                    String current=right.getText().replace("\r\n","\n");
                    String patched=SnippetInjector.spliceIntoClass(current,caretLine,snip);
                    SwingUtilities.invokeLater(()->{
                        syncing=true;
                        try{right.setText(patched);right.setCaretPosition(0);}finally{syncing=false;}
                        applyCurrentSmali("Inject Java",caretLine+1);
                        dlg.dispose();
                    });
                }catch(Exception ex){
                    SwingUtilities.invokeLater(()->{
                        injectBtn.setEnabled(true);
                        injectBtn.setText("Compile & Inject");
                        JOptionPane.showMessageDialog(dlg,ex.getMessage(),"Snippet Compile Error",JOptionPane.ERROR_MESSAGE);
                    });
                }
            },"apkspy-snippet").start();
        });
        var top=new JPanel(new BorderLayout(4,4));
        var tmplRow=new JPanel(new FlowLayout(FlowLayout.LEFT,6,2));
        tmplRow.add(new JLabel("Template:"));tmplRow.add(templates);
        var ctxLabel=new JLabel(" Params: " + ctx.summary());
        top.add(tmplRow,BorderLayout.NORTH);
        top.add(ctxLabel,BorderLayout.SOUTH);
        var btns=new JPanel(new FlowLayout(FlowLayout.RIGHT,6,4));
        btns.add(cancelBtn);btns.add(injectBtn);
        var root=new JPanel(new BorderLayout(6,6));
        root.setBorder(BorderFactory.createEmptyBorder(8,10,8,10));
        root.add(top,BorderLayout.NORTH);
        root.add(new JScrollPane(editor),BorderLayout.CENTER);
        root.add(btns,BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.pack();
        dlg.setLocationRelativeTo(panel);
        dlg.setVisible(true);
    }

    private void replaceMethodWithJava(){
        int caretLine;
        try{ caretLine=right.getLineOfOffset(right.getCaretPosition()); }
        catch(Exception ex){ return; }

        String currentSmali=right.getText().replace("\r\n","\n");
        String[] allLines=currentSmali.split("\n",-1);
        String methodHeader="";
        int mLine=caretLine;
        for(int i=Math.min(caretLine,allLines.length-1);i>=0;i--){
            if(allLines[i].trim().startsWith(".method ")){ methodHeader=allLines[i].trim(); mLine=i; break; }
            if(allLines[i].trim().equals(".end method") && i<caretLine) break;
        }
        if(methodHeader.isEmpty()){
            title.setText(" Smali • click inside a .method first");
            return;
        }
        var ctx=SnippetInjector.parseMethodHeader(methodHeader);
        String retType=SnippetInjector.returnTypeFromHeader(methodHeader);
        String defaultBody=switch(retType){
            case "void" -> "android.util.Log.i(\"ApkSpy\", \"Replaced method\");";
            case "boolean" -> "return true;";
            case "String" -> "return \"ApkSpy\";";
            case "Object", "CharSequence" -> "return null;";
            default -> "return 0;";
        };

        var dlg=new JDialog(SwingUtilities.getWindowAncestor(panel),"Replace Method with Java",Dialog.ModalityType.APPLICATION_MODAL);
        var headerLbl=new JLabel("<html><b>Signature:</b> " + methodHeader + "<br><b>Return:</b> " + retType + " &nbsp;|&nbsp; <b>Params:</b> " + ctx.summary() + "</html>");
        headerLbl.setBorder(BorderFactory.createEmptyBorder(2,2,6,2));
        var editor=new JTextArea(defaultBody, 10, 58);
        editor.setFont(code.getFont());

        var replaceBtn=new JButton("Compile & Replace Method");
        var cancelBtn=new JButton("Cancel");
        cancelBtn.addActionListener(e->dlg.dispose());
        final String targetHeader=methodHeader;
        final int patchLine=mLine+1;
        replaceBtn.addActionListener(e->{
            String body=editor.getText();
            replaceBtn.setEnabled(false);
            replaceBtn.setText("Compiling…");
            new Thread(()->{
                try{
                    java.nio.file.Path phantom=resolvePhantomJar();
                    String current=right.getText().replace("\r\n","\n");
                    String patched=SnippetInjector.replaceMethodWithJava(current,targetHeader,body,phantom);
                    SwingUtilities.invokeLater(()->{
                        syncing=true;
                        try{right.setText(patched);right.setCaretPosition(0);}finally{syncing=false;}
                        applyCurrentSmali("Replace Method",patchLine);
                        dlg.dispose();
                    });
                }catch(Exception ex){
                    SwingUtilities.invokeLater(()->{
                        replaceBtn.setEnabled(true);
                        replaceBtn.setText("Compile & Replace Method");
                        JOptionPane.showMessageDialog(dlg,ex.getMessage(),"Replace Method Error",JOptionPane.ERROR_MESSAGE);
                    });
                }
            },"apkspy-replace-mth").start();
        });

        var btns=new JPanel(new FlowLayout(FlowLayout.RIGHT,6,4));
        btns.add(cancelBtn);btns.add(replaceBtn);
        var root=new JPanel(new BorderLayout(6,6));
        root.setBorder(BorderFactory.createEmptyBorder(8,10,8,10));
        root.add(headerLbl,BorderLayout.NORTH);
        root.add(new JScrollPane(editor),BorderLayout.CENTER);
        root.add(btns,BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.pack();
        dlg.setLocationRelativeTo(panel);
        dlg.setVisible(true);
    }
    private void findSmaliXref(){
        var mw=panel.getMainWindow();
        try{
            int pos=right.getCaretPosition();
            int line=right.getLineOfOffset(pos);
            String row=right.getText().substring(right.getLineStartOffset(line),right.getLineEndOffset(line));
            String sel=right.getSelectedText();
            String token=(sel!=null && !sel.isBlank())?sel.trim():extractSmaliToken(row,pos-right.getLineStartOffset(line));
            if(token!=null && token.startsWith("L") && token.contains(";")){
                var node=resolveSmaliNode(token);
                if(node!=null){
                    jadx.gui.ui.dialog.UsageDialog.open(mw,node);
                    return;
                }
            }
            if(row.trim().startsWith(".method ")){
                String mthId=row.trim().substring(row.trim().lastIndexOf(' ')+1);
                var node=resolveMethodOnClass(cls,mthId);
                if(node!=null){
                    jadx.gui.ui.dialog.UsageDialog.open(mw,node);
                    return;
                }
            }
            var strMatch=Pattern.compile("\"([^\"]+)\"").matcher(row);
            String query=(sel!=null && !sel.isBlank())?sel.trim():(strMatch.find()?strMatch.group(1):token);
            if(query!=null && !query.isBlank()) jadx.gui.ui.dialog.SearchDialog.searchText(mw,query);
        }catch(Exception ignored){}
    }
    private static String extractSmaliToken(String row,int col){
        int l=Math.min(Math.max(0,col),row.length()),r=l;
        while(l>0 && !Character.isWhitespace(row.charAt(l-1)) && row.charAt(l-1)!=',' && row.charAt(l-1)!='{')l--;
        while(r<row.length() && !Character.isWhitespace(row.charAt(r)) && row.charAt(r)!=',' && row.charAt(r)!='}')r++;
        return row.substring(l,r).trim();
    }
    private jadx.gui.treemodel.JNode resolveSmaliNode(String token){
        var decompiler=panel.getMainWindow().getWrapper().getCurrentDecompiler().orElse(null);
        if(decompiler==null)return null;
        int arrow=token.indexOf("->");
        String desc=arrow>0?token.substring(0,arrow):token;
        if(!desc.startsWith("L") || !desc.endsWith(";"))return null;
        String rawName=desc.substring(1,desc.length()-1).replace('/','.');
        var targetCls=decompiler.searchJavaClassByOrigFullName(rawName.replace('$','.'));
        if(targetCls==null)targetCls=decompiler.searchJavaClassByOrigFullName(rawName);
        if(targetCls==null)return null;
        var cache=panel.getMainWindow().getCacheObject().getNodeCache();
        if(arrow<0)return cache.makeFrom(targetCls);
        String member=token.substring(arrow+2);
        if(member.contains("("))return resolveMethodOnClass(targetCls,member);
        String fldName=member.contains(":")?member.substring(0,member.indexOf(':')):member;
        for(var f:targetCls.getFields()){
            if(f.getFieldNode().getFieldInfo().getShortId().equals(member) || f.getName().equals(fldName))
                return cache.makeFrom(f);
        }
        return cache.makeFrom(targetCls);
    }
    private jadx.gui.treemodel.JNode resolveMethodOnClass(jadx.api.JavaClass targetCls,String shortId){
        var cache=panel.getMainWindow().getCacheObject().getNodeCache();
        for(var m:targetCls.getMethods()){
            if(m.getMethodNode().getMethodInfo().getShortId().equals(shortId))return cache.makeFrom(m);
        }
        return null;
    }
    void close(){
        clear();code.removeMouseListener(click);right.removeMouseListener(click);
        code.removeCaretListener(caret);right.removeCaretListener(caret);
        panel.showSideBySide(null);
    }
    void invalidateMap(){
        title.setText(" Smali • editing (syncing…)");
    }
    void loading(){
        clear();pairs.clear();title.setText(" Smali • loading…");
    }
    void display(String text,List<Region> regions,boolean original){
        this.original=original;
        clear();pairs.clear();
        syncing=true;
        try {
            right.setText(text);right.setCaretPosition(0);right.discardAllEdits();
        } finally {
            syncing=false;
        }
        String source=code.getText();
        Map<String,Range> methods=new HashMap<>();
        for(Region r:regions){
            int start=source.lastIndexOf('\n',r.start())+1;
            if(r.end()<=source.length())methods.put(r.id(),new Range(start,r.end()));
        }
        String id=null;
        int begin=0;
        Map<Integer,Range> lines=new HashMap<>();
        Set<Integer> duplicate=new HashSet<>();
        boolean owner=true;
        var matcher=DIRECTIVE.matcher(text);
        while(matcher.find()){
            String value=matcher.group(2).trim();
            switch(matcher.group(1)){
                case "class" -> owner=value.endsWith("L"+cls.getRawName().replace('.','/')+";");
                case "method" -> {
                    id=value.substring(value.lastIndexOf(' ')+1);
                    begin=matcher.start();lines=new HashMap<>();duplicate.clear();
                }
                case "line" -> {
                    try {
                        int n=Integer.parseInt(value);
                        if(lines.put(n,new Range(matcher.start(),matcher.end()))!=null)duplicate.add(n);
                    }catch(NumberFormatException ignored){}
                }
                case "end method" -> {
                    if(owner && methods.containsKey(id)){
                        duplicate.forEach(lines::remove);
                        pairs.add(new Pair(id,methods.get(id),new Range(begin,matcher.end()),lines));
                    }
                    id=null;
                }
            }
        }
        title.setText(" Smali • "+pairs.size()+" linked methods");
        select(true,code.getCaretPosition());
    }
    private void clear(){
        if(leftMark!=null)code.getHighlighter().removeHighlight(leftMark);
        if(rightMark!=null)right.getHighlighter().removeHighlight(rightMark);
        leftMark=rightMark=null;
    }
    private void select(boolean fromJava,int pos){
        clear();
        for(Pair p:pairs){
            if(!(fromJava?p.java:p.smali).contains(pos))continue;
            Range left=p.java,smali=p.smali;
            try {
                if(original){
                    int first=code.getLineOfOffset(left.first),last=code.getLineOfOffset(left.end-1);
                    int best=-1;
                    Integer line=null;
                    if(fromJava)line=cls.getSourceLine(code.getLineOfOffset(pos)+1);
                    else for(var entry:p.lines.entrySet()){
                        int at=entry.getValue().first;
                        if(at<=pos && at>best){best=at;line=entry.getKey();}
                    }
                    if(line!=null && p.lines.containsKey(line)){
                        int matched=-1;
                        for(int i=first;i<=last;i++)if(line.equals(cls.getSourceLine(i+1))){
                            if(matched!=-1){matched=-1;break;}
                            matched=i;
                        }
                        if(matched!=-1){
                            left=new Range(code.getLineStartOffset(matched),Math.min(left.end,code.getLineEndOffset(matched)));
                            int start=p.lines.get(line).first;
                            int end=p.smali.end;
                            for(Range other:p.lines.values())if(other.first>start)end=Math.min(end,other.first);
                            smali=new Range(start,end);
                        }
                    }
                }
                var paint=new DefaultHighlighter.DefaultHighlightPainter(
                        code.getBackground().getRed()>128?new Color(184,224,255):new Color(44,79,105));
                leftMark=code.getHighlighter().addHighlight(left.first,left.end,paint);
                rightMark=right.getHighlighter().addHighlight(smali.first,smali.end,paint);
                title.setText(" Smali • "+p.id+(original?"":" (updated)"));
                title.setToolTipText(p.id);
                var target=fromJava?right:code;
                var box=target.modelToView2D((fromJava?smali:left).first);
                if(box!=null){
                    int viewH=Math.max(100,target.getVisibleRect().height);
                    target.scrollRectToVisible(new Rectangle(0,Math.max(0,(int)box.getY()-viewH/3),1,viewH));
                }
            }catch(BadLocationException ex){clear();title.setText(" Smali • mapping out of date");}
            return;
        }
    }

    private void highlightRegisterUsageAtCaret(){
        for(Object tag:regHighlights)right.getHighlighter().removeHighlight(tag);
        regHighlights.clear();
        try{
            int pos=right.getCaretPosition();
            int line=right.getLineOfOffset(pos);
            int ls=right.getLineStartOffset(line),le=right.getLineEndOffset(line);
            String row=right.getText(ls,le-ls);
            int col=Math.max(0,Math.min(row.length(),pos-ls));
            Matcher m=Pattern.compile("\\b([vp]\\d+)\\b").matcher(row);
            String reg=null;
            while(m.find()){
                if(col>=m.start() && col<=m.end()){reg=m.group(1);break;}
            }
            if(reg==null)return;
            Pair active=null;
            for(Pair p:pairs)if(p.smali.contains(pos)){active=p;break;}
            if(active==null)return;
            String block=right.getText().substring(active.smali.first,active.smali.end);
            var accesses=SmaliRegisterAnalyzer.analyzeRegister(block,reg);
            int baseLine=right.getLineOfOffset(active.smali.first);
            var writePaint=new DefaultHighlighter.DefaultHighlightPainter(new Color(0x1B4332));
            var readPaint=new DefaultHighlighter.DefaultHighlightPainter(new Color(0x1E3A5F));
            int writes=0,reads=0;
            for(var acc:accesses){
                int absLine=baseLine+acc.lineIndex();
                if(absLine<0 || absLine>=right.getLineCount())continue;
                int s=right.getLineStartOffset(absLine),e=right.getLineEndOffset(absLine);
                regHighlights.add(right.getHighlighter().addHighlight(s,e,acc.write()?writePaint:readPaint));
                if(acc.write())writes++;else reads++;
            }
            title.setText(" Smali • Reg "+reg+" (W="+writes+", R="+reads+")");
        }catch(Exception ignored){}
    }

    private void expandInlineExpr(){
        String current=right.getText().replace("\r\n","\n");
        if(!current.contains("EXPR ")){
            JOptionPane.showMessageDialog(panel,"Type an 'EXPR <java>;' line inside any .method in the Smali pane first.","Expand EXPR",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        new Thread(()->{
            try{
                java.nio.file.Path phantom=resolvePhantomJar();
                String expanded=SmaliRegisterAnalyzer.expandInlineExpr(current,phantom);
                SwingUtilities.invokeLater(()->{
                    syncing=true;
                    try{right.setText(expanded);right.setCaretPosition(0);}finally{syncing=false;}
                    applyCurrentSmali("Expand EXPR",caretLine());
                });
            }catch(Exception ex){
                SwingUtilities.invokeLater(()->JOptionPane.showMessageDialog(panel,ex.getMessage(),"Expand EXPR Error",JOptionPane.ERROR_MESSAGE));
            }
        },"apkspy-expr").start();
    }

    private void simplifySmali(){
        String current=right.getText().replace("\r\n","\n");
        var res=SmaliDeobfuscator.simplify(current);
        if(res.removedNops()==0 && res.removedDeadGotos()==0){
            JOptionPane.showMessageDialog(panel,"No redundant nop or fallthrough goto instructions found in this class.","Simplify Smali",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        syncing=true;
        try{right.setText(res.smali());right.setCaretPosition(0);}finally{syncing=false;}
        applyCurrentSmali("Simplify ("+res.removedNops()+" nop, "+res.removedDeadGotos()+" goto)",caretLine());
    }

    private java.nio.file.Path resolvePhantomJar() throws java.io.IOException {
        var mw=panel.getMainWindow();
        var apktoolDir=mw.getApktoolDir();
        if(apktoolDir!=null) return PhantomJarBuilder.buildCached(apktoolDir);
        var decompiler=mw.getWrapper().getCurrentDecompiler().orElse(null);
        return PhantomJarBuilder.buildCached(decompiler);
    }

    private void liveOverrideMethod(){
        int pos=right.getCaretPosition();
        for(Pair p:pairs){
            if(!p.smali.contains(pos))continue;
            String[] choices={"true","false","null","0","\"ApkSpy\""};
            String expr=(String)JOptionPane.showInputDialog(panel,
                    "Choose live Frida return value override for "+p.id+" (no APK rebuild needed):",
                    "Live Method Override (Frida)",JOptionPane.QUESTION_MESSAGE,null,choices,choices[0]);
            if(expr==null)return;
            String script=FridaHookGenerator.overrideReturn(cls.getRawName(),".method public "+p.id,expr);
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(script),null);
            var area=new JTextArea(script,10,64);
            area.setFont(new Font(Font.MONOSPACED,Font.PLAIN,12));
            JOptionPane.showMessageDialog(panel,new JScrollPane(area),
                    "Live Override Script Copied to Clipboard",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        title.setText(" Smali • click inside a .method first");
    }
}

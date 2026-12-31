package jadx.gui.ui;

import dev.apkjadx.core.*;
import jadx.api.JavaClass;
import jadx.gui.ui.codearea.ClassCodeContentPanel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.io.IOException;
import java.nio.file.*;
import java.util.HashMap;
import java.util.Locale;
import java.util.concurrent.*;
import javax.swing.*;
import javax.swing.event.*;

/** One serialized writer per project. Only the EDT touches Swing components. */
public final class InlinePatches {
    private final MainWindow window;
    private final HashMap<String,Draft> drafts=new HashMap<>();
    private final PatchManager patchManager=new PatchManager();
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"apkstudio-compiler");t.setDaemon(true);return t;
    });
    private final ExecutorService viewer=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"apkstudio-smali-view");t.setDaemon(true);return t;
    });
    private volatile int generation;
    private volatile Workspace workspace;
    Path getApktoolDir(){Workspace w=workspace;return w!=null?w.apktoolDir():null;}
    private volatile boolean workspaceSkipResources;
    private boolean building;
    private Path output;
    private final StringBuilder buildLog=new StringBuilder();
    private long taskStartMs;
    private String taskStep="Ready";
    final JLabel progress=new JLabel();
    final JPanel taskBar=new JPanel(new BorderLayout(10,0));
    private final JLabel taskLabel=new JLabel("Ready");
    private final JProgressBar taskProgress=new JProgressBar(0,100);
    private final Timer taskTimer=new Timer(1000,e->refreshTaskBar());
    final Action buildAction=new AbstractAction("Build & Sign"){
        public void actionPerformed(ActionEvent event){build();}
    };
    final Action outputAction=new AbstractAction("Show signed APK"){
        public void actionPerformed(ActionEvent event){
            try {Desktop.getDesktop().open(output.getParent().toFile());}
            catch(Exception e){JOptionPane.showMessageDialog(window,e.toString());}
        }
    };
    final Action installAction=new AbstractAction("Install on ADB device..."){
        public void actionPerformed(ActionEvent event){
            Path target=output!=null?output:apk();
            if(target!=null)installViaAdb(target,null);
        }
    };
    final Action deployAction=new AbstractAction("Patch → Run → Logcat"){
        public void actionPerformed(ActionEvent event){deployAndLogcat();}
    };
    final Action buildLogAction=new AbstractAction("View Build Log"){
        public void actionPerformed(ActionEvent event){showBuildLog();}
    };

    InlinePatches(MainWindow window){
        this.window=window;
        buildAction.putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke("control shift B"));
        deployAction.putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke("control shift R"));
        buildAction.setEnabled(false);
        outputAction.setEnabled(false);
        installAction.setEnabled(false);
        deployAction.setEnabled(false);
        taskBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1,0,0,0,UIManager.getColor("Separator.foreground")),
                BorderFactory.createEmptyBorder(3,10,3,10)));
        taskProgress.setPreferredSize(new Dimension(180,14));
        taskProgress.setStringPainted(true);
        taskProgress.setVisible(false);
        taskBar.add(taskLabel,BorderLayout.CENTER);
        taskBar.add(taskProgress,BorderLayout.EAST);
    }
    private Path apk(){
        var inputs=window.getProject().getFilePaths();
        if(inputs.size()!=1 || !inputs.get(0).toString().toLowerCase(Locale.ROOT).endsWith(".apk"))return null;
        return inputs.get(0).toAbsolutePath();
    }
    public PatchManager getPatchManager(){return patchManager;}
    void refreshClassFromPatches(String rawClassName){
        Draft d=drafts.get(rawClassName);
        if(d==null)return;
        String base=d.initialSmali!=null?d.initialSmali:d.cls.getSmali().replace("\r\n","\n");
        d.smali=patchManager.computeEffectiveSmali(rawClassName, base);
        d.showSmali();
        d.syncSplit();
        d.status.setText(d.smali==null?"Reverted to original Smali":"Active Smali updated from Patch Manager");
        update();
    }
    void reset(){
        generation++;
        drafts.values().forEach(d->d.timer.stop());
        drafts.clear();patchManager.clear();workspace=null;output=null;building=false;
        taskTimer.stop();taskProgress.setVisible(false);taskLabel.setText("Ready");
        progress.setText("");buildAction.setEnabled(false);outputAction.setEnabled(false);installAction.setEnabled(false);deployAction.setEnabled(false);
    }
    private synchronized void appendBuildLog(String msg){
        if(msg==null || msg.isBlank())return;
        if(buildLog.length()>200_000)buildLog.delete(0,buildLog.length()-150_000);
        buildLog.append(msg);
        if(!msg.endsWith("\n"))buildLog.append('\n');
    }
    private synchronized String getBuildLogText(){
        return buildLog.length()==0?"No build/compile/deploy output recorded yet in this session.":buildLog.toString();
    }
    private void showBuildLog(){
        var area=new JTextArea(getBuildLogText(),24,96);
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED,Font.PLAIN,12));
        area.setCaretPosition(area.getDocument().getLength());
        var copyBtn=new JButton("Copy Log");
        copyBtn.addActionListener(e->{
            area.selectAll();area.copy();
        });
        var clearBtn=new JButton("Clear");
        clearBtn.addActionListener(e->{
            synchronized(InlinePatches.this){buildLog.setLength(0);}
            area.setText("");
        });
        var panel=new JPanel(new BorderLayout(6,6));
        panel.add(new JScrollPane(area),BorderLayout.CENTER);
        var btns=new JPanel(new FlowLayout(FlowLayout.RIGHT,6,0));
        btns.add(copyBtn);btns.add(clearBtn);
        panel.add(btns,BorderLayout.SOUTH);
        JOptionPane.showMessageDialog(window,panel,"ApkSpy — Build & Tool Log (javac / d8 / apktool / adb)",JOptionPane.PLAIN_MESSAGE);
    }
    private void startTask(String step, int pct){
        taskStartMs=System.currentTimeMillis();
        taskStep=step;
        taskProgress.setVisible(true);
        taskProgress.setIndeterminate(pct<0);
        if(pct>=0)taskProgress.setValue(pct);
        taskTimer.start();
        refreshTaskBar();
    }
    private void updateTask(String step, int pct){
        SwingUtilities.invokeLater(()->{
            if(!building && !taskTimer.isRunning())return;
            taskStep=step;
            if(pct>=0){taskProgress.setIndeterminate(false);taskProgress.setValue(pct);}
            refreshTaskBar();
        });
    }
    private void finishTask(String summary){
        taskTimer.stop();
        taskProgress.setIndeterminate(false);
        taskProgress.setVisible(false);
        long sec=Math.max(1,(System.currentTimeMillis()-taskStartMs)/1000);
        taskLabel.setText(summary+" ("+sec+"s)");
    }
    private void refreshTaskBar(){
        long sec=(System.currentTimeMillis()-taskStartMs)/1000;
        taskLabel.setText(taskStep+" ("+sec+"s)");
    }
    void update(){
        var dirty=drafts.values().stream().filter(d->d.pending).findFirst();
        buildAction.setEnabled(!building && dirty.isEmpty() && apk()!=null);
        outputAction.setEnabled(output!=null);
        installAction.setEnabled(!building && (output!=null || apk()!=null));
        deployAction.setEnabled(!building && dirty.isEmpty() && apk()!=null);
        progress.setText(building?"  Building…":dirty.map(d->"  "+d.cls.getName()+(d.error==null?" • syncing…":" • check Code")).orElse(""));
        drafts.values().forEach(d->{if(d.panel!=null)d.panel.getCodeArea().setEditable(!building);});
    }
    private Workspace prepare(Path input,int session) throws Exception {
        return prepare(input, session, false);
    }
    private Workspace prepare(Path input,int session, boolean skipResources) throws Exception {
        Workspace ready=workspace;
        if(session!=generation)throw new CancellationException();
        if(ready!=null && (!workspaceSkipResources || skipResources))return ready;
        Path root=Files.createTempDirectory(Files.createDirectories(Path.of(System.getProperty("user.home"),"ApkStudio")),"inline-");
        Workspace ws=new Workspace(root,root.resolve("apktool"),root.resolve("jadx"));
        new ApktoolFacade().decode(Files.copy(input,root.resolve("input.apk")),ws.apktoolDir(), skipResources);
        SwingUtilities.invokeAndWait(()->{
            if(session==generation){workspace=ws;workspaceSkipResources=skipResources;}
        });
        if(session!=generation)throw new CancellationException();
        return ws;
    }
    private void build(){
        if(!buildAction.isEnabled())return;
        Path input=apk();
        if(input==null)return;
        SigningConfig config = Boolean.getBoolean("apkspy.quickBuild")
                ? SigningConfig.defaultDebug()
                : BuildDialog.ask(window, input);
        if(config==null)return;
        int session=generation;
        building=true;update();
        startTask(workspace==null?"Preparing workspace (Apktool decode)…":"Building APK…",5);
        worker.execute(()->{
            ApktoolFacade.events.set(msg->{
                appendBuildLog(msg);
                if(msg.contains("exit "))return;
                int pct=msg.contains("apktool.jar d")?20:msg.contains("apktool.jar b")?55:msg.contains("zipalign")?78:msg.contains("apksigner.jar sign")?88:msg.contains("apksigner.jar verify")?94:-1;
                updateTask(msg, pct);
            });
            try {
                Workspace ws = prepare(input, session, config.fastDexOnly() && !config.makeDebuggable() && !config.trustUserCa());
                for (var entry : patchManager.activeClassSmaliMap().entrySet()) {
                    SmaliPatcher.applyClassSmali(ws.apktoolDir(), entry.getKey(), entry.getValue());
                }
                Path file=new ApktoolFacade().sign(ws, config);
                String adbResult = null;
                if(config.adbDevice()!=null && !config.adbDevice().isBlank()){
                    updateTask("Installing on "+config.adbDevice()+"…",97);
                    adbResult = ApktoolFacade.install(config.adbDevice(), file);
                }
                String finalAdbResult = adbResult;
                SwingUtilities.invokeLater(()->{
                    if(session!=generation)return;
                    output=file;building=false;update();
                    finishTask("Built & signed: "+file.getFileName());
                    if(finalAdbResult!=null){
                        JOptionPane.showMessageDialog(window, "Signed & installed on "+config.adbDevice()+":\n"+file+"\n\n"+finalAdbResult,
                                "Build & Install Complete", JOptionPane.INFORMATION_MESSAGE);
                        return;
                    }
                    JTextField path=new JTextField(file.toString(),54);
                    path.setEditable(false);path.selectAll();
                    int choice=JOptionPane.showOptionDialog(window,path,"Signed and verified APK",JOptionPane.DEFAULT_OPTION,
                            JOptionPane.INFORMATION_MESSAGE,null,new String[]{"Open folder","Install via ADB","Close"},"Close");
                    if(choice==0) outputAction.actionPerformed(null);
                    else if(choice==1) installViaAdb(file,null);
                });
            }catch(Exception e){
                appendBuildLog("ERROR: "+e);
                SwingUtilities.invokeLater(()->{
                    if(session!=generation)return;
                    building=false;update();finishTask("Build failed");details("Build failed",e.toString());
                });
            } finally {
                ApktoolFacade.events.remove();
            }
        });
    }
    private void installViaAdb(Path apkFile, String preferredSerial){
        try {
            var devices=ApktoolFacade.listDevices();
            if(devices.isEmpty()){
                JOptionPane.showMessageDialog(window,"No ADB devices found.\nEnable USB debugging and check 'adb devices'.","ADB Install",JOptionPane.WARNING_MESSAGE);
                return;
            }
            String serial=preferredSerial;
            if(serial==null){
                if(devices.size()==1){
                    serial=devices.get(0).serial();
                } else {
                    var chosen=(ApktoolFacade.AdbDevice)JOptionPane.showInputDialog(window,"Select target ADB device for:\n"+apkFile.getFileName(),
                            "Install via ADB",JOptionPane.QUESTION_MESSAGE,null,devices.toArray(),devices.get(0));
                    if(chosen==null)return;
                    serial=chosen.serial();
                }
            }
            String targetSerial=serial;
            progress.setText("  Installing on "+targetSerial+"…");
            viewer.execute(()->{
                try {
                    String res=ApktoolFacade.install(targetSerial, apkFile);
                    SwingUtilities.invokeLater(()->{
                        update();
                        JOptionPane.showMessageDialog(window,"Installed on "+targetSerial+":\n"+res,"ADB Install",JOptionPane.INFORMATION_MESSAGE);
                    });
                } catch(Exception ex){
                    SwingUtilities.invokeLater(()->{update();details("ADB Install failed",ex.getMessage());});
                }
            });
        } catch(Exception ex){
            details("ADB Error",ex.getMessage());
        }
    }
    private void deployAndLogcat(){
        if(!deployAction.isEnabled())return;
        Path input=apk();
        if(input==null)return;
        int session=generation;
        building=true;update();
        startTask("Scanning ADB devices & manifest…",5);
        viewer.execute(()->{
            try{
                String pkg=detectPackageName();
                var devices=ApktoolFacade.listDevices().stream().filter(d->"device".equals(d.state())).toList();
                SwingUtilities.invokeLater(()->{
                    if(session!=generation)return;
                    if(devices.isEmpty()){
                        building=false;update();finishTask("No ADB device");
                        JOptionPane.showMessageDialog(window,"No online ADB device/emulator found.\nStart an AVD in Android VMs or connect a device with USB debugging.","Patch → Run → Logcat",JOptionPane.WARNING_MESSAGE);
                        return;
                    }
                    String targetPkg=pkg;
                    if(targetPkg==null || targetPkg.isBlank()){
                        targetPkg=JOptionPane.showInputDialog(window,"Enter Android package name:","Patch → Run → Logcat",JOptionPane.QUESTION_MESSAGE);
                    }
                    if(targetPkg==null || targetPkg.isBlank()){
                        building=false;update();finishTask("Cancelled");
                        return;
                    }
                    String serial;
                    if(devices.size()==1){
                        serial=devices.get(0).serial();
                    } else {
                        var chosen=(ApktoolFacade.AdbDevice)JOptionPane.showInputDialog(window,"Select ADB device:",
                                "Patch → Run → Logcat",JOptionPane.QUESTION_MESSAGE,null,devices.toArray(),devices.get(0));
                        if(chosen==null){
                            building=false;update();finishTask("Cancelled");
                            return;
                        }
                        serial=chosen.serial();
                    }
                    runDeployWorker(input,session,targetPkg.trim(),serial);
                });
            }catch(Exception ex){
                appendBuildLog("DEPLOY ERROR: "+ex);
                SwingUtilities.invokeLater(()->{
                    if(session!=generation)return;
                    building=false;update();finishTask("ADB scan failed");
                    details("ADB Error",ex.getMessage()!=null?ex.getMessage():ex.toString());
                });
            }
        });
    }
    private void runDeployWorker(Path input,int session,String targetPkg,String serial){
        startTask("Fast Patch → Install → Run ("+serial+")…",10);
        worker.execute(()->{
            ApktoolFacade.events.set(msg->{
                appendBuildLog(msg);
                if(msg.contains("exit "))return;
                int pct=msg.contains("apktool.jar d")?20:msg.contains("apktool.jar b")?55:msg.contains("zipalign")?75:msg.contains("apksigner.jar sign")?84:-1;
                updateTask(msg,pct);
            });
            try{
                Workspace ws=prepare(input,session,true);
                for(var entry:patchManager.activeClassSmaliMap().entrySet()){
                    SmaliPatcher.applyClassSmali(ws.apktoolDir(),entry.getKey(),entry.getValue());
                }
                var cfg=new SigningConfig(SigningConfig.defaultDebugKeystore(),"android","debug","android",
                        null,true,true,true,true,serial,false,false,true);
                Path file=new ApktoolFacade().sign(ws,cfg);
                updateTask("Installing on "+serial+"…",90);
                ApktoolFacade.install(serial,file);
                updateTask("Launching "+targetPkg+"…",96);
                new ProcessBuilder(ApktoolFacade.adb().toString(),"-s",serial,"logcat","-c").start().waitFor();
                TrafficProxy.launchApp(serial,targetPkg);
                Thread.sleep(600);
                Process pidProc=new ProcessBuilder(ApktoolFacade.adb().toString(),"-s",serial,"shell","pidof",targetPkg).redirectErrorStream(true).start();
                String pid=new String(pidProc.getInputStream().readAllBytes()).trim();
                pidProc.waitFor();
                SwingUtilities.invokeLater(()->{
                    if(session!=generation)return;
                    output=file;building=false;update();
                    finishTask("Running "+targetPkg+" on "+serial);
                    new LogcatViewerDialog(window,serial,targetPkg,pid).setVisible(true);
                });
            }catch(Exception ex){
                appendBuildLog("DEPLOY ERROR: "+ex);
                SwingUtilities.invokeLater(()->{
                    if(session!=generation)return;
                    building=false;update();finishTask("Deploy failed");
                    String msg=ex.getMessage()!=null && !ex.getMessage().isBlank()?ex.getMessage():ex.toString();
                    details("Patch → Run → Logcat failed",msg);
                });
            }finally{
                ApktoolFacade.events.remove();
            }
        });
    }
    private String detectPackageName(){
        try{
            for(var rf:window.getWrapper().getResources()){
                if("AndroidManifest.xml".equalsIgnoreCase(rf.getOriginalName())){
                    String xml=rf.loadContent().getText().getCodeStr();
                    var m=java.util.regex.Pattern.compile("package=\"([^\"]+)\"").matcher(xml);
                    if(m.find())return m.group(1);
                }
            }
        }catch(Exception ignored){}
        return null;
    }
    private void details(String title,String message){
        JTextArea text=new JTextArea(message,16,84);
        text.setEditable(false);text.setCaretPosition(0);
        JOptionPane.showMessageDialog(window,new JScrollPane(text),title,JOptionPane.ERROR_MESSAGE);
    }
    public Runnable attach(ClassCodeContentPanel panel,JavaClass cls){
        Path input=apk();
        if(input==null)return null;
        Draft d=drafts.computeIfAbsent(cls.getRawName(),k->new Draft(cls,panel.getCodeArea().getText(),input));
        d.bind(panel);
        return ()->d.detach(panel);
    }
    private final class Draft implements DocumentListener {
        final JavaClass cls;
        final Path input;
        final int session=generation;
        final Timer timer=new Timer(850,e->submit());
        volatile long revision;
        ClassCodeContentPanel panel;
        SourceView view; // worker thread only
        String draft,valid,smali,error;
        int line;
        boolean pending;
        boolean reveal;
        final javax.swing.event.ChangeListener tabChange=e->revealMethod();
        final JPanel bar=new JPanel(new BorderLayout(8,0));
        final JLabel status=new JLabel("Edit Smali directly (instant) or edit Java + Compile Java → Smali");
        final JToggleButton split=new JToggleButton("Java | Smali");
        final JButton compileBtn=new JButton("Compile Java → Smali");
        LinkedSmali linked;
        java.util.List<SourceView.Region> ranges;
        String initialSmali;
        final JButton undo=new JButton("Discard draft"),why=new JButton("Diagnostics");
        Draft(JavaClass cls,String initial,Path input){
            this.cls=cls;this.input=input;draft=valid=initial;
            timer.setRepeats(false);
            bar.setBorder(BorderFactory.createEmptyBorder(3,8,3,6));
            bar.add(status);
            var actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,4,0));
            actions.add(split);actions.add(compileBtn);actions.add(why);actions.add(undo);bar.add(actions,BorderLayout.EAST);
            split.setToolTipText("Show Java and Smali side by side • edit Smali directly or click in either pane");
            split.addActionListener(e->toggleSplit());
            compileBtn.setEnabled(false);
            compileBtn.addActionListener(e->submit());
            why.setVisible(false);undo.setEnabled(false);
            why.addActionListener(e->details("Java → Smali",error));
            undo.addActionListener(e->{
                patchManager.all().stream().filter(p->p.className().equals(cls.getRawName()))
                        .map(PatchManager.PatchEntry::id).toList().forEach(patchManager::revert);
                smali=null;
                if(panel!=null)panel.getCodeArea().setText(valid);
                pending=false;compileBtn.setEnabled(false);undo.setEnabled(false);
                syncSplit();
                status.setText("Draft discarded");
                update();
            });
        }
        void applyDirectSmali(String kind,String methodId,int patchLine,String patched){
            String before=smali!=null?smali:(initialSmali!=null?initialSmali:cls.getSmali().replace("\r\n","\n"));
            patchManager.record(cls.getRawName(),methodId,kind,patchLine,before,patched);
            smali=patched;
            pending=false;undo.setEnabled(true);
            showSmali();
            syncSplit();
            status.setText("Smali patched ("+kind+") • ready for Build & Sign");
            update();
        }
        void toggleSplit(){
            if(linked!=null){linked.close();linked=null;}
            if(!split.isSelected() || panel==null)return;
            linked=new LinkedSmali(panel,cls,this::applyDirectSmali);
            if(ranges!=null && (smali!=null || initialSmali!=null)){syncSplit();return;}
            linked.loading();
            String original=valid;
            viewer.execute(()->{
                try {
                    if(session!=generation)return;
                    var originalRegions=SourceView.scan(cls,original);
                    String assembly=cls.getSmali().replace("\r\n","\n");
                    SwingUtilities.invokeLater(()->{
                        if(session!=generation)return;
                        if(smali==null){initialSmali=assembly;ranges=originalRegions;}
                        syncSplit();
                    });
                }catch(Exception ex){
                    SwingUtilities.invokeLater(()->{if(session==generation)status.setText(ex.toString());});
                }
            });
        }
        void syncSplit(){
            if(linked==null || ranges==null)return;
            linked.display(smali==null?initialSmali:smali,ranges,smali==null);
        }
        void bind(ClassCodeContentPanel p){
            if(panel!=null)detach(panel);
            panel=p;
            var code=p.getCodeArea();
            if(!draft.equals(code.getText())){
                code.setText(draft);code.discardAllEdits();
            }
            code.setAutoIndentEnabled(true);
            code.getDocument().addDocumentListener(this);
            p.addViewChangeListener(tabChange);
            p.add(bar,BorderLayout.SOUTH);p.revalidate();
            showSmali();update();
            if(split.isSelected())toggleSplit();
        }
        void detach(ClassCodeContentPanel p){
            if(panel!=p)return;
            if(linked!=null){linked.close();linked=null;}
            p.getCodeArea().getDocument().removeDocumentListener(this);
            p.removeViewChangeListener(tabChange);
            p.remove(bar);panel=null;
            if(!pending && smali==null)drafts.remove(cls.getRawName(),this);
        }
        public void changedUpdate(DocumentEvent e){}
        public void insertUpdate(DocumentEvent e){changed();}
        public void removeUpdate(DocumentEvent e){changed();}
        void changed(){
            if(linked!=null)linked.invalidateMap();
            revision++;pending=true;error=null;why.setVisible(false);undo.setEnabled(true);compileBtn.setEnabled(true);
            status.setText("Java edited • click 'Compile Java → Smali' (or edit Smali directly)");
            draft=panel.getCodeArea().getText();
            update();
        }
        void showSmali(){
            if(panel==null || smali==null)return;
            var area=panel.getSmaliCodeArea();
            area.putClientProperty("apkstudio.patched",Boolean.TRUE);
            area.setText(smali);area.setLoaded();
            try {area.setCaretPosition(area.getLineStartOffset(line-1));}
            catch(javax.swing.text.BadLocationException e){area.setCaretPosition(0);}
            reveal=true;
            revealMethod();
        }
        void revealMethod(){
            SwingUtilities.invokeLater(()->{
                if(!reveal || panel==null || panel.getCurrentCodeArea()!=panel.getSmaliCodeArea())return;
                var area=panel.getSmaliCodeArea();
                try {
                    var box=area.modelToView2D(area.getLineStartOffset(line-1));
                    if(box==null)return;
                    area.scrollRectToVisible(new Rectangle(0,Math.max(0,(int)box.getY()-area.getLineHeight()),
                            1,area.getVisibleRect().height));
                    reveal=false;
                }catch(javax.swing.text.BadLocationException ignored){reveal=false;}
            });
        }
        void submit(){
            long rev=revision;
            String text=draft;
            status.setText("Compiling Java → DEX → Smali…");
            worker.execute(()->{
                if(session!=generation || rev!=revision)return;
                try {
                    Workspace ws=prepare(input,session);
                    if(view==null)view=new SourceView(ws,cls);
                    if(rev!=revision || session!=generation)return;
                    String base=view.source();
                    if(!text.equals(base)){
                        int delta=text.length()-base.length();
                        var region=view.regions().stream().filter(r->r.end()+delta>r.start()
                                && text.startsWith(base.substring(0,r.start())) && text.endsWith(base.substring(r.end())))
                                .findFirst().orElseThrow(()->new IOException("Edit inside a single existing method. Keep declarations and imports unchanged."));
                        var change=view.preview(region,text);
                        if(rev!=revision || session!=generation)return;
                        view.apply(change);
                        var updated=view.regions();
                        String changed=Files.readString(change.oldBlock().file()).replace("\r\n","\n");
                        SwingUtilities.invokeLater(()->{
                            if(session!=generation)return;
                            String before=smali!=null?smali:(initialSmali!=null?initialSmali:cls.getSmali().replace("\r\n","\n"));
                            patchManager.record(cls.getRawName(),"","Java → Smali",change.oldBlock().firstLine(),before,changed);
                            valid=text;smali=changed;ranges=updated;line=change.oldBlock().firstLine();
                            showSmali();
                            syncSplit();
                            if(revision==rev){
                                pending=false;compileBtn.setEnabled(false);undo.setEnabled(false);
                                status.setText("Smali updated • "+cls.getName()+" • line "+line);
                                update();
                            }
                        });
                    } else {
                        SwingUtilities.invokeLater(()->{
                            if(session!=generation || revision!=rev)return;
                            pending=false;undo.setEnabled(false);
                            syncSplit();
                            status.setText(smali==null?"Ready • Edit one method body":"Smali updated • "+cls.getName()+" • line "+line);
                            update();
                        });
                    }
                }catch(Exception ex){
                    SwingUtilities.invokeLater(()->{
                        if(session!=generation || revision!=rev)return;
                        error=ex.toString();why.setVisible(true);
                        status.setText("Could not compile • Smali unchanged");
                        update();
                    });
                }
            });
        }
    }
}

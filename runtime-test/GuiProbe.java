import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.concurrent.*;
import javax.swing.*;
import javax.imageio.ImageIO;
import jadx.gui.ui.MainWindow;
import jadx.gui.ui.codearea.ClassCodeContentPanel;

public class GuiProbe {
    static <T> T until(Callable<T> read) throws Exception {
        for(int i=0;i<900;i++){
            FutureTask<T> f=new FutureTask<>(read);
            SwingUtilities.invokeAndWait(f);
            T value=f.get();
            if(value!=null)return value;
            Thread.sleep(200);
        }
        throw new AssertionError("Timed out");
    }
    static <T> T frame(Class<T> type){
        for(Frame f:Frame.getFrames()) if(type.isInstance(f)&&f.isShowing())return type.cast(f);
        return null;
    }
    static void snapshot(JFrame frame,String file) throws Exception {
        var c=frame.getRootPane();
        var img=new BufferedImage(c.getWidth(),c.getHeight(),BufferedImage.TYPE_INT_RGB);
        var g=img.createGraphics();c.printAll(g);g.dispose();
        ImageIO.write(img,"png",new File("audit/runtime/"+file+".png"));
    }
    static Object field(Object editor,String name)throws Exception{
        var f=editor.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(editor);
    }
    public static void main(String[] args) throws Exception {
        try {
            boolean split=args.length>0;
            jadx.gui.JadxGUI.main(new String[]{new File(split?args[0]:"audit/BarcodeScanner.apk").getAbsolutePath()});
            var mw=until(()->frame(MainWindow.class));
            var cls=until(()->mw.getWrapper().getCurrentDecompiler().flatMap(d->d.getClasses().stream()
                    .filter(c->split?c.getRawName().equals("a2.a"):c.getRawName().endsWith(".SearchBookContentsListItem")).findFirst()).orElse(null));
            Thread.sleep(1500);
            until(()->{snapshot(mw,split?"split-open":"jadx-open");mw.getTabsController().codeJump(mw.getCacheObject().getNodeCache().makeFrom(cls));return true;});
            until(()->mw.getTabbedPane().getSelectedContentPanel());
            Thread.sleep(1200);
            var panel=until(()->mw.getTabbedPane().getSelectedContentPanel() instanceof ClassCodeContentPanel p && p.getCodeArea().isEditable()?p:null);
            var code=panel.getCodeArea();
            var smali=panel.getSmaliCodeArea();
            var button=until(()->button(mw.getRootPane(),"Build & Sign"));
            if(split){
                testSplit(mw,code,button);
                System.exit(0);
            }
            String body=java.nio.file.Files.readString(java.nio.file.Path.of("audit/edit.txt")).strip();
            until(()->{
                snapshot(mw,"inline-original");
                String source=code.getText();
                int start=source.indexOf('{',source.indexOf("void set("));
                int end=source.lastIndexOf('}',source.lastIndexOf('}')-1)+1;
                code.replaceRange(body,start,end);
                code.setCaretPosition(start+body.length());
                if(button.isEnabled())throw new AssertionError("Build enabled while dirty");
                return true;
            });
            until(()->{
                if(button(mw.getRootPane(),"Diagnostics").isVisible()) {
                    var map=(java.util.Map<?,?>)field(mw.getPatches(),"drafts");
                    for(var d:map.values())System.err.println(field(d,"error"));
                    throw new AssertionError("Compile failed");
                }
                return button.isEnabled() && smali.getText().contains("setContentDescription")?true:null;
            });
            until(()->{snapshot(mw,"inline-code");panel.showSmaliPane();return true;});
            Thread.sleep(500);
            String good=until(()->{snapshot(mw,"inline-smali");panel.switchPanel();return smali.getText();});
            until(()->{
                int at=code.getText().indexOf("compact.length()");
                code.replaceRange("missing",at,at+7);return true;
            });
            until(()->button(mw.getRootPane(),"Diagnostics").isVisible()?true:null);
            until(()->{
                if(button.isEnabled() || !good.equals(smali.getText())) throw new AssertionError("Invalid edit leaked");
                button(mw.getRootPane(),"Discard draft").doClick();return true;
            });
            until(()->button.isEnabled()?true:null);
            until(()->{button.doClick();return true;});
            var file=until(()->field(mw.getPatches(),"output"));
            System.out.println("PASS: inline edit, sync, invalid edit, discard, toolbar build: "+file);
            System.exit(0);
        } catch(Throwable t){t.printStackTrace();System.exit(1);}
    }
    static void click(JTextArea area,int at)throws Exception{
        var box=area.modelToView2D(at).getBounds();
        area.dispatchEvent(new java.awt.event.MouseEvent(area,java.awt.event.MouseEvent.MOUSE_CLICKED,
                System.currentTimeMillis(),0,box.x,box.y+4,1,false,1));
    }
    static boolean highlighted(JTextArea area,int pos){
        return java.util.Arrays.stream(area.getHighlighter().getHighlights())
                .anyMatch(h->h.getStartOffset()<=pos && h.getEndOffset()>pos);
    }
    static void testSplit(MainWindow mw,JTextArea code,JButton build)throws Exception{
        var d=until(()->((java.util.Map<?,?>)field(mw.getPatches(),"drafts")).get("a2.a"));
        until(()->{((JToggleButton)field(d,"split")).doClick();return true;});
        var right=until(()->{
            var area=(JTextArea)field(field(d,"linked"),"right");
            return area.getText().contains(" A()I")?area:null;
        });
        until(()->{
            int a=code.getText().indexOf("int A()");
            int at=code.getText().indexOf("return 1;",a);
            if(at<0 || a<0)throw new AssertionError("Unexpected input");
            click(code,at);
            if(!highlighted(right,right.getText().indexOf("const/4",right.getText().indexOf(" A()I"))))
                System.out.println("Initial highlight "+field(field(d,"linked"),"pairs"));
            code.replaceRange("2",at+7,at+8);
            code.setCaretPosition(at);
            if(build.isEnabled())throw new AssertionError("Build while syncing");
            return true;
        });
        until(()->{
            if(field(d,"error")!=null)throw new AssertionError(field(d,"error"));
            return build.isEnabled() && right.getText().contains(" A()I")?true:null;
        });
        until(()->{
            int a=code.getText().indexOf("int A()");
            int at=code.getText().indexOf("return 2;",a);
            int method=right.getText().indexOf(" A()I");
            int insn=right.getText().indexOf("const/4 v0, 0x2",method);
            if(insn<method || insn>right.getText().indexOf(".end method",method))throw new AssertionError("Wrong block");
            click(code,at);
            if(!highlighted(right,insn))throw new AssertionError("Java to Smali");
            click(right,right.getText().indexOf(" B()I"));
            if(!highlighted(code,code.getText().indexOf("int B()")))throw new AssertionError("Smali to Java B");
            click(right,insn);
            if(!highlighted(code,at))throw new AssertionError("Smali to Java A");
            return true;
        });
        Thread.sleep(400);
        until(()->{snapshot(mw,"split-synced");build.doClick();return true;});
        var file=until(()->field(mw.getPatches(),"output"));
        System.out.println("PASS: A()I 1 -> 2, both directions, toolbar Build & Sign: "+file);
    }
    static JButton button(Container c,String title){
        for(Component child:c.getComponents()){
            if(child instanceof JButton b && title.equals(b.getText()))return b;
            if(child instanceof Container sub){
                JButton result=button(sub,title);if(result!=null)return result;
            }
        }
        return null;
    }
}

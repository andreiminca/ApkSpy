package dev.apkjadx.cli;

import javax.swing.*;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

public class DesktopCheck {
    static Studio app;
    static Object field(String name) {
        try {
            var f=Studio.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(app);
        } catch(Exception e){throw new AssertionError(e);}
    }
    static void await(BooleanSupplier condition) throws Exception {
        for(int i=0;i<600;i++){
            FutureTask<Boolean> poll=new FutureTask<>(()->!(boolean)field("busy") && condition.getAsBoolean());
            SwingUtilities.invokeAndWait(poll);
            if(poll.get()) return;
            Thread.sleep(100);
        }
        throw new AssertionError("Desktop action timed out");
    }
    @org.junit.jupiter.api.Test
    void edit(@org.junit.jupiter.api.io.TempDir Path temp) throws Exception {
        Path apk=Path.of("sample/build/sample.apk").toAbsolutePath();
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.exists(apk));
        String oldHome=System.getProperty("user.home");
        System.setProperty("user.home",temp.toString());
        try {
            SwingUtilities.invokeAndWait(()->{app=new Studio(false);app.load(apk);});
            await(()->field("session")!=null);
            SwingUtilities.invokeAndWait(()->{
                ((JTextField)field("search")).setText("MainActivity");
                ((JList<?>)field("classes")).setSelectedIndex(0);
            });
            await(()->field("view")!=null);
            SwingUtilities.invokeAndWait(()->{
                var pane=(JTextArea)field("javaPane");
                int at=pane.getText().indexOf("Before edit");
                pane.setCaretPosition(at);
                if(!pane.isEditable()) throw new AssertionError("Read only");
                pane.replaceRange("Desktop edit",at,at+11);
                ((JButton)field("preview")).doClick();
            });
            await(()->field("pending")!=null);
            SwingUtilities.invokeAndWait(()->{
                String changes=((JTextArea)field("diff")).getText();
                if(!changes.contains("@@") || !changes.contains("Before edit") || !changes.contains("Desktop edit"))
                    throw new AssertionError(changes);
                if(!((JTextArea)field("log")).getText().contains("D8 exit 0")) throw new AssertionError("Missing diagnostics");
            });
            SwingUtilities.invokeAndWait(()->((JButton)field("apply")).doClick());
            await(()->((JTextArea)field("smali")).getText().contains("Desktop edit") && field("pending")==null);
            System.out.println("Desktop edit passed");
        } finally {
            System.setProperty("user.home",oldHome);
            SwingUtilities.invokeAndWait(()->{if(app!=null) app.dispose();});
        }
    }
}

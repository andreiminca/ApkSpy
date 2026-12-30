package jadx.gui.ui;

import dev.apkjadx.core.ApktoolFacade;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Live ADB Logcat viewer pre-filtered for ApkSpy hooks and the launched app's PID. */
final class LogcatViewerDialog extends JDialog {
    private final String serial;
    private final String pkg;
    private final String pid;
    private final JTextField filterField = new JTextField("ApkSpy", 20);
    private final JCheckBox onlyPidBox = new JCheckBox("Only App PID", false);
    private final JTextArea logArea = new JTextArea();
    private volatile Process logcatProc;
    private volatile boolean active = true;
    private final java.util.concurrent.ExecutorService streamPool = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "apkspy-logcat");
        t.setDaemon(true);
        return t;
    });

    LogcatViewerDialog(Window owner, String serial, String pkg, String pid) {
        super(owner, "ApkSpy Logcat — " + pkg + (pid.isEmpty() ? "" : " (PID " + pid + ")"), ModalityType.MODELESS);
        this.serial = serial;
        this.pkg = pkg;
        this.pid = pid;
        setSize(920, 520);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        var top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        top.add(new JLabel("Device: " + serial));
        top.add(new JLabel("Filter:"));
        top.add(filterField);
        if (!pid.isEmpty()) top.add(onlyPidBox);
        var clearBtn = new JButton("Clear");
        clearBtn.addActionListener(e -> logArea.setText(""));
        top.add(clearBtn);

        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logArea.setBackground(new Color(0x151920));
        logArea.setForeground(new Color(0xd7e2ee));

        var root = new JPanel(new BorderLayout(6, 6));
        root.setBorder(new EmptyBorder(6, 8, 6, 8));
        root.add(top, BorderLayout.NORTH);
        root.add(new JScrollPane(logArea), BorderLayout.CENTER);
        setContentPane(root);

        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) { stopStream(); }
        });
        startStream();
    }

    private void startStream() {
        streamPool.execute(() -> {
            try {
                logcatProc = new ProcessBuilder(ApktoolFacade.adb().toString(), "-s", serial, "logcat", "-v", "time")
                        .redirectErrorStream(true).start();
                try (var reader = new BufferedReader(new InputStreamReader(logcatProc.getInputStream()))) {
                    String line;
                    while (active && (line = reader.readLine()) != null) {
                        String filter = filterField.getText().trim().toLowerCase();
                        boolean pidOk = !onlyPidBox.isSelected() || pid.isEmpty() || line.contains(pid);
                        boolean textOk = filter.isEmpty() || line.toLowerCase().contains(filter) || (!pid.isEmpty() && line.contains(pid) && line.contains("ApkSpy"));
                        if (pidOk && textOk) {
                            String out = line + "\n";
                            SwingUtilities.invokeLater(() -> {
                                logArea.append(out);
                                logArea.setCaretPosition(logArea.getDocument().getLength());
                            });
                        }
                    }
                }
            } catch (Exception ignored) {}
        });
    }

    private void stopStream() {
        active = false;
        if (logcatProc != null) logcatProc.destroyForcibly();
        streamPool.shutdownNow();
    }
}

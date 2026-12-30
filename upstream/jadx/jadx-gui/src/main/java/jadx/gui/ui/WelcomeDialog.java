package jadx.gui.ui;

import com.formdev.flatlaf.extras.FlatSVGIcon;
import dev.apkjadx.core.EnvironmentDiagnostics;
import dev.apkjadx.core.UpdateChecker;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.nio.file.Path;
import java.util.List;

/** First-run Welcome Screen, Built-in Demo Launcher, Environment Diagnostics, and Opt-in Update Checker. */
final class WelcomeDialog extends JDialog {
    static final String CURRENT_VERSION = "v1.1.0-rc1";

    WelcomeDialog(MainWindow mainWindow) {
        super(mainWindow, "Welcome to ApkSpy — The AI-Native Android Reverse Engineering IDE", false);
        setSize(860, 580);
        setLocationRelativeTo(mainWindow);

        var root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(new EmptyBorder(16, 18, 14, 18));

        // Header
        var hdr = new JPanel(new BorderLayout(12, 4));
        var iconLabel = new JLabel(new FlatSVGIcon("logos/apkspy.svg", 44, 44));
        var titles = new JPanel(new GridLayout(2, 1));
        var titleLbl = new JLabel("ApkSpy — The AI-Native Android Reverse Engineering IDE");
        titleLbl.setFont(titleLbl.getFont().deriveFont(Font.BOLD, 18f));
        var subLbl = new JLabel("Analyze. Understand. Edit. Debug. Rebuild.   (" + CURRENT_VERSION + ")");
        subLbl.setForeground(new Color(0x94A3B8));
        titles.add(titleLbl);
        titles.add(subLbl);
        hdr.add(iconLabel, BorderLayout.WEST);
        hdr.add(titles, BorderLayout.CENTER);
        root.add(hdr, BorderLayout.NORTH);

        // Center tabs: Quick Start & Actions + Environment Diagnostics
        var tabs = new JTabbedPane();
        tabs.addTab("Quick Start & Demo", buildStartTab(mainWindow));
        tabs.addTab("Environment Diagnostics", buildDiagnosticsTab());
        root.add(tabs, BorderLayout.CENTER);

        // Footer
        var footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        var updateBtn = new JButton("Check for Updates (Opt-in)...");
        updateBtn.addActionListener(e -> checkUpdatesDialog(this));
        var closeBtn = new JButton("Close");
        closeBtn.addActionListener(e -> dispose());
        footer.add(updateBtn);
        footer.add(closeBtn);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);
    }

    private JPanel buildStartTab(MainWindow mainWindow) {
        var panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(new EmptyBorder(10, 10, 10, 10));

        var actions = new JPanel(new GridLayout(1, 3, 10, 0));
        var openApkBtn = new JButton("Open APK / DEX...");
        openApkBtn.addActionListener(e -> {
            dispose();
            mainWindow.openFileDialog();
        });
        var demoBtn = new JButton("Explore Demo Project");
        demoBtn.addActionListener(e -> {
            Path demo = EnvironmentDiagnostics.locateDemoApk();
            if (demo == null) {
                JOptionPane.showMessageDialog(this, "Demo APK not found in demo/sample.apk or sample/build/sample.apk.",
                        "Explore Demo Project", JOptionPane.WARNING_MESSAGE);
                return;
            }
            dispose();
            mainWindow.open(List.of(demo));
        });
        var paletteBtn = new JButton("Command Palette (Ctrl+Shift+P)");
        paletteBtn.addActionListener(e -> dispose());

        actions.add(openApkBtn);
        actions.add(demoBtn);
        actions.add(paletteBtn);
        panel.add(actions, BorderLayout.NORTH);

        var guide = new JTextArea("""
                Quick Start Workflow:
                  1. Click 'Explore Demo Project' (or 'Open APK / DEX...') to load an Android application.
                  2. Browse Java & linked Smali side-by-side in the editor; press Ctrl+Click on any Lpkg/Cls;->method(...) to jump.
                  3. Open 'CFG / Calls' on any Smali method to inspect basic blocks, loops, and call resolution.
                  4. Open 'ApkSpy -> RE Inspector...' to review the Security Scorecard (0-100) and export JSON / SARIF.
                  5. Open 'ApkSpy -> Compare APKs...' for Semantic APK Diff (with cosmetic .line filtering).
                  6. Use 'Inject Java...' or 'Replace Method with Java...' and click 'Patch -> Run -> Logcat' to test on ADB/AVD.

                What works offline without Android SDK or ADB:
                  • Decompilation, Java/Smali navigation, CFG & Call Graph, Security Scorecard, Semantic APK Diff, MCP read-only analysis.
                What requires JDK (javac) + Android SDK / ADB:
                  • Compiling Java snippets, rebuilding/signing APKs, AVD management, Traffic Proxy setup, and JDWP debugging.
                """);
        guide.setEditable(false);
        guide.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        panel.add(new JScrollPane(guide), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildDiagnosticsTab() {
        var panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(new EmptyBorder(10, 10, 10, 10));
        var area = new JTextArea();
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        Runnable refresh = () -> {
            area.setText("Inspecting local environment...");
            new SwingWorker<EnvironmentDiagnostics.Report, Void>() {
                @Override protected EnvironmentDiagnostics.Report doInBackground() {
                    return EnvironmentDiagnostics.inspect();
                }
                @Override protected void done() {
                    try {
                        var r = get();
                        var sb = new StringBuilder();
                        sb.append("Java Runtime      : ").append(r.javaVersion()).append('\n');
                        sb.append("JDK Compiler      : ").append(r.javacAvailable() ? "OK (javac available)" : "MISSING (install JDK 21+)").append('\n');
                        sb.append("Android SDK       : ").append(r.sdkRoot() != null ? r.sdkRoot() : "NOT FOUND").append('\n');
                        sb.append("Build-Tools (d8)  : ").append(r.d8Found() ? "OK" : "MISSING").append('\n');
                        sb.append("apksigner.jar     : ").append(r.apksignerFound() ? "OK" : "MISSING").append('\n');
                        sb.append("ADB               : ").append(r.adbFound() ? "OK" : "MISSING").append('\n');
                        sb.append("Local AVDs        : ").append(r.avds().isEmpty() ? "(none detected)" : String.join(", ", r.avds())).append('\n');
                        sb.append("Demo APK          : ").append(r.demoApk() != null ? r.demoApk() : "(not bundled)").append("\n\n");
                        sb.append("Capabilities:\n");
                        sb.append("  • Offline Decompile & Analysis : READY\n");
                        sb.append("  • Java/Smali Patch & Rebuild   : ").append(r.canCompileAndRebuild() ? "READY" : "REQUIRES JDK + SDK").append('\n');
                        sb.append("  • Live Emulator / ADB Debug    : ").append(r.canDebugOnEmulator() ? "READY" : "REQUIRES ADB + AVD/DEVICE").append("\n\n");
                        sb.append("Guidance:\n");
                        for (String g : r.guidance()) sb.append("  - ").append(g).append('\n');
                        area.setText(sb.toString());
                        area.setCaretPosition(0);
                    } catch (Exception ex) {
                        area.setText("Diagnostics failed: " + ex.getMessage());
                    }
                }
            }.execute();
        };
        refresh.run();

        var refreshBtn = new JButton("Re-check Environment");
        refreshBtn.addActionListener(e -> refresh.run());
        var top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(refreshBtn);
        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(area), BorderLayout.CENTER);
        return panel;
    }

    static void checkUpdatesDialog(Component parent) {
        int confirm = JOptionPane.showConfirmDialog(parent,
                "Check GitHub Releases (HTTPS) for newer ApkSpy versions?\nNo project or user data is transmitted.",
                "Opt-in Update Check", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;
        new SwingWorker<UpdateChecker.UpdateInfo, Void>() {
            @Override protected UpdateChecker.UpdateInfo doInBackground() throws Exception {
                return UpdateChecker.checkOptIn(CURRENT_VERSION, true);
            }
            @Override protected void done() {
                try {
                    var info = get();
                    String msg = info.updateAvailable()
                            ? "New version available: " + info.latestTag() + "\nCurrent: " + info.currentVersion() + "\n\nDownload from:\n" + info.releaseUrl()
                            : "You are up to date (" + info.currentVersion() + ").";
                    JOptionPane.showMessageDialog(parent, msg, "ApkSpy Updates", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(parent, "Update check failed: " + ex.getMessage(),
                            "ApkSpy Updates", JOptionPane.WARNING_MESSAGE);
                }
            }
        }.execute();
    }
}

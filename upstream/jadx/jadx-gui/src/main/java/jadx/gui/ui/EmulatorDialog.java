package jadx.gui.ui;

import dev.apkjadx.core.ApktoolFacade;
import dev.apkjadx.core.EmulatorManager;
import dev.apkjadx.core.EmulatorManager.AvdInfo;
import java.awt.*;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;

/** Local Android Virtual Device (AVD) & Emulator control center. */
final class EmulatorDialog extends JDialog {
    private final MainWindow mainWindow;
    private final AvdTableModel model = new AvdTableModel();
    private final JTable table = new JTable(model);
    private final JCheckBox coldBootBox = new JCheckBox("Cold Boot");
    private final JCheckBox writableBox = new JCheckBox("Writable System");
    private final JCheckBox headlessBox = new JCheckBox("Headless (-no-window)");
    private final JComboBox<String> snapshotBox = new JComboBox<>();
    private final JLabel statusLabel = new JLabel("Scanning AVDs…");
    private final java.util.concurrent.ExecutorService bg = new java.util.concurrent.ThreadPoolExecutor(
            1, 2, 30L, java.util.concurrent.TimeUnit.SECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(16),
            r -> {
                Thread t = new Thread(r, "apkspy-avd-worker");
                t.setDaemon(true);
                return t;
            },
            new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());

    @Override
    public void dispose() {
        bg.shutdownNow();
        super.dispose();
    }

    EmulatorDialog(MainWindow mainWindow) {
        super(mainWindow, "ApkSpy — Android Virtual Machines (AVD Manager)", false);
        this.mainWindow = mainWindow;
        setSize(860, 480);
        setLocationRelativeTo(mainWindow);

        var root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(new EmptyBorder(10, 12, 10, 12));

        var opts = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        opts.add(coldBootBox);
        opts.add(writableBox);
        opts.add(headlessBox);
        var refreshBtn = new JButton("Refresh");
        refreshBtn.addActionListener(e -> refresh());
        opts.add(refreshBtn);
        root.add(opts, BorderLayout.NORTH);

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) refreshSnapshots();
        });
        root.add(new JScrollPane(table), BorderLayout.CENTER);

        var snapBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        snapBar.setBorder(BorderFactory.createTitledBorder("VM Snapshots"));
        snapshotBox.setEditable(true);
        snapshotBox.setPreferredSize(new Dimension(200, snapshotBox.getPreferredSize().height));
        var snapRefresh = new JButton("List");
        var snapSave = new JButton("Save");
        var snapLoad = new JButton("Load");
        var snapDel = new JButton("Delete");
        snapRefresh.addActionListener(e -> refreshSnapshots());
        snapSave.addActionListener(e -> runSnapshotOp("save"));
        snapLoad.addActionListener(e -> runSnapshotOp("load"));
        snapDel.addActionListener(e -> runSnapshotOp("delete"));
        snapBar.add(new JLabel("Snapshot:"));
        snapBar.add(snapshotBox);
        snapBar.add(snapRefresh);
        snapBar.add(snapSave);
        snapBar.add(snapLoad);
        snapBar.add(snapDel);

        var actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        var startBtn = new JButton("Start VM");
        var stopBtn = new JButton("Stop VM");
        var wipeBtn = new JButton("Wipe & Start");
        var installBtn = new JButton("Install Current APK");
        var debugBtn = new JButton("Launch & Attach Debugger");

        startBtn.addActionListener(e -> startSelected(false));
        wipeBtn.addActionListener(e -> {
            AvdInfo avd = selected();
            if (avd == null) return;
            if (JOptionPane.showConfirmDialog(this, "Wipe all user data on '" + avd.name() + "'?", "Wipe AVD", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                startSelected(true);
            }
        });
        stopBtn.addActionListener(e -> stopSelected());
        installBtn.addActionListener(e -> installOnSelected());
        debugBtn.addActionListener(e -> autoAttachDebugger());

        actions.add(startBtn);
        actions.add(stopBtn);
        actions.add(wipeBtn);
        actions.add(installBtn);
        actions.add(debugBtn);

        var south = new JPanel(new BorderLayout(0, 4));
        south.add(snapBar, BorderLayout.NORTH);
        south.add(statusLabel, BorderLayout.WEST);
        south.add(actions, BorderLayout.EAST);
        root.add(south, BorderLayout.SOUTH);

        setContentPane(root);
        refresh();
    }

    private AvdInfo selected() {
        int r = table.getSelectedRow();
        AvdInfo avd = model.getAt(r);
        if (avd == null) JOptionPane.showMessageDialog(this, "Select an AVD first.", "AVD Manager", JOptionPane.WARNING_MESSAGE);
        return avd;
    }

    private void refresh() {
        statusLabel.setText("Scanning AVDs…");
        bg.execute(() -> {
            try {
                List<AvdInfo> list = EmulatorManager.listAvds();
                SwingUtilities.invokeLater(() -> {
                    model.setRows(list);
                    if (!list.isEmpty() && table.getSelectedRow() < 0) table.setRowSelectionInterval(0, 0);
                    statusLabel.setText(list.size() + " AVD(s) found • " + EmulatorManager.emulatorExe().getFileName());
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> statusLabel.setText("AVD scan failed: " + ex.getMessage()));
            }
        });
    }

    private void startSelected(boolean wipe) {
        AvdInfo avd = selected();
        if (avd == null) return;
        statusLabel.setText("Starting " + avd.name() + "…");
        bg.execute(() -> {
            try {
                EmulatorManager.startAvd(avd.name(), coldBootBox.isSelected(), writableBox.isSelected(), headlessBox.isSelected(), wipe);
                Thread.sleep(2500);
                SwingUtilities.invokeLater(this::refresh);
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, ex.getMessage(), "Start AVD Failed", JOptionPane.ERROR_MESSAGE));
            }
        });
    }

    private void stopSelected() {
        AvdInfo avd = selected();
        if (avd == null) return;
        if (!avd.isRunning()) {
            JOptionPane.showMessageDialog(this, avd.name() + " is not currently running.", "AVD Manager", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        statusLabel.setText("Stopping " + avd.runningSerial() + "…");
        bg.execute(() -> {
            try {
                EmulatorManager.stopAvd(avd.runningSerial());
                Thread.sleep(1200);
                SwingUtilities.invokeLater(this::refresh);
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, ex.getMessage(), "Stop AVD Failed", JOptionPane.ERROR_MESSAGE));
            }
        });
    }

    private void installOnSelected() {
        AvdInfo avd = selected();
        if (avd == null) return;
        if (!avd.isRunning()) {
            JOptionPane.showMessageDialog(this, "Start the VM first before installing.", "AVD Manager", JOptionPane.WARNING_MESSAGE);
            return;
        }
        var inputs = mainWindow.getProject().getFilePaths();
        if (inputs.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Open an APK in ApkSpy first.", "AVD Manager", JOptionPane.WARNING_MESSAGE);
            return;
        }
        Path apk = inputs.get(0).toAbsolutePath();
        statusLabel.setText("Installing " + apk.getFileName() + " on " + avd.runningSerial() + "…");
        bg.execute(() -> {
            try {
                String res = ApktoolFacade.install(avd.runningSerial(), apk);
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Installed on " + avd.runningSerial());
                    JOptionPane.showMessageDialog(this, res, "ADB Install", JOptionPane.INFORMATION_MESSAGE);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, ex.getMessage(), "Install Failed", JOptionPane.ERROR_MESSAGE));
            }
        });
    }

    private void refreshSnapshots() {
        AvdInfo avd = model.getAt(table.getSelectedRow());
        if (avd == null || !avd.isRunning()) {
            snapshotBox.removeAllItems();
            return;
        }
        bg.execute(() -> {
            try {
                List<String> snaps = EmulatorManager.listSnapshots(avd.runningSerial());
                SwingUtilities.invokeLater(() -> {
                    snapshotBox.removeAllItems();
                    for (String s : snaps) snapshotBox.addItem(s);
                });
            } catch (Exception ignored) {}
        });
    }

    private void runSnapshotOp(String op) {
        AvdInfo avd = selected();
        if (avd == null || !avd.isRunning()) {
            JOptionPane.showMessageDialog(this, "Start the VM first to manage snapshots.", "Snapshots", JOptionPane.WARNING_MESSAGE);
            return;
        }
        Object item = snapshotBox.getEditor().getItem();
        String name = item == null ? "" : item.toString().trim();
        if (name.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Enter or select a snapshot name.", "Snapshots", JOptionPane.WARNING_MESSAGE);
            return;
        }
        statusLabel.setText("Snapshot " + op + ": " + name + "…");
        bg.execute(() -> {
            try {
                switch (op) {
                    case "save" -> EmulatorManager.saveSnapshot(avd.runningSerial(), name);
                    case "load" -> EmulatorManager.loadSnapshot(avd.runningSerial(), name);
                    case "delete" -> EmulatorManager.deleteSnapshot(avd.runningSerial(), name);
                }
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Snapshot " + op + " done: " + name);
                    refreshSnapshots();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, ex.getMessage(), "Snapshot Error", JOptionPane.ERROR_MESSAGE));
            }
        });
    }

    private void autoAttachDebugger() {
        String pkg = null;
        try {
            for (var rf : mainWindow.getWrapper().getResources()) {
                if ("AndroidManifest.xml".equalsIgnoreCase(rf.getOriginalName())) {
                    String xml = rf.loadContent().getText().getCodeStr();
                    var m = java.util.regex.Pattern.compile("package=\"([^\"]+)\"").matcher(xml);
                    if (m.find()) { pkg = m.group(1); break; }
                }
            }
        } catch (Exception ignored) {}
        if (pkg == null || pkg.isBlank()) {
            pkg = JOptionPane.showInputDialog(this, "Enter package name to launch & debug:", "Attach Debugger", JOptionPane.QUESTION_MESSAGE);
        }
        if (pkg == null || pkg.isBlank()) return;
        if (!jadx.gui.ui.dialog.ADBDialog.launchForDebugging(mainWindow, pkg.trim(), true)) {
            new jadx.gui.ui.dialog.ADBDialog(mainWindow).setVisible(true);
        }
    }

    private static final class AvdTableModel extends AbstractTableModel {
        private static final String[] COLS = {"AVD Name", "Target", "ABI", "RAM (MB)", "Status", "ADB Serial"};
        private final List<AvdInfo> rows = new ArrayList<>();

        void setRows(List<AvdInfo> list) {
            rows.clear();
            rows.addAll(list);
            fireTableDataChanged();
        }

        AvdInfo getAt(int row) {
            return (row >= 0 && row < rows.size()) ? rows.get(row) : null;
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int col) { return COLS[col]; }
        @Override public Object getValueAt(int row, int col) {
            AvdInfo a = rows.get(row);
            return switch (col) {
                case 0 -> a.name();
                case 1 -> a.target();
                case 2 -> a.abi();
                case 3 -> a.ramMb();
                case 4 -> a.isRunning() ? "Running" : "Stopped";
                case 5 -> a.isRunning() ? a.runningSerial() : "-";
                default -> "";
            };
        }
    }
}

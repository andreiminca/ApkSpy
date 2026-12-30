package jadx.gui.ui;

import dev.apkjadx.core.ApktoolFacade;
import dev.apkjadx.core.TrafficProxy;
import dev.apkjadx.core.TrafficProxy.Decision;
import dev.apkjadx.core.TrafficProxy.Exchange;
import java.awt.*;
import java.awt.event.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;

/** Burp-style HTTP/HTTPS intercepting proxy and traffic inspector window. */
final class TrafficPanel extends JFrame {
    private record PendingPacket(boolean isRequest, String summary, String rawText, CompletableFuture<Decision> future) {}

    private static final Pattern PKG_PATTERN = Pattern.compile("package=\"([^\"]+)\"");
    private final MainWindow mainWindow;
    private TrafficProxy proxy;

    // Top bar
    private final JToggleButton startBtn = new JToggleButton("Start Proxy");
    private final JTextField portField = new JTextField("8888", 5);
    private final JComboBox<ApktoolFacade.AdbDevice> deviceBox = new JComboBox<>();
    private final JButton refreshDevBtn = new JButton("Refresh");
    private final JButton setProxyBtn = new JButton("Set ADB Proxy");
    private final JButton clearProxyBtn = new JButton("Clear Proxy");
    private final JButton pushCaBtn = new JButton("Push CA Cert");
    private final JButton runAppBtn = new JButton("Run App");
    private final JLabel statusLabel = new JLabel("Proxy stopped");

    // Intercept tab
    private final JToggleButton interceptBtn = new JToggleButton("Intercept is off");
    private final JButton forwardBtn = new JButton("Forward");
    private final JButton dropBtn = new JButton("Drop");
    private final JCheckBox interceptRespBox = new JCheckBox("Intercept Responses");
    private final JLabel queueLabel = new JLabel("Queue: 0");
    private final JLabel packetInfoLabel = new JLabel("No packet intercepted");
    private final JTextArea interceptArea = createEditor(true);
    private final Deque<PendingPacket> queue = new ArrayDeque<>();
    private PendingPacket activePacket;

    // History tab
    private final JTextField filterField = new JTextField(24);
    private final HistoryModel historyModel = new HistoryModel();
    private final JTable historyTable = new JTable(historyModel);
    private final JTextArea reqView = createEditor(false);
    private final JTextArea respView = createEditor(false);

    TrafficPanel(MainWindow mainWindow) {
        super("ApkSpy — Traffic Proxy (HTTP / HTTPS)");
        this.mainWindow = mainWindow;
        if (!mainWindow.getIconImages().isEmpty()) setIconImages(mainWindow.getIconImages());
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        setSize(1120, 740);
        setLocationRelativeTo(mainWindow);

        var root = new JPanel(new BorderLayout(0, 6));
        root.setBorder(new EmptyBorder(8, 8, 8, 8));
        root.add(buildTopBar(), BorderLayout.NORTH);

        var tabs = new JTabbedPane();
        tabs.addTab("Intercept", buildInterceptTab());
        tabs.addTab("HTTP History", buildHistoryTab());
        root.add(tabs, BorderLayout.CENTER);
        root.add(statusLabel, BorderLayout.SOUTH);

        setContentPane(root);
        refreshDevices();
        addWindowListener(new WindowAdapter() {
            @Override public void windowActivated(WindowEvent e) { refreshDevices(); }
        });
    }

    private JPanel buildTopBar() {
        var bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        bar.add(startBtn);
        bar.add(new JLabel("Port:"));
        bar.add(portField);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(new JLabel("Device:"));
        deviceBox.setPreferredSize(new Dimension(210, deviceBox.getPreferredSize().height));
        bar.add(deviceBox);
        bar.add(refreshDevBtn);
        bar.add(setProxyBtn);
        bar.add(clearProxyBtn);
        bar.add(pushCaBtn);
        bar.add(runAppBtn);

        startBtn.addActionListener(e -> toggleProxy());
        refreshDevBtn.addActionListener(e -> refreshDevices());
        setProxyBtn.addActionListener(e -> runAdbAction("Setting ADB proxy…", d -> TrafficProxy.setAdbProxy(d.serial(), parsePort()), "ADB proxy set to 127.0.0.1:" + parsePort()));
        clearProxyBtn.addActionListener(e -> runAdbAction("Clearing ADB proxy…", d -> TrafficProxy.clearAdbProxy(d.serial(), parsePort()), "ADB proxy cleared"));
        pushCaBtn.addActionListener(e -> pushCa());
        runAppBtn.addActionListener(e -> runLoadedApp());
        return bar;
    }

    private JPanel buildInterceptTab() {
        var panel = new JPanel(new BorderLayout(0, 6));
        var top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        forwardBtn.setEnabled(false);
        dropBtn.setEnabled(false);
        top.add(interceptBtn);
        top.add(forwardBtn);
        top.add(dropBtn);
        top.add(interceptRespBox);
        top.add(queueLabel);
        top.add(Box.createHorizontalStrut(10));
        top.add(packetInfoLabel);

        interceptBtn.addActionListener(e -> {
            boolean on = interceptBtn.isSelected();
            interceptBtn.setText(on ? "Intercept is on" : "Intercept is off");
            if (proxy != null) proxy.setInterceptRequests(on);
            if (!on) forwardAllQueued();
        });
        interceptRespBox.addActionListener(e -> {
            if (proxy != null) proxy.setInterceptResponses(interceptRespBox.isSelected());
        });
        forwardBtn.addActionListener(e -> resolveActive(true));
        dropBtn.addActionListener(e -> resolveActive(false));

        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(interceptArea), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildHistoryTab() {
        var panel = new JPanel(new BorderLayout(0, 6));
        var top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        top.add(new JLabel("Filter:"));
        top.add(filterField);
        var clearBtn = new JButton("Clear History");
        clearBtn.addActionListener(e -> {
            historyModel.clear();
            reqView.setText("");
            respView.setText("");
        });
        top.add(clearBtn);

        filterField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { historyModel.setFilter(filterField.getText()); }
            public void removeUpdate(DocumentEvent e) { historyModel.setFilter(filterField.getText()); }
            public void changedUpdate(DocumentEvent e) { historyModel.setFilter(filterField.getText()); }
        });

        historyTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        historyTable.getColumnModel().getColumn(0).setMaxWidth(55);
        historyTable.getColumnModel().getColumn(1).setMaxWidth(65);
        historyTable.getColumnModel().getColumn(2).setMaxWidth(75);
        historyTable.getColumnModel().getColumn(5).setMaxWidth(65);
        historyTable.getColumnModel().getColumn(6).setMaxWidth(80);
        historyTable.getColumnModel().getColumn(7).setMaxWidth(75);
        historyTable.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            int row = historyTable.getSelectedRow();
            Exchange ex = historyModel.getAt(row);
            if (ex != null) {
                reqView.setText(ex.requestText());
                reqView.setCaretPosition(0);
                respView.setText(ex.responseText());
                respView.setCaretPosition(0);
            }
        });

        var reqPane = new JPanel(new BorderLayout());
        reqPane.add(new JLabel(" Request"), BorderLayout.NORTH);
        reqPane.add(new JScrollPane(reqView), BorderLayout.CENTER);
        var respPane = new JPanel(new BorderLayout());
        respPane.add(new JLabel(" Response"), BorderLayout.NORTH);
        respPane.add(new JScrollPane(respView), BorderLayout.CENTER);
        var bottomSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, reqPane, respPane);
        bottomSplit.setResizeWeight(0.5);

        var mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(historyTable), bottomSplit);
        mainSplit.setResizeWeight(0.42);

        panel.add(top, BorderLayout.NORTH);
        panel.add(mainSplit, BorderLayout.CENTER);
        return panel;
    }

    private void toggleProxy() {
        if (startBtn.isSelected()) {
            try {
                int port = parsePort();
                TrafficProxy.ensureCa();
                proxy = new TrafficProxy(port);
                proxy.setInterceptRequests(interceptBtn.isSelected());
                proxy.setInterceptResponses(interceptRespBox.isSelected());
                proxy.setInterceptor((isReq, summary, raw) -> {
                    var fut = new CompletableFuture<Decision>();
                    SwingUtilities.invokeLater(() -> {
                        queue.addLast(new PendingPacket(isReq, summary, raw, fut));
                        showNextPacket();
                    });
                    return fut;
                });
                proxy.setHistoryListener(ex -> SwingUtilities.invokeLater(() -> historyModel.add(ex)));
                proxy.setErrorListener(err -> SwingUtilities.invokeLater(() -> statusLabel.setText("Proxy: " + err)));
                proxy.start();
                startBtn.setText("Stop Proxy");
                portField.setEnabled(false);
                statusLabel.setText("Proxy listening on 127.0.0.1:" + port + " (CA ready)");
            } catch (Exception ex) {
                startBtn.setSelected(false);
                JOptionPane.showMessageDialog(this, "Failed to start proxy:\n" + ex.getMessage(), "Proxy Error", JOptionPane.ERROR_MESSAGE);
            }
        } else {
            stopProxy();
        }
    }

    private void stopProxy() {
        forwardAllQueued();
        if (proxy != null) {
            proxy.close();
            proxy = null;
        }
        startBtn.setSelected(false);
        startBtn.setText("Start Proxy");
        portField.setEnabled(true);
        statusLabel.setText("Proxy stopped");
    }

    private void showNextPacket() {
        if (activePacket == null && !queue.isEmpty()) {
            activePacket = queue.pollFirst();
            packetInfoLabel.setText((activePacket.isRequest ? "REQUEST: " : "RESPONSE: ") + activePacket.summary);
            interceptArea.setText(activePacket.rawText);
            interceptArea.setCaretPosition(0);
            forwardBtn.setEnabled(true);
            dropBtn.setEnabled(true);
        }
        queueLabel.setText("Queue: " + queue.size());
    }

    private void resolveActive(boolean forward) {
        if (activePacket == null) return;
        PendingPacket cur = activePacket;
        activePacket = null;
        forwardBtn.setEnabled(false);
        dropBtn.setEnabled(false);
        packetInfoLabel.setText("No packet intercepted");
        byte[] bytes = forward ? interceptArea.getText().getBytes(StandardCharsets.UTF_8) : null;
        interceptArea.setText("");
        cur.future.complete(forward ? Decision.forward(bytes) : Decision.drop());
        showNextPacket();
    }

    private void forwardAllQueued() {
        if (activePacket != null) {
            PendingPacket cur = activePacket;
            activePacket = null;
            cur.future.complete(Decision.forward(interceptArea.getText().getBytes(StandardCharsets.UTF_8)));
            interceptArea.setText("");
        }
        while (!queue.isEmpty()) {
            PendingPacket p = queue.pollFirst();
            p.future.complete(Decision.forward(p.rawText.getBytes(StandardCharsets.UTF_8)));
        }
        forwardBtn.setEnabled(false);
        dropBtn.setEnabled(false);
        packetInfoLabel.setText("No packet intercepted");
        queueLabel.setText("Queue: 0");
    }

    private void refreshDevices() {
        new Thread(() -> {
            try {
                var list = ApktoolFacade.listDevices();
                SwingUtilities.invokeLater(() -> {
                    var prev = (ApktoolFacade.AdbDevice) deviceBox.getSelectedItem();
                    deviceBox.removeAllItems();
                    for (var d : list) deviceBox.addItem(d);
                    if (prev != null) {
                        for (int i = 0; i < deviceBox.getItemCount(); i++) {
                            if (deviceBox.getItemAt(i).serial().equals(prev.serial())) {
                                deviceBox.setSelectedIndex(i);
                                break;
                            }
                        }
                    }
                });
            } catch (Exception ignored) {}
        }, "apkspy-proxy-adb").start();
    }

    private interface AdbTask { void run(ApktoolFacade.AdbDevice dev) throws Exception; }

    private void runAdbAction(String busyText, AdbTask task, String doneText) {
        var dev = (ApktoolFacade.AdbDevice) deviceBox.getSelectedItem();
        if (dev == null) {
            JOptionPane.showMessageDialog(this, "No ADB device selected.", "ADB", JOptionPane.WARNING_MESSAGE);
            return;
        }
        statusLabel.setText(busyText);
        new Thread(() -> {
            try {
                task.run(dev);
                SwingUtilities.invokeLater(() -> statusLabel.setText(doneText));
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("ADB error");
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "ADB Error", JOptionPane.ERROR_MESSAGE);
                });
            }
        }, "apkspy-adb-op").start();
    }

    private void pushCa() {
        try {
            Path cer = TrafficProxy.ensureCa();
            var dev = (ApktoolFacade.AdbDevice) deviceBox.getSelectedItem();
            if (dev == null) {
                JOptionPane.showMessageDialog(this, "CA certificate ready at:\n" + cer, "Proxy CA", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            runAdbAction("Pushing CA cert…", d -> TrafficProxy.pushCaCert(d.serial(), cer),
                    "CA pushed to /sdcard/Download/apkspy-ca.cer — install it in Settings > Security > Encryption & credentials");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "CA Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void runLoadedApp() {
        String pkg = detectPackageName();
        if (pkg == null || pkg.isBlank()) {
            pkg = JOptionPane.showInputDialog(this, "Enter Android package name to launch:", "Run App", JOptionPane.QUESTION_MESSAGE);
        }
        if (pkg == null || pkg.isBlank()) return;
        String targetPkg = pkg.trim();
        runAdbAction("Launching " + targetPkg + "…", d -> TrafficProxy.launchApp(d.serial(), targetPkg), "Launched " + targetPkg);
    }

    private String detectPackageName() {
        try {
            var res = mainWindow.getWrapper().getResources();
            for (var r : res) {
                if ("AndroidManifest.xml".equalsIgnoreCase(r.getOriginalName())) {
                    String xml = r.loadContent().getText().getCodeStr();
                    var m = PKG_PATTERN.matcher(xml);
                    if (m.find()) return m.group(1);
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private int parsePort() {
        try {
            int p = Integer.parseInt(portField.getText().trim());
            return (p > 0 && p <= 65535) ? p : 8888;
        } catch (NumberFormatException e) {
            return 8888;
        }
    }

    private static JTextArea createEditor(boolean editable) {
        var area = new JTextArea();
        area.setEditable(editable);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        area.setBackground(new Color(0x151920));
        area.setForeground(new Color(0xd7e2ee));
        area.setCaretColor(new Color(0x45dafa));
        area.setTabSize(4);
        return area;
    }

    private static final class HistoryModel extends AbstractTableModel {
        private static final String[] COLS = {"#", "Proto", "Method", "Host", "Path", "Status", "Length", "Time (ms)"};
        private final List<Exchange> all = new ArrayList<>();
        private final List<Exchange> visible = new ArrayList<>();
        private String filter = "";

        void add(Exchange ex) {
            all.add(ex);
            if (matches(ex)) {
                visible.add(ex);
                int idx = visible.size() - 1;
                fireTableRowsInserted(idx, idx);
            }
        }

        void clear() {
            all.clear();
            visible.clear();
            fireTableDataChanged();
        }

        void setFilter(String f) {
            filter = f == null ? "" : f.trim().toLowerCase(Locale.ROOT);
            visible.clear();
            for (Exchange ex : all) if (matches(ex)) visible.add(ex);
            fireTableDataChanged();
        }

        private boolean matches(Exchange ex) {
            if (filter.isEmpty()) return true;
            return ex.host().toLowerCase(Locale.ROOT).contains(filter)
                    || ex.path().toLowerCase(Locale.ROOT).contains(filter)
                    || ex.method().toLowerCase(Locale.ROOT).contains(filter)
                    || String.valueOf(ex.status()).contains(filter);
        }

        Exchange getAt(int row) {
            return (row >= 0 && row < visible.size()) ? visible.get(row) : null;
        }

        @Override public int getRowCount() { return visible.size(); }
        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int col) { return COLS[col]; }
        @Override public Object getValueAt(int row, int col) {
            Exchange ex = visible.get(row);
            return switch (col) {
                case 0 -> ex.id();
                case 1 -> ex.scheme();
                case 2 -> ex.method();
                case 3 -> ex.host();
                case 4 -> ex.path();
                case 5 -> ex.status();
                case 6 -> ex.length();
                case 7 -> ex.durationMs();
                default -> "";
            };
        }
    }
}

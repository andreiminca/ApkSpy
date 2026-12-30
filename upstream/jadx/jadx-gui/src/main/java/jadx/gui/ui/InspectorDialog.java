package jadx.gui.ui;

import dev.apkjadx.core.ElfSymbolScanner;
import dev.apkjadx.core.ManifestRiskAnalyzer;
import jadx.api.JavaClass;
import jadx.api.ResourceFile;
import jadx.gui.treemodel.JClass;
import jadx.gui.treemodel.JResource;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;

/** JEB-style static reverse-engineering inspector: Attack Surface, Exported Components, Native .so Strings, Resources, URLs, Crypto, and Secrets. */
final class InspectorDialog extends JDialog {
    private record Finding(String category, String location, JavaClass cls, ResourceFile res, int line, String snippet) {}
    private record ComponentEntry(String type, String className, boolean exported, String permission) {}
    private record JniEntry(String lib, String rawSymbol, String javaClass, String javaMethod) {}

    private static final int MAX_FINDINGS = 25000;
    private static final Pattern URL_PAT = Pattern.compile("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+");
    private static final Pattern SECRET_PAT = Pattern.compile("(?i)(api[_-]?key|secret|token|password|bearer|private[_-]?key|aws_|AIza[0-9A-Za-z\\-_]{16,})");
    private static final Pattern CRYPTO_PAT = Pattern.compile("\\b(Cipher|SecretKeySpec|IvParameterSpec|MessageDigest|KeyStore|TrustManager|X509TrustManager|HostnameVerifier|CertificatePinner|SSLContext)\\b");
    private static final Pattern EXEC_PAT = Pattern.compile("\\b(Runtime\\.getRuntime\\(\\)\\.exec|ProcessBuilder|DexClassLoader|PathClassLoader|System\\.loadLibrary|System\\.load)\\b");
    private static final Pattern IPC_PAT = Pattern.compile("\\b(SharedPreferences|getSharedPreferences|SQLiteDatabase|openOrCreateDatabase|ContentResolver|sendBroadcast|startActivity)\\b");

    private final MainWindow mainWindow;
    private final JTextArea manifestArea = createReadOnlyArea();
    private final ComponentModel compModel = new ComponentModel();
    private final JTable compTable = new JTable(compModel);
    private final JComboBox<String> categoryBox = new JComboBox<>(new String[]{
            "All", "URLs", "Secrets / Keys", "Crypto / SSL", "Dynamic / Native", "Storage / IPC", "Resources", "Native (.so)"});
    private final JTextField searchField = new JTextField(22);
    private final FindingsModel model = new FindingsModel();
    private final JTable table = new JTable(model);
    private final JniModel jniModel = new JniModel();
    private final JTable jniTable = new JTable(jniModel);
    private final JLabel statusLabel = new JLabel("Ready");
    private final java.util.concurrent.ExecutorService scanPool = new java.util.concurrent.ThreadPoolExecutor(
            1, 2, 30L, java.util.concurrent.TimeUnit.SECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(8),
            r -> {
                Thread t = new Thread(r, "apkspy-inspector");
                t.setDaemon(true);
                return t;
            },
            new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());

    @Override
    public void dispose() {
        scanPool.shutdownNow();
        super.dispose();
    }

    InspectorDialog(MainWindow mainWindow) {
        super(mainWindow, "ApkSpy — Reverse Engineering Inspector", false);
        this.mainWindow = mainWindow;
        setSize(1020, 660);
        setLocationRelativeTo(mainWindow);

        var tabs = new JTabbedPane();
        tabs.addTab("Strings, URLs, Secrets & .so", buildFindingsTab());
        tabs.addTab("Components & Attack Surface", buildAttackSurfaceTab());
        tabs.addTab("Native (.so) JNI Symbols", buildJniTab());

        var root = new JPanel(new BorderLayout(6, 6));
        root.setBorder(new EmptyBorder(8, 10, 8, 10));
        root.add(tabs, BorderLayout.CENTER);
        root.add(statusLabel, BorderLayout.SOUTH);
        setContentPane(root);

        analyzeAttackSurface();
        scanAll();
    }

    private JPanel buildFindingsTab() {
        var panel = new JPanel(new BorderLayout(0, 6));
        var top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        top.add(new JLabel("Category:"));
        top.add(categoryBox);
        top.add(new JLabel("Filter:"));
        top.add(searchField);
        var rescanBtn = new JButton("Rescan");
        rescanBtn.addActionListener(e -> scanAll());
        top.add(rescanBtn);

        Runnable applyFilter = () -> {
            String cat = (String) categoryBox.getSelectedItem();
            String q = searchField.getText();
            mainWindow.setSessionInspectorFilters(cat, q);
            model.setFilter(cat, q);
        };
        categoryBox.setSelectedItem(mainWindow.getSessionInspectorCategory());
        searchField.setText(mainWindow.getSessionInspectorFilter());
        applyFilter.run();
        categoryBox.addActionListener(e -> applyFilter.run());
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { applyFilter.run(); }
            public void removeUpdate(DocumentEvent e) { applyFilter.run(); }
            public void changedUpdate(DocumentEvent e) { applyFilter.run(); }
        });

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(0).setMaxWidth(135);
        table.getColumnModel().getColumn(2).setMaxWidth(65);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    Finding f = model.getAt(table.getSelectedRow());
                    if (f != null) jumpTo(f);
                }
            }
        });

        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    private JSplitPane buildAttackSurfaceTab() {
        compTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        compTable.getColumnModel().getColumn(0).setMaxWidth(95);
        compTable.getColumnModel().getColumn(2).setMaxWidth(80);
        compTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    ComponentEntry entry = compModel.getAt(compTable.getSelectedRow());
                    if (entry != null) jumpToClassName(entry.className());
                }
            }
        });
        var compPanel = new JPanel(new BorderLayout());
        compPanel.add(new JLabel(" Components (double-click to open class)"), BorderLayout.NORTH);
        compPanel.add(new JScrollPane(compTable), BorderLayout.CENTER);

        var split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, compPanel, new JScrollPane(manifestArea));
        split.setResizeWeight(0.45);
        return split;
    }

    private JPanel buildJniTab() {
        jniTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        jniTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    JniEntry entry = jniModel.getAt(jniTable.getSelectedRow());
                    if (entry != null && !entry.javaClass().isEmpty()) {
                        jumpToClassName(entry.javaClass());
                    }
                }
            }
        });
        var p = new JPanel(new BorderLayout(0, 4));
        p.add(new JLabel(" Exported ELF .so symbols & JNI Java_* mappings (double-click to open Java class)"), BorderLayout.NORTH);
        p.add(new JScrollPane(jniTable), BorderLayout.CENTER);
        return p;
    }

    private void jumpToClassName(String className) {
        try {
            var decompiler = mainWindow.getWrapper().getCurrentDecompiler().orElse(null);
            if (decompiler == null) return;
            for (JavaClass cls : decompiler.getClasses()) {
                if (cls.getFullName().equals(className) || cls.getRawName().equals(className)) {
                    JClass jCls = mainWindow.getCacheObject().getNodeCache().makeFrom(cls);
                    mainWindow.getTabsController().codeJump(jCls);
                    return;
                }
            }
            JOptionPane.showMessageDialog(this, "Class not found in DEX: " + className, "Inspector", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ignored) {}
    }

    private void jumpTo(Finding f) {
        try {
            if (f.cls() != null) {
                JClass jCls = mainWindow.getCacheObject().getNodeCache().makeFrom(f.cls());
                mainWindow.getTabsController().codeJump(jCls);
                SwingUtilities.invokeLater(() -> {
                    var comp = mainWindow.getTabbedPane().getSelectedContentPanel();
                    if (comp instanceof jadx.gui.ui.codearea.ClassCodeContentPanel ccp) {
                        try {
                            int off = ccp.getCodeArea().getLineStartOffset(Math.max(0, f.line() - 1));
                            ccp.getCodeArea().setCaretPosition(off);
                            ccp.scrollToPos(off);
                        } catch (Exception ignored) {}
                    }
                });
            } else if (f.res() != null) {
                var jRes = new JResource(f.res(), f.res().getOriginalName(), JResource.JResType.FILE);
                mainWindow.getTabsController().codeJump(jRes);
            }
        } catch (Exception ignored) {}
    }

    private void analyzeAttackSurface() {
        manifestArea.setText("Analyzing AndroidManifest.xml and native libraries…");
        scanPool.execute(() -> {
            var sb = new StringBuilder();
            var nativeLibs = new ArrayList<String>();
            var comps = new ArrayList<ComponentEntry>();
            String manifestXml = null;
            try {
                for (ResourceFile rf : mainWindow.getWrapper().getResources()) {
                    String name = rf.getOriginalName();
                    if ("AndroidManifest.xml".equalsIgnoreCase(name)) {
                        manifestXml = rf.loadContent().getText().getCodeStr();
                    } else if (name.endsWith(".so")) {
                        nativeLibs.add(name);
                    }
                }
            } catch (Exception ex) {
                sb.append("Error reading resources: ").append(ex.getMessage()).append('\n');
            }

            sb.append("=== NATIVE LIBRARIES (.so) ===\n");
            if (nativeLibs.isEmpty()) sb.append("None (pure Dalvik/DEX)\n");
            else nativeLibs.forEach(l -> sb.append("  • ").append(l).append('\n'));

            sb.append("\n=== MANIFEST SECURITY ===\n");
            if (manifestXml == null) {
                sb.append("AndroidManifest.xml not decoded.\n");
            } else {
                String pkg = findMatch(manifestXml, "package=\"([^\"]+)\"");
                appendMatch(sb, "Package", manifestXml, "package=\"([^\"]+)\"");
                appendMatch(sb, "Debuggable", manifestXml, "android:debuggable=\"([^\"]+)\"");
                appendMatch(sb, "AllowBackup", manifestXml, "android:allowBackup=\"([^\"]+)\"");
                appendMatch(sb, "CleartextTraffic", manifestXml, "android:usesCleartextTraffic=\"([^\"]+)\"");
                appendMatch(sb, "NetworkSecurityConfig", manifestXml, "android:networkSecurityConfig=\"([^\"]+)\"");

                Matcher comp = Pattern.compile("<(activity|service|receiver|provider)\\b([^>]*)>").matcher(manifestXml);
                while (comp.find()) {
                    String tag = comp.group(1);
                    String attrs = comp.group(2);
                    String cname = findMatch(attrs, "android:name=\"([^\"]+)\"");
                    if (cname != null) {
                        if (cname.startsWith(".") && pkg != null) cname = pkg + cname;
                        boolean exp = "true".equals(findMatch(attrs, "android:exported=\"([^\"]+)\""));
                        String perm = findMatch(attrs, "android:permission=\"([^\"]+)\"");
                        comps.add(new ComponentEntry(tag, cname, exp, perm == null ? "" : perm));
                    }
                }

                sb.append("\nPermissions:\n");
                Matcher perm = Pattern.compile("<uses-permission\\b[^>]*android:name=\"([^\"]+)\"").matcher(manifestXml);
                while (perm.find()) sb.append("  • ").append(perm.group(1)).append('\n');
                sb.append('\n').append(ManifestRiskAnalyzer.formatReport(manifestXml));
            }
            String report = sb.toString();
            SwingUtilities.invokeLater(() -> {
                compModel.setRows(comps);
                manifestArea.setText(report);
                manifestArea.setCaretPosition(0);
            });
        });
    }

    private static String findMatch(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static void appendMatch(StringBuilder sb, String label, String xml, String regex) {
        String val = findMatch(xml, regex);
        sb.append(String.format("%-22s: %s%n", label, val != null ? val : "(not set)"));
    }

    private void scanAll() {
        statusLabel.setText("Scanning DEX classes, XML resources, and .so native binaries…");
        scanPool.execute(() -> {
            List<Finding> found = new ArrayList<>();
            List<JniEntry> jniFound = new ArrayList<>();
            try {
                var decompiler = mainWindow.getWrapper().getCurrentDecompiler().orElse(null);
                if (decompiler != null) {
                    for (JavaClass cls : decompiler.getClasses()) {
                        String code = cls.getCode();
                        if (code == null || code.isEmpty()) continue;
                        String[] lines = code.split("\\R");
                        for (int i = 0; i < lines.length; i++) {
                            String l = lines[i].trim();
                            if (l.isEmpty() || l.startsWith("import ") || l.startsWith("package ")) continue;
                            if (URL_PAT.matcher(l).find()) found.add(new Finding("URLs", cls.getFullName(), cls, null, i + 1, l));
                            if (SECRET_PAT.matcher(l).find()) found.add(new Finding("Secrets / Keys", cls.getFullName(), cls, null, i + 1, l));
                            if (CRYPTO_PAT.matcher(l).find()) found.add(new Finding("Crypto / SSL", cls.getFullName(), cls, null, i + 1, l));
                            if (EXEC_PAT.matcher(l).find()) found.add(new Finding("Dynamic / Native", cls.getFullName(), cls, null, i + 1, l));
                            if (IPC_PAT.matcher(l).find()) found.add(new Finding("Storage / IPC", cls.getFullName(), cls, null, i + 1, l));
                            if (found.size() >= MAX_FINDINGS) break;
                        }
                        if (found.size() >= MAX_FINDINGS) break;
                    }
                }
                for (ResourceFile rf : mainWindow.getWrapper().getResources()) {
                    if (found.size() >= MAX_FINDINGS) break;
                    String name = rf.getOriginalName();
                    if (name.endsWith(".xml") || name.endsWith(".json") || name.endsWith(".properties") || name.endsWith(".txt")) {
                        String text = rf.loadContent().getText().getCodeStr();
                        if (text != null) {
                            String[] lines = text.split("\\R");
                            for (int i = 0; i < lines.length; i++) {
                                String l = lines[i].trim();
                                if (URL_PAT.matcher(l).find() || SECRET_PAT.matcher(l).find()) {
                                    found.add(new Finding("Resources", name, null, rf, i + 1, l));
                                    if (found.size() >= MAX_FINDINGS) break;
                                }
                            }
                        }
                    } else if (name.endsWith(".so")) {
                        var ze = rf.getZipEntry();
                        byte[] raw = ze != null ? ze.getBytes() : null;
                        if (raw != null) {
                            for (var sym : ElfSymbolScanner.scan(raw)) {
                                if (sym.isJni() || jniFound.size() < 2000) {
                                    jniFound.add(new JniEntry(name, sym.rawSymbol(), sym.javaClass(), sym.javaMethod()));
                                }
                            }
                            for (String s : extractAsciiStrings(raw, 6)) {
                                if (URL_PAT.matcher(s).find() || SECRET_PAT.matcher(s).find() || s.startsWith("Java_") || s.contains("/system/") || s.contains("SSL")) {
                                    found.add(new Finding("Native (.so)", name, null, null, 0, s));
                                    if (found.size() >= MAX_FINDINGS) break;
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
            SwingUtilities.invokeLater(() -> {
                model.setAll(found);
                jniModel.setRows(jniFound);
                statusLabel.setText("Found " + found.size() + " items & " + jniFound.size() + " .so symbols (double-click to jump)");
            });
        });
    }

    private static List<String> extractAsciiStrings(byte[] data, int minLen) {
        List<String> out = new ArrayList<>();
        var buf = new ByteArrayOutputStream();
        for (byte b : data) {
            if (b >= 32 && b <= 126) {
                buf.write(b);
            } else {
                if (buf.size() >= minLen) out.add(buf.toString(StandardCharsets.US_ASCII));
                buf.reset();
            }
        }
        if (buf.size() >= minLen) out.add(buf.toString(StandardCharsets.US_ASCII));
        return out;
    }

    private static JTextArea createReadOnlyArea() {
        var area = new JTextArea();
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        area.setBackground(new Color(0x151920));
        area.setForeground(new Color(0xd7e2ee));
        return area;
    }

    private static final class FindingsModel extends AbstractTableModel {
        private static final String[] COLS = {"Category", "Location", "Line", "Snippet"};
        private final List<Finding> all = new ArrayList<>();
        private final List<Finding> visible = new ArrayList<>();
        private String cat = "All", text = "";

        void setAll(List<Finding> list) {
            all.clear();
            all.addAll(list);
            refilter();
        }

        void setFilter(String cat, String text) {
            this.cat = cat == null ? "All" : cat;
            this.text = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
            refilter();
        }

        private void refilter() {
            visible.clear();
            for (Finding f : all) {
                if (!"All".equals(cat) && !f.category().equals(cat)) continue;
                if (!text.isEmpty() && !f.snippet().toLowerCase(Locale.ROOT).contains(text)
                        && !f.location().toLowerCase(Locale.ROOT).contains(text)) continue;
                visible.add(f);
            }
            fireTableDataChanged();
        }

        Finding getAt(int row) {
            return (row >= 0 && row < visible.size()) ? visible.get(row) : null;
        }

        @Override public int getRowCount() { return visible.size(); }
        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int col) { return COLS[col]; }
        @Override public Object getValueAt(int row, int col) {
            Finding f = visible.get(row);
            return switch (col) {
                case 0 -> f.category();
                case 1 -> f.location();
                case 2 -> f.line() > 0 ? f.line() : "-";
                case 3 -> f.snippet();
                default -> "";
            };
        }
    }

    private static final class ComponentModel extends AbstractTableModel {
        private static final String[] COLS = {"Type", "Class Name", "Exported", "Permission"};
        private final List<ComponentEntry> rows = new ArrayList<>();

        void setRows(List<ComponentEntry> list) {
            rows.clear();
            rows.addAll(list);
            fireTableDataChanged();
        }

        ComponentEntry getAt(int row) {
            return (row >= 0 && row < rows.size()) ? rows.get(row) : null;
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int col) { return COLS[col]; }
        @Override public Object getValueAt(int row, int col) {
            ComponentEntry e = rows.get(row);
            return switch (col) {
                case 0 -> e.type();
                case 1 -> e.className();
                case 2 -> e.exported() ? "TRUE" : "false";
                case 3 -> e.permission();
                default -> "";
            };
        }
    }

    private static final class JniModel extends AbstractTableModel {
        private static final String[] COLS = {"Library (.so)", "Native Symbol", "Java Class", "Java Method"};
        private final List<JniEntry> rows = new ArrayList<>();

        void setRows(List<JniEntry> list) {
            rows.clear();
            rows.addAll(list);
            fireTableDataChanged();
        }

        JniEntry getAt(int r) { return r >= 0 && r < rows.size() ? rows.get(r) : null; }
        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int c) { return COLS[c]; }
        @Override public Object getValueAt(int r, int c) {
            JniEntry e = rows.get(r);
            return switch (c) { case 0 -> e.lib(); case 1 -> e.rawSymbol(); case 2 -> e.javaClass(); default -> e.javaMethod(); };
        }
    }
}

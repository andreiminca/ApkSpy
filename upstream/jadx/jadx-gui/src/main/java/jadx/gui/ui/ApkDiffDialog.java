package jadx.gui.ui;

import dev.apkjadx.core.ApkDiff;
import jadx.gui.ui.codearea.AbstractCodeArea;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;

/** Compare two APK versions: classes/methods added/removed/modified, Manifest, permissions, exported components, and side-by-side diff. */
final class ApkDiffDialog extends JDialog {
    private final MainWindow mainWindow;
    private final JTextField v1Field = new JTextField(30);
    private final JTextField v2Field = new JTextField(30);
    private final JButton compareBtn = new JButton("Compare APKs");
    private final JComboBox<String> kindFilter = new JComboBox<>(new String[]{"All", "MODIFIED", "ADDED", "REMOVED"});
    private final JCheckBox hideCosmeticBox = new JCheckBox("Hide Cosmetic (.line) Diffs", true);
    private final JTextField searchField = new JTextField(18);
    private final ClassDiffModel classModel = new ClassDiffModel();
    private final JTable classTable = new JTable(classModel);
    private final JTextArea manifestSummary = new JTextArea(7, 80);
    private final RSyntaxTextArea manifestV1 = new RSyntaxTextArea();
    private final RSyntaxTextArea manifestV2 = new RSyntaxTextArea();
    private final JLabel statusLabel = new JLabel("Select APK v1 and APK v2, then click Compare APKs.");
    private ApkDiff.Result lastResult;

    ApkDiffDialog(MainWindow mainWindow, Path currentApk) {
        super(mainWindow, "ApkSpy — Compare APKs (v1 vs v2)", false);
        this.mainWindow = mainWindow;
        setSize(1080, 700);
        setLocationRelativeTo(mainWindow);

        if (currentApk != null) {
            v1Field.setText(currentApk.toAbsolutePath().toString());
        }

        var top = new JPanel(new GridBagLayout());
        top.setBorder(new EmptyBorder(6, 8, 6, 8));
        var c = new GridBagConstraints();
        c.insets = new Insets(3, 4, 3, 4);
        c.fill = GridBagConstraints.HORIZONTAL;

        c.gridx = 0; c.gridy = 0; c.weightx = 0;
        top.add(new JLabel("APK v1 (Base):"), c);
        c.gridx = 1; c.weightx = 1;
        top.add(v1Field, c);
        var b1 = new JButton("Browse...");
        b1.addActionListener(e -> browseApk(v1Field));
        c.gridx = 2; c.weightx = 0;
        top.add(b1, c);

        c.gridx = 0; c.gridy = 1; c.weightx = 0;
        top.add(new JLabel("APK v2 (Target):"), c);
        c.gridx = 1; c.weightx = 1;
        top.add(v2Field, c);
        var b2 = new JButton("Browse...");
        b2.addActionListener(e -> browseApk(v2Field));
        c.gridx = 2; c.weightx = 0;
        top.add(b2, c);

        compareBtn.addActionListener(e -> runCompare());
        c.gridx = 3; c.gridy = 0; c.gridheight = 2; c.fill = GridBagConstraints.BOTH;
        top.add(compareBtn, c);

        var tabs = new JTabbedPane();
        tabs.addTab("Classes & Methods", buildClassesTab());
        tabs.addTab("AndroidManifest & Permissions", buildManifestTab());

        var root = new JPanel(new BorderLayout(6, 6));
        root.setBorder(new EmptyBorder(8, 10, 8, 10));
        root.add(top, BorderLayout.NORTH);
        root.add(tabs, BorderLayout.CENTER);
        root.add(statusLabel, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private JPanel buildClassesTab() {
        var panel = new JPanel(new BorderLayout(0, 6));
        var filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        filterBar.add(new JLabel("Change:"));
        filterBar.add(kindFilter);
        filterBar.add(hideCosmeticBox);
        filterBar.add(new JLabel("Class Filter:"));
        filterBar.add(searchField);
        var diffBtn = new JButton("Side-by-Side Diff");
        diffBtn.addActionListener(e -> openSelectedDiff());
        filterBar.add(diffBtn);
        var jsonBtn = new JButton("Export JSON...");
        jsonBtn.addActionListener(e -> exportDiff(true));
        var htmlBtn = new JButton("Export HTML...");
        htmlBtn.addActionListener(e -> exportDiff(false));
        filterBar.add(jsonBtn);
        filterBar.add(htmlBtn);

        Runnable applyFilter = () -> classModel.setFilter(
                (String) kindFilter.getSelectedItem(), searchField.getText(), hideCosmeticBox.isSelected());
        kindFilter.addActionListener(e -> applyFilter.run());
        hideCosmeticBox.addActionListener(e -> applyFilter.run());
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { applyFilter.run(); }
            public void removeUpdate(DocumentEvent e) { applyFilter.run(); }
            public void changedUpdate(DocumentEvent e) { applyFilter.run(); }
        });

        classTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        classTable.getColumnModel().getColumn(0).setMaxWidth(95);
        classTable.getColumnModel().getColumn(2).setMaxWidth(210);
        classTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    openSelectedDiff();
                }
            }
        });

        panel.add(filterBar, BorderLayout.NORTH);
        panel.add(new JScrollPane(classTable), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildManifestTab() {
        manifestSummary.setEditable(false);
        manifestSummary.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        configureEditor(manifestV1, SyntaxConstants.SYNTAX_STYLE_XML);
        configureEditor(manifestV2, SyntaxConstants.SYNTAX_STYLE_XML);
        var sp1 = new RTextScrollPane(manifestV1);
        var sp2 = new RTextScrollPane(manifestV2);
        sp1.getVerticalScrollBar().addAdjustmentListener(e -> sp2.getVerticalScrollBar().setValue(e.getValue()));

        var left = new JPanel(new BorderLayout());
        left.add(new JLabel(" v1 AndroidManifest.xml"), BorderLayout.NORTH);
        left.add(sp1, BorderLayout.CENTER);
        var right = new JPanel(new BorderLayout());
        right.add(new JLabel(" v2 AndroidManifest.xml"), BorderLayout.NORTH);
        right.add(sp2, BorderLayout.CENTER);

        var xmlSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        xmlSplit.setResizeWeight(0.5);

        var mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(manifestSummary), xmlSplit);
        mainSplit.setResizeWeight(0.25);
        var panel = new JPanel(new BorderLayout());
        panel.add(mainSplit, BorderLayout.CENTER);
        return panel;
    }

    private void configureEditor(RSyntaxTextArea area, String syntax) {
        area.setEditable(false);
        area.setSyntaxEditingStyle(syntax);
        mainWindow.getEditorThemeManager().apply(area);
    }

    private void browseApk(JTextField target) {
        var chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Android APK (*.apk)", "apk"));
        if (!target.getText().isBlank()) {
            chooser.setSelectedFile(new java.io.File(target.getText().trim()));
        }
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            target.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void runCompare() {
        Path p1 = Path.of(v1Field.getText().trim());
        Path p2 = Path.of(v2Field.getText().trim());
        if (!Files.isRegularFile(p1) || !Files.isRegularFile(p2)) {
            JOptionPane.showMessageDialog(this, "Both APK v1 and APK v2 must exist.", "Compare APKs", JOptionPane.WARNING_MESSAGE);
            return;
        }
        compareBtn.setEnabled(false);
        statusLabel.setText("Comparing APKs (loading DEX + Manifest)...");
        new SwingWorker<ApkDiff.Result, Void>() {
            @Override protected ApkDiff.Result doInBackground() {
                return ApkDiff.compare(p1, p2);
            }
            @Override protected void done() {
                compareBtn.setEnabled(true);
                try {
                    ApkDiff.Result res = get();
                    lastResult = res;
                    classModel.setAll(res.classes());
                    showManifest(res.manifest());
                    long add = res.classes().stream().filter(c -> c.kind() == ApkDiff.Kind.ADDED).count();
                    long rem = res.classes().stream().filter(c -> c.kind() == ApkDiff.Kind.REMOVED).count();
                    long mod = res.classes().stream().filter(c -> c.kind() == ApkDiff.Kind.MODIFIED).count();
                    statusLabel.setText(String.format(
                            "Semantic Diff: %d functional, %d cosmetic | %d modified, %d added, %d removed | Native .so: %d | Manifest %s",
                            res.functionalClassCount(), res.cosmeticClassCount(), mod, add, rem,
                            res.nativeLibChangeCount(), res.manifest().changed() ? "CHANGED" : "unchanged"));
                } catch (Exception ex) {
                    statusLabel.setText("Diff failed");
                    JOptionPane.showMessageDialog(ApkDiffDialog.this, ex.getMessage(), "Compare APKs Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void showManifest(ApkDiff.ManifestDiff m) {
        var sb = new StringBuilder();
        sb.append("AndroidManifest.xml: ").append(m.changed() ? "MODIFIED" : "Unchanged").append('\n');
        sb.append("Added Permissions (").append(m.addedPermissions().size()).append("): ").append(m.addedPermissions()).append('\n');
        sb.append("Removed Permissions (").append(m.removedPermissions().size()).append("): ").append(m.removedPermissions()).append('\n');
        sb.append("Added Exported Components (").append(m.addedExported().size()).append("): ").append(m.addedExported()).append('\n');
        sb.append("Removed Exported Components (").append(m.removedExported().size()).append("): ").append(m.removedExported()).append('\n');
        manifestSummary.setText(sb.toString());
        manifestSummary.setCaretPosition(0);
        manifestV1.setText(m.v1Xml());
        manifestV1.setCaretPosition(0);
        manifestV2.setText(m.v2Xml());
        manifestV2.setCaretPosition(0);
    }

    private void openSelectedDiff() {
        ApkDiff.ClassDiff cd = classModel.getAt(classTable.getSelectedRow());
        if (cd == null) return;
        var dlg = new JDialog(this, "Side-by-Side Diff — " + cd.className(), false);
        dlg.setSize(1060, 680);
        dlg.setLocationRelativeTo(this);

        var methodList = new JComboBox<String>();
        methodList.addItem("<Full Class Smali>");
        for (var md : cd.methods()) {
            methodList.addItem("[" + md.kind() + "] " + md.methodId());
        }

        var leftArea = new RSyntaxTextArea();
        var rightArea = new RSyntaxTextArea();
        configureEditor(leftArea, AbstractCodeArea.SYNTAX_STYLE_SMALI);
        configureEditor(rightArea, AbstractCodeArea.SYNTAX_STYLE_SMALI);

        var spL = new RTextScrollPane(leftArea);
        var spR = new RTextScrollPane(rightArea);
        spL.getVerticalScrollBar().addAdjustmentListener(e -> spR.getVerticalScrollBar().setValue(e.getValue()));

        Runnable updateText = () -> {
            int idx = methodList.getSelectedIndex();
            String t1, t2;
            if (idx <= 0) {
                t1 = cd.v1Smali();
                t2 = cd.v2Smali();
            } else {
                var md = cd.methods().get(idx - 1);
                t1 = md.v1Smali();
                t2 = md.v2Smali();
            }
            leftArea.setText(t1);
            rightArea.setText(t2);
            highlightSideBySideDiff(leftArea, rightArea, t1, t2);
            leftArea.setCaretPosition(0);
            rightArea.setCaretPosition(0);
        };
        methodList.addActionListener(e -> updateText.run());
        if (!cd.methods().isEmpty()) {
            methodList.setSelectedIndex(1);
        } else {
            updateText.run();
        }

        var top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        top.add(new JLabel("Scope:"));
        top.add(methodList);

        var pL = new JPanel(new BorderLayout());
        pL.add(new JLabel(" v1 (Base)"), BorderLayout.NORTH);
        pL.add(spL, BorderLayout.CENTER);
        var pR = new JPanel(new BorderLayout());
        pR.add(new JLabel(" v2 (Target)"), BorderLayout.NORTH);
        pR.add(spR, BorderLayout.CENTER);
        var split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, pL, pR);
        split.setResizeWeight(0.5);

        dlg.add(top, BorderLayout.NORTH);
        dlg.add(split, BorderLayout.CENTER);
        dlg.setVisible(true);
    }

    private static void highlightSideBySideDiff(RSyntaxTextArea left, RSyntaxTextArea right, String t1, String t2) {
        left.removeAllLineHighlights();
        right.removeAllLineHighlights();
        String[] l1 = t1.split("\n", -1);
        String[] l2 = t2.split("\n", -1);
        Set<String> s1 = new HashSet<>(Arrays.asList(l1));
        Set<String> s2 = new HashSet<>(Arrays.asList(l2));
        Color remBg = new Color(0x5c1d24);
        Color addBg = new Color(0x1b4332);
        try {
            for (int i = 0; i < l1.length; i++) {
                if (!l1[i].isBlank() && !s2.contains(l1[i])) left.addLineHighlight(i, remBg);
            }
            for (int i = 0; i < l2.length; i++) {
                if (!l2[i].isBlank() && !s1.contains(l2[i])) right.addLineHighlight(i, addBg);
            }
        } catch (Exception ignored) {}
    }

    private void exportDiff(boolean json) {
        if (lastResult == null) {
            JOptionPane.showMessageDialog(this, "Run Compare APKs first.", "Export Diff", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        var chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File(json ? "apk-diff.json" : "apk-diff.html"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                String content = json ? ApkDiff.toJson(lastResult) : ApkDiff.toHtml(lastResult);
                Files.writeString(chooser.getSelectedFile().toPath(), content);
                statusLabel.setText("Exported diff report to " + chooser.getSelectedFile().getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Export Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static final class ClassDiffModel extends AbstractTableModel {
        private List<ApkDiff.ClassDiff> all = List.of();
        private List<ApkDiff.ClassDiff> filtered = List.of();
        private String kind = "All";
        private String query = "";
        private boolean hideCosmetic = true;

        void setAll(List<ApkDiff.ClassDiff> list) {
            this.all = list;
            refilter();
        }

        void setFilter(String kind, String query, boolean hideCosmetic) {
            this.kind = kind == null ? "All" : kind;
            this.query = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
            this.hideCosmetic = hideCosmetic;
            refilter();
        }

        private void refilter() {
            filtered = all.stream().filter(c -> {
                if (hideCosmetic && c.cosmeticOnly()) return false;
                if (!"All".equals(kind) && !c.kind().name().equals(kind)) return false;
                return query.isEmpty() || c.className().toLowerCase(Locale.ROOT).contains(query);
            }).toList();
            fireTableDataChanged();
        }

        ApkDiff.ClassDiff getAt(int row) {
            return row >= 0 && row < filtered.size() ? filtered.get(row) : null;
        }

        @Override public int getRowCount() { return filtered.size(); }
        @Override public int getColumnCount() { return 4; }
        @Override public String getColumnName(int col) {
            return switch (col) {
                case 0 -> "Change";
                case 1 -> "Class";
                case 2 -> "Methods Summary";
                default -> "Semantic";
            };
        }
        @Override public Object getValueAt(int row, int col) {
            var c = filtered.get(row);
            return switch (col) {
                case 0 -> c.kind().name();
                case 1 -> c.className();
                case 2 -> c.summary();
                default -> c.cosmeticOnly() ? "Cosmetic (.line)" : "Functional";
            };
        }
    }
}

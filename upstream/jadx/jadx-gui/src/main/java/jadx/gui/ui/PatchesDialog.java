package jadx.gui.ui;

import dev.apkjadx.core.BypassPresets;
import dev.apkjadx.core.PatchManager;
import dev.apkjadx.core.PatchManager.PatchEntry;
import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.text.DefaultHighlighter;

/** Interactive Patch Manager: list, toggle Active/Disabled, view Smali diff, revert, and export JSON. */
final class PatchesDialog extends JDialog {
    private final MainWindow mainWindow;
    private final PatchManager manager;
    private final PatchTableModel model = new PatchTableModel();
    private final JTable table = new JTable(model);
    private final JTextArea diffArea = new JTextArea();

    PatchesDialog(MainWindow mainWindow, PatchManager manager) {
        super(mainWindow, "ApkSpy — Patch Manager", false);
        this.mainWindow = mainWindow;
        this.manager = manager;
        setSize(920, 560);
        setLocationRelativeTo(mainWindow);

        var root = new JPanel(new BorderLayout(6, 6));
        root.setBorder(new EmptyBorder(8, 10, 8, 10));

        var top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        var toggleBtn = new JButton("Toggle Active / Disabled");
        var revertBtn = new JButton("Revert Patch");
        var importBtn = new JButton("Import JSON...");
        var exportBtn = new JButton("Export JSON...");
        var bypassBtn = new JButton("SSL / Root Bypass...");
        var refreshBtn = new JButton("Refresh");

        toggleBtn.addActionListener(e -> toggleSelected());
        revertBtn.addActionListener(e -> revertSelected());
        importBtn.addActionListener(e -> importJson());
        exportBtn.addActionListener(e -> exportJson());
        bypassBtn.addActionListener(e -> scanBypassPresets());
        refreshBtn.addActionListener(e -> reload());

        top.add(toggleBtn);
        top.add(revertBtn);
        top.add(importBtn);
        top.add(exportBtn);
        top.add(bypassBtn);
        top.add(refreshBtn);
        root.add(top, BorderLayout.NORTH);

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(0).setMaxWidth(45);
        table.getColumnModel().getColumn(3).setMaxWidth(120);
        table.getColumnModel().getColumn(4).setMaxWidth(60);
        table.getColumnModel().getColumn(5).setMaxWidth(85);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            PatchEntry pe = model.getAt(table.getSelectedRow());
            diffArea.setText(pe != null ? pe.diff() : "");
            diffArea.setCaretPosition(0);
            highlightDiffArea();
        });

        diffArea.setEditable(false);
        diffArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        diffArea.setBackground(new Color(0x151920));
        diffArea.setForeground(new Color(0xd7e2ee));

        var diffPane = new JPanel(new BorderLayout());
        diffPane.add(new JLabel(" Smali Diff (Before ↔ After)"), BorderLayout.NORTH);
        diffPane.add(new JScrollPane(diffArea), BorderLayout.CENTER);

        var split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(table), diffPane);
        split.setResizeWeight(0.48);
        root.add(split, BorderLayout.CENTER);

        setContentPane(root);
        reload();
    }

    private void highlightDiffArea() {
        var hl = diffArea.getHighlighter();
        hl.removeAllHighlights();
        var addPainter = new DefaultHighlighter.DefaultHighlightPainter(new Color(0x1b4332));
        var remPainter = new DefaultHighlighter.DefaultHighlightPainter(new Color(0x5c1d24));
        try {
            int lines = diffArea.getLineCount();
            for (int i = 0; i < lines; i++) {
                int s = diffArea.getLineStartOffset(i);
                int e = diffArea.getLineEndOffset(i);
                String line = diffArea.getText(s, e - s);
                if (line.startsWith("+") && !line.startsWith("+++")) {
                    hl.addHighlight(s, e, addPainter);
                } else if (line.startsWith("-") && !line.startsWith("---")) {
                    hl.addHighlight(s, e, remPainter);
                }
            }
        } catch (Exception ignored) {}
    }

    private void scanBypassPresets() {
        var decompiler = mainWindow.getWrapper().getCurrentDecompiler().orElse(null);
        if (decompiler == null) {
            JOptionPane.showMessageDialog(this, "Open an APK first.", "SSL / Root Bypass", JOptionPane.WARNING_MESSAGE);
            return;
        }
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<List<BypassPresets.Candidate>, Void>() {
            @Override protected List<BypassPresets.Candidate> doInBackground() {
                List<BypassPresets.Candidate> found = new ArrayList<>();
                for (var cls : decompiler.getClassesWithInners()) {
                    String smali = cls.getSmali();
                    if (smali != null) {
                        found.addAll(BypassPresets.scanClass(cls.getRawName(), smali));
                    }
                }
                return found;
            }
            @Override protected void done() {
                setCursor(Cursor.getDefaultCursor());
                try {
                    var list = get();
                    if (list.isEmpty()) {
                        JOptionPane.showMessageDialog(PatchesDialog.this,
                                "No standard SSL Pinning / Root / Emulator check methods detected.",
                                "SSL / Root Bypass", JOptionPane.INFORMATION_MESSAGE);
                        return;
                    }
                    var checks = new ArrayList<JCheckBox>();
                    var panel = new JPanel();
                    panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
                    for (var c : list) {
                        var cb = new JCheckBox("[" + c.category() + "] " + c.className() + " → " + c.methodId() + " (" + c.description() + ")", true);
                        checks.add(cb);
                        panel.add(cb);
                    }
                    var sp = new JScrollPane(panel);
                    sp.setPreferredSize(new Dimension(740, Math.min(400, list.size() * 26 + 24)));
                    int res = JOptionPane.showConfirmDialog(PatchesDialog.this, sp,
                            "Detected SSL Pinning / Root / Emulator Checks (" + list.size() + ")",
                            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
                    if (res != JOptionPane.OK_OPTION) return;
                    int applied = 0;
                    for (int i = 0; i < list.size(); i++) {
                        if (!checks.get(i).isSelected()) continue;
                        var c = list.get(i);
                        for (var cls : decompiler.getClassesWithInners()) {
                            if (cls.getRawName().equals(c.className())) {
                                String before = cls.getSmali().replace("\r\n", "\n");
                                manager.record(c.className(), c.methodId(), c.category() + " Bypass", 1, before, c.patchedSmali());
                                mainWindow.getPatches().refreshClassFromPatches(c.className());
                                applied++;
                                break;
                            }
                        }
                    }
                    reload();
                    JOptionPane.showMessageDialog(PatchesDialog.this, "Applied " + applied + " bypass patches to Patch Manager.",
                            "SSL / Root Bypass", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(PatchesDialog.this, ex.getMessage(), "Bypass Scan Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void reload() {
        model.setRows(manager.all());
        if (model.getRowCount() > 0 && table.getSelectedRow() < 0) {
            table.setRowSelectionInterval(0, 0);
        }
    }

    private void toggleSelected() {
        PatchEntry pe = model.getAt(table.getSelectedRow());
        if (pe == null) return;
        manager.toggle(pe.id());
        mainWindow.getPatches().refreshClassFromPatches(pe.className());
        reload();
    }

    private void revertSelected() {
        PatchEntry pe = model.getAt(table.getSelectedRow());
        if (pe == null) return;
        manager.revert(pe.id());
        mainWindow.getPatches().refreshClassFromPatches(pe.className());
        diffArea.setText("");
        reload();
    }

    private void importJson() {
        var fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("JSON (*.json)", "json"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                var imported = manager.importJson(fc.getSelectedFile().toPath());
                for (PatchEntry pe : imported) {
                    mainWindow.getPatches().refreshClassFromPatches(pe.className());
                }
                reload();
                JOptionPane.showMessageDialog(this, "Imported " + imported.size() + " patches.", "Import JSON", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Import Failed", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void exportJson() {
        var fc = new JFileChooser();
        fc.setSelectedFile(new File("apkspy-patches.json"));
        fc.setFileFilter(new FileNameExtensionFilter("JSON (*.json)", "json"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                manager.exportJson(fc.getSelectedFile().toPath());
                JOptionPane.showMessageDialog(this, "Exported " + manager.all().size() + " patches.", "Export JSON", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Export Failed", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static final class PatchTableModel extends AbstractTableModel {
        private static final String[] COLS = {"#", "Class", "Method", "Kind", "Line", "Status"};
        private List<PatchEntry> rows = List.of();

        void setRows(List<PatchEntry> list) {
            this.rows = list;
            fireTableDataChanged();
        }

        PatchEntry getAt(int row) {
            return (row >= 0 && row < rows.size()) ? rows.get(row) : null;
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int col) { return COLS[col]; }
        @Override public Object getValueAt(int row, int col) {
            PatchEntry e = rows.get(row);
            return switch (col) {
                case 0 -> e.id();
                case 1 -> e.className();
                case 2 -> e.methodId();
                case 3 -> e.kind();
                case 4 -> e.line() > 0 ? e.line() : "-";
                case 5 -> e.isEnabled() ? "Active" : "Disabled";
                default -> "";
            };
        }
    }
}

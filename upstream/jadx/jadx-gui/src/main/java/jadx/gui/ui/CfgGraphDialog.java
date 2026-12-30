package jadx.gui.ui;

import dev.apkjadx.core.CallGraphBuilder;
import dev.apkjadx.core.ControlFlowGraphBuilder;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Path2D;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import java.util.function.IntConsumer;

/** Interactive dark-theme Control Flow Graph and Call Graph viewer synchronized with LinkedSmali. */
final class CfgGraphDialog extends JDialog {
    private static final Color BG_CANVAS = new Color(0x131720);
    private static final Color GRID_LINE = new Color(0x1A202C);
    private static final Color BLOCK_BG = new Color(0x1B212D);
    private static final Color BLOCK_HDR = new Color(0x232B3A);
    private static final Color BORDER_REACH = new Color(0x38BDF8);
    private static final Color BORDER_UNREACH = new Color(0xF87171);
    private static final Color BORDER_SELECTED = new Color(0xC084FC);
    private static final Color TEXT_PRIMARY = new Color(0xE2E8F0);
    private static final Color TEXT_MUTED = new Color(0x94A3B8);

    CfgGraphDialog(Component parent, String methodId, ControlFlowGraphBuilder.Graph cfg,
                   CallGraphBuilder cg, String fullMethodId, IntConsumer onBlockLineSelected) {
        super(SwingUtilities.getWindowAncestor(parent), "ApkSpy — CFG & Call Graph: " + methodId, ModalityType.MODELESS);
        setSize(1120, 740);
        setLocationRelativeTo(parent);

        var canvas = new CfgCanvas(cfg, onBlockLineSelected);
        var toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        toolbar.setBackground(new Color(0x181D27));
        var stats = new JLabel(String.format("Blocks: %d  |  Edges: %d  |  Loop: %s",
                cfg.blocks().size(), cfg.edges().size(), cfg.hasLoop() ? "YES" : "No"));
        stats.setForeground(TEXT_PRIMARY);
        var fitBtn = new JButton("Fit View");
        fitBtn.addActionListener(e -> canvas.fitToView());
        var resetBtn = new JButton("100%");
        resetBtn.addActionListener(e -> canvas.resetView());
        var svgBtn = new JButton("Export SVG...");
        svgBtn.addActionListener(e -> exportText("Export CFG as SVG", "cfg.svg", "svg", cfg.toSvg()));
        var dotBtn = new JButton("Export DOT...");
        dotBtn.addActionListener(e -> exportText("Export CFG as DOT", "cfg.dot", "dot", cfg.toDot()));
        var hint = new JLabel("  •  Scroll: Zoom  |  Drag: Pan  |  Click block: Jump to Smali");
        hint.setForeground(TEXT_MUTED);

        toolbar.add(stats);
        toolbar.add(fitBtn);
        toolbar.add(resetBtn);
        toolbar.add(svgBtn);
        toolbar.add(dotBtn);
        toolbar.add(hint);

        var cfgTab = new JPanel(new BorderLayout());
        cfgTab.add(toolbar, BorderLayout.NORTH);
        cfgTab.add(canvas, BorderLayout.CENTER);

        var tabs = new JTabbedPane();
        tabs.addTab("Control Flow Graph (" + cfg.blocks().size() + " blocks)", cfgTab);
        tabs.addTab("Call Graph", buildCallGraphTab(cg, fullMethodId));

        setContentPane(tabs);
    }

    private JPanel buildCallGraphTab(CallGraphBuilder cg, String fullMethodId) {
        var outgoing = cg.outgoingCalls(fullMethodId);
        var incoming = cg.incomingCalls(fullMethodId);
        var recursive = cg.detectRecursiveMethods();

        var summary = new JLabel(String.format(
                "Method: %s  |  Outgoing: %d  |  Incoming (indexed class): %d  |  Recursive: %s",
                fullMethodId, outgoing.size(), incoming.size(), recursive.contains(fullMethodId) ? "YES" : "No"));
        summary.setBorder(new EmptyBorder(6, 8, 6, 8));

        var rows = new ArrayList<String[]>();
        for (var e : outgoing) {
            rows.add(new String[]{"OUTGOING", e.caller().fullId(), e.callee().fullId(), e.resolution().name()});
        }
        for (var e : incoming) {
            rows.add(new String[]{"INCOMING", e.caller().fullId(), e.callee().fullId(), e.resolution().name()});
        }
        var table = new JTable(new AbstractTableModel() {
            private final String[] cols = {"Direction", "Caller", "Callee", "Resolution"};
            @Override public int getRowCount() { return rows.size(); }
            @Override public int getColumnCount() { return cols.length; }
            @Override public String getColumnName(int col) { return cols[col]; }
            @Override public Object getValueAt(int row, int col) { return rows.get(row)[col]; }
        });
        table.getColumnModel().getColumn(0).setMaxWidth(95);
        table.getColumnModel().getColumn(3).setMaxWidth(175);

        var panel = new JPanel(new BorderLayout(4, 4));
        panel.add(summary, BorderLayout.NORTH);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    private void exportText(String title, String defaultName, String ext, String content) {
        var chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setSelectedFile(new java.io.File(defaultName));
        chooser.setFileFilter(new FileNameExtensionFilter("*." + ext, ext));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                Files.writeString(chooser.getSelectedFile().toPath(), content);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Export Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static final class CfgCanvas extends JPanel {
        private final ControlFlowGraphBuilder.Graph cfg;
        private final IntConsumer onSelectLine;
        private final Map<Integer, Rectangle> blockBounds = new LinkedHashMap<>();
        private double zoom = 1.0;
        private double panX = 40;
        private double panY = 30;
        private Point dragStart;
        private int selectedBlockId = -1;

        CfgCanvas(ControlFlowGraphBuilder.Graph cfg, IntConsumer onSelectLine) {
            this.cfg = cfg;
            this.onSelectLine = onSelectLine;
            setBackground(BG_CANVAS);
            layoutBlocks();

            addMouseWheelListener(e -> {
                double factor = e.getWheelRotation() < 0 ? 1.12 : 0.89;
                double next = Math.max(0.3, Math.min(2.4, zoom * factor));
                double wx = (e.getX() - panX) / zoom;
                double wy = (e.getY() - panY) / zoom;
                zoom = next;
                panX = e.getX() - wx * zoom;
                panY = e.getY() - wy * zoom;
                repaint();
            });

            addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    dragStart = e.getPoint();
                    double wx = (e.getX() - panX) / zoom;
                    double wy = (e.getY() - panY) / zoom;
                    for (var entry : blockBounds.entrySet()) {
                        if (entry.getValue().contains(wx, wy)) {
                            selectedBlockId = entry.getKey();
                            var bb = cfg.blocks().stream().filter(b -> b.id() == selectedBlockId).findFirst().orElse(null);
                            if (bb != null && onSelectLine != null) {
                                onSelectLine.accept(bb.startLine());
                            }
                            repaint();
                            return;
                        }
                    }
                }
            });

            addMouseMotionListener(new MouseMotionAdapter() {
                @Override public void mouseDragged(MouseEvent e) {
                    if (dragStart != null) {
                        panX += e.getX() - dragStart.x;
                        panY += e.getY() - dragStart.y;
                        dragStart = e.getPoint();
                        repaint();
                    }
                }
            });
        }

        private void layoutBlocks() {
            blockBounds.clear();
            if (cfg.blocks().isEmpty()) return;

            Map<Integer, List<Integer>> adj = new HashMap<>();
            for (var e : cfg.edges()) {
                adj.computeIfAbsent(e.fromBlock(), k -> new ArrayList<>()).add(e.toBlock());
            }
            Map<Integer, Integer> level = new LinkedHashMap<>();
            Queue<Integer> q = new ArrayDeque<>();
            int firstId = cfg.blocks().get(0).id();
            level.put(firstId, 0);
            q.add(firstId);
            while (!q.isEmpty()) {
                int cur = q.poll();
                int lvl = level.get(cur);
                for (int nxt : adj.getOrDefault(cur, List.of())) {
                    if (!level.containsKey(nxt)) {
                        level.put(nxt, lvl + 1);
                        q.add(nxt);
                    }
                }
            }
            int maxLvl = level.values().stream().mapToInt(Integer::intValue).max().orElse(0);
            for (var bb : cfg.blocks()) {
                if (!level.containsKey(bb.id())) {
                    maxLvl++;
                    level.put(bb.id(), maxLvl);
                }
            }

            Map<Integer, List<ControlFlowGraphBuilder.BasicBlock>> byLevel = new TreeMap<>();
            for (var bb : cfg.blocks()) {
                byLevel.computeIfAbsent(level.getOrDefault(bb.id(), 0), k -> new ArrayList<>()).add(bb);
            }

            int boxW = 310;
            int hGap = 48;
            int vGap = 52;
            int curY = 24;
            for (var entry : byLevel.entrySet()) {
                List<ControlFlowGraphBuilder.BasicBlock> row = entry.getValue();
                int totalW = row.size() * boxW + Math.max(0, row.size() - 1) * hGap;
                int startX = Math.max(24, (900 - totalW) / 2);
                int rowH = 0;
                for (int i = 0; i < row.size(); i++) {
                    var bb = row.get(i);
                    int shownLines = Math.min(8, Math.max(1, bb.instructions().size()));
                    int boxH = 34 + shownLines * 15 + (bb.instructions().size() > 8 ? 14 : 6);
                    blockBounds.put(bb.id(), new Rectangle(startX + i * (boxW + hGap), curY, boxW, boxH));
                    rowH = Math.max(rowH, boxH);
                }
                curY += rowH + vGap;
            }
        }

        void resetView() {
            zoom = 1.0;
            panX = 40;
            panY = 30;
            repaint();
        }

        void fitToView() {
            if (blockBounds.isEmpty() || getWidth() <= 0 || getHeight() <= 0) return;
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
            for (Rectangle r : blockBounds.values()) {
                minX = Math.min(minX, r.x);
                minY = Math.min(minY, r.y);
                maxX = Math.max(maxX, r.x + r.width);
                maxY = Math.max(maxY, r.y + r.height);
            }
            double gw = Math.max(1, maxX - minX + 40);
            double gh = Math.max(1, maxY - minY + 40);
            zoom = Math.max(0.3, Math.min(1.4, Math.min(getWidth() / gw, getHeight() / gh)));
            panX = (getWidth() - gw * zoom) / 2.0 - minX * zoom + 20 * zoom;
            panY = 20;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            g2.setColor(GRID_LINE);
            int step = 28;
            for (int x = (int) (panX % step); x < getWidth(); x += step) g2.drawLine(x, 0, x, getHeight());
            for (int y = (int) (panY % step); y < getHeight(); y += step) g2.drawLine(0, y, getWidth(), y);

            g2.translate(panX, panY);
            g2.scale(zoom, zoom);

            for (var edge : cfg.edges()) {
                Rectangle from = blockBounds.get(edge.fromBlock());
                Rectangle to = blockBounds.get(edge.toBlock());
                if (from == null || to == null) continue;
                Color col = switch (edge.kind()) {
                    case CONDITIONAL_TRUE -> new Color(0x4ADE80);
                    case EXCEPTION_CATCH -> new Color(0xFACC15);
                    case SWITCH_CASE -> new Color(0x38BDF8);
                    case UNCONDITIONAL -> edge.toBlock() <= edge.fromBlock() ? new Color(0xA855F7) : new Color(0x60A5FA);
                    case FALLTHROUGH -> new Color(0x64748B);
                };
                drawEdge(g2, from, to, col, edge.toBlock() <= edge.fromBlock());
            }

            Font hdrFont = new Font(Font.MONOSPACED, Font.BOLD, 11);
            Font codeFont = new Font(Font.MONOSPACED, Font.PLAIN, 11);
            for (var bb : cfg.blocks()) {
                Rectangle r = blockBounds.get(bb.id());
                if (r == null) continue;
                boolean sel = bb.id() == selectedBlockId;
                g2.setColor(BLOCK_BG);
                g2.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
                g2.setColor(BLOCK_HDR);
                g2.fillRoundRect(r.x, r.y, r.width, 24, 8, 8);
                g2.fillRect(r.x, r.y + 16, r.width, 8);

                g2.setStroke(new BasicStroke(sel ? 2.4f : 1.4f));
                g2.setColor(sel ? BORDER_SELECTED : (bb.reachable() ? BORDER_REACH : BORDER_UNREACH));
                g2.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);

                g2.setFont(hdrFont);
                g2.setColor(bb.reachable() ? BORDER_REACH : BORDER_UNREACH);
                String hdr = bb.label() + (bb.reachable() ? "" : " [UNREACHABLE]");
                g2.drawString(hdr, r.x + 10, r.y + 16);

                g2.setFont(codeFont);
                int maxShow = Math.min(8, bb.instructions().size());
                for (int i = 0; i < maxShow; i++) {
                    String instr = bb.instructions().get(i).trim();
                    if (instr.length() > 38) instr = instr.substring(0, 38) + "...";
                    g2.setColor(instr.startsWith("if-") || instr.startsWith("goto") ? new Color(0x93C5FD)
                            : instr.startsWith("return") || instr.startsWith("throw") ? new Color(0xFCA5A5)
                            : TEXT_PRIMARY);
                    g2.drawString(instr, r.x + 10, r.y + 40 + i * 15);
                }
                if (bb.instructions().size() > 8) {
                    g2.setColor(TEXT_MUTED);
                    g2.drawString("... +" + (bb.instructions().size() - 8) + " more", r.x + 10, r.y + 40 + 8 * 15);
                }
            }
            g2.dispose();
        }

        private static void drawEdge(Graphics2D g2, Rectangle from, Rectangle to, Color col, boolean backEdge) {
            g2.setColor(col);
            g2.setStroke(new BasicStroke(1.8f));
            double x1 = from.getCenterX();
            double y1 = from.getMaxY();
            double x2 = to.getCenterX();
            double y2 = to.getMinY();
            if (backEdge) {
                double offset = Math.max(from.getMaxX(), to.getMaxX()) + 38;
                CubicCurve2D curve = new CubicCurve2D.Double(x1, y1, offset, y1 + 30, offset, y2 - 30, x2, y2);
                g2.draw(curve);
            } else {
                double midY = (y1 + y2) / 2.0;
                CubicCurve2D curve = new CubicCurve2D.Double(x1, y1, x1, midY, x2, midY, x2, y2);
                g2.draw(curve);
            }
            Path2D arrow = new Path2D.Double();
            arrow.moveTo(x2, y2);
            arrow.lineTo(x2 - 5, y2 - 8);
            arrow.lineTo(x2 + 5, y2 - 8);
            arrow.closePath();
            g2.fill(arrow);
        }
    }
}

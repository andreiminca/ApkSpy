package dev.apkjadx.core;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Builds a Control Flow Graph (CFG) with basic blocks, branches, loops, switches, catch edges, and SVG/DOT export. */
public final class ControlFlowGraphBuilder {
    public enum EdgeKind { FALLTHROUGH, CONDITIONAL_TRUE, UNCONDITIONAL, SWITCH_CASE, EXCEPTION_CATCH }

    public record BasicBlock(int id, int startLine, int endLine, List<String> instructions, boolean reachable) {
        public String label() {
            return "BB" + id + " (L" + startLine + "-L" + endLine + ")";
        }
    }

    public record CfgEdge(int fromBlock, int toBlock, EdgeKind kind) {}

    public record Graph(List<BasicBlock> blocks, List<CfgEdge> edges, boolean hasLoop) {
        public String toDot() {
            var sb = new StringBuilder("digraph CFG {\n  node [shape=box];\n");
            for (BasicBlock b : blocks) {
                sb.append("  BB").append(b.id()).append(" [label=\"").append(b.label()).append(b.reachable() ? "" : " [UNREACHABLE]").append("\"];\n");
            }
            for (CfgEdge e : edges) {
                sb.append("  BB").append(e.fromBlock()).append(" -> BB").append(e.toBlock())
                        .append(" [label=\"").append(e.kind().name()).append("\"];\n");
            }
            return sb.append("}\n").toString();
        }

        public String toSvg() {
            int w = 520, boxW = 440, boxH = 54, gap = 28;
            int h = Math.max(120, blocks.size() * (boxH + gap) + 40);
            var sb = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"" + w + "\" height=\"" + h + "\">\n");
            sb.append("<rect width=\"100%\" height=\"100%\" fill=\"#151920\"/>\n");
            for (int i = 0; i < blocks.size(); i++) {
                BasicBlock b = blocks.get(i);
                int y = 20 + i * (boxH + gap);
                String stroke = b.reachable() ? "#38bdf8" : "#f87171";
                sb.append("<rect x=\"40\" y=\"").append(y).append("\" width=\"").append(boxW).append("\" height=\"").append(boxH)
                        .append("\" rx=\"6\" fill=\"#1e232c\" stroke=\"").append(stroke).append("\" stroke-width=\"2\"/>\n");
                sb.append("<text x=\"56\" y=\"").append(y + 22).append("\" fill=\"#d7e2ee\" font-family=\"monospace\" font-size=\"13\">")
                        .append(escXml(b.label())).append("</text>\n");
                String preview = b.instructions().isEmpty() ? "" : b.instructions().get(0).trim();
                if (preview.length() > 48) preview = preview.substring(0, 48) + "...";
                sb.append("<text x=\"56\" y=\"").append(y + 42).append("\" fill=\"#94a3b8\" font-family=\"monospace\" font-size=\"11\">")
                        .append(escXml(preview)).append("</text>\n");
            }
            for (CfgEdge e : edges) {
                int y1 = 20 + e.fromBlock() * (boxH + gap) + boxH;
                int y2 = 20 + e.toBlock() * (boxH + gap);
                String col = e.kind() == EdgeKind.EXCEPTION_CATCH ? "#facc15" : (e.toBlock() <= e.fromBlock() ? "#a855f7" : "#4ade80");
                sb.append("<line x1=\"260\" y1=\"").append(y1).append("\" x2=\"260\" y2=\"").append(y2)
                        .append("\" stroke=\"").append(col).append("\" stroke-width=\"2\"/>\n");
            }
            return sb.append("</svg>").toString();
        }
    }

    private static final Pattern CATCH_PAT = Pattern.compile("\\.catch(?:all)?\\s+.*?\\{:([A-Za-z0-9_]+)\\s+\\.\\.\\s+:([A-Za-z0-9_]+)\\}\\s+:([A-Za-z0-9_]+)");

    private ControlFlowGraphBuilder() {}

    public static Graph build(String methodSmali) {
        String[] raw = methodSmali.replace("\r\n", "\n").split("\n", -1);
        List<Integer> lineNums = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < raw.length; i++) {
            String t = raw[i].trim();
            if (t.isEmpty() || t.startsWith(".method ") || t.equals(".end method")
                    || t.startsWith(".locals ") || t.startsWith(".registers ")
                    || t.startsWith(".param") || t.startsWith(".line ") || t.equals(".prologue")) {
                continue;
            }
            lineNums.add(i + 1);
            lines.add(t);
        }
        if (lines.isEmpty()) return new Graph(List.of(), List.of(), false);

        Set<Integer> leaders = new TreeSet<>();
        leaders.add(0);
        Map<String, Integer> labelIndex = new HashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            String t = lines.get(i);
            if (t.startsWith(":")) {
                labelIndex.put(t, i);
                leaders.add(i);
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            String t = lines.get(i);
            if (t.startsWith("if-") || t.startsWith("goto") || t.startsWith("return")
                    || t.startsWith("throw") || t.startsWith("packed-switch") || t.startsWith("sparse-switch")) {
                if (i + 1 < lines.size()) leaders.add(i + 1);
            }
        }

        List<Integer> leaderList = new ArrayList<>(leaders);
        Map<Integer, Integer> lineToBlock = new HashMap<>();
        for (int b = 0; b < leaderList.size(); b++) {
            int start = leaderList.get(b);
            int end = (b + 1 < leaderList.size()) ? leaderList.get(b + 1) - 1 : lines.size() - 1;
            for (int k = start; k <= end; k++) lineToBlock.put(k, b);
        }

        List<CfgEdge> edges = new ArrayList<>();
        for (int b = 0; b < leaderList.size(); b++) {
            int start = leaderList.get(b);
            int end = (b + 1 < leaderList.size()) ? leaderList.get(b + 1) - 1 : lines.size() - 1;
            String last = lines.get(end);
            if (last.startsWith("goto")) {
                Integer targetLine = labelIndex.get(extractTargetLabel(last));
                if (targetLine != null) edges.add(new CfgEdge(b, lineToBlock.get(targetLine), EdgeKind.UNCONDITIONAL));
            } else if (last.startsWith("if-")) {
                Integer targetLine = labelIndex.get(extractTargetLabel(last));
                if (targetLine != null) edges.add(new CfgEdge(b, lineToBlock.get(targetLine), EdgeKind.CONDITIONAL_TRUE));
                if (b + 1 < leaderList.size()) edges.add(new CfgEdge(b, b + 1, EdgeKind.FALLTHROUGH));
            } else if (last.startsWith(".catch")) {
                Matcher cm = CATCH_PAT.matcher(last);
                if (cm.find()) {
                    Integer tryLine = labelIndex.get(":" + cm.group(1));
                    Integer catchLine = labelIndex.get(":" + cm.group(3));
                    if (tryLine != null && catchLine != null) {
                        edges.add(new CfgEdge(lineToBlock.get(tryLine), lineToBlock.get(catchLine), EdgeKind.EXCEPTION_CATCH));
                    }
                }
            } else if (!last.startsWith("return") && !last.startsWith("throw")) {
                if (b + 1 < leaderList.size()) edges.add(new CfgEdge(b, b + 1, EdgeKind.FALLTHROUGH));
            }
        }

        // BFS reachability from block 0
        Set<Integer> reachable = new HashSet<>();
        Deque<Integer> q = new ArrayDeque<>();
        reachable.add(0);
        q.add(0);
        while (!q.isEmpty()) {
            int cur = q.poll();
            for (CfgEdge e : edges) {
                if (e.fromBlock() == cur && reachable.add(e.toBlock())) q.add(e.toBlock());
            }
        }

        boolean hasLoop = edges.stream().anyMatch(e -> e.toBlock() <= e.fromBlock());
        List<BasicBlock> blocks = new ArrayList<>();
        for (int b = 0; b < leaderList.size(); b++) {
            int start = leaderList.get(b);
            int end = (b + 1 < leaderList.size()) ? leaderList.get(b + 1) - 1 : lines.size() - 1;
            blocks.add(new BasicBlock(b, lineNums.get(start), lineNums.get(end), lines.subList(start, end + 1), reachable.contains(b)));
        }
        return new Graph(blocks, edges, hasLoop);
    }

    private static String extractTargetLabel(String instr) {
        int idx = instr.lastIndexOf(':');
        return idx >= 0 ? instr.substring(idx).trim() : "";
    }

    private static String escXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}

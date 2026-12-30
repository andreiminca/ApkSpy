package dev.apkjadx.core;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Builds an interactive Call Graph from Smali classes, distinguishing static/direct vs virtual/dynamic calls. */
public final class CallGraphBuilder {
    public enum Resolution { STATIC_OR_DIRECT, VIRTUAL_OR_INTERFACE, REFLECTION_DYNAMIC }

    public record MethodNode(String className, String methodId) {
        public String fullId() { return className + "->" + methodId; }
    }

    public record CallEdge(MethodNode caller, MethodNode callee, Resolution resolution) {}

    private static final Pattern INVOKE_PAT = Pattern.compile(
            "^\\s*invoke-(static|direct|virtual|interface|super)(?:/range)?\\s+\\{[^}]*\\},\\s*L([^;]+);->([^\\s]+)");

    private final Map<String, List<CallEdge>> outgoing = new LinkedHashMap<>();
    private final Map<String, List<CallEdge>> incoming = new LinkedHashMap<>();

    public void indexClass(String rawClassName, String classSmali) {
        if (classSmali == null || classSmali.isBlank()) return;
        String[] lines = classSmali.replace("\r\n", "\n").split("\n", -1);
        MethodNode current = null;
        for (String line : lines) {
            String t = line.trim();
            if (current == null && t.startsWith(".method ")) {
                String[] parts = t.split("\\s+");
                current = new MethodNode(rawClassName, parts[parts.length - 1]);
                outgoing.computeIfAbsent(current.fullId(), k -> new ArrayList<>());
                continue;
            }
            if (current != null && t.equals(".end method")) {
                current = null;
                continue;
            }
            if (current != null) {
                Matcher m = INVOKE_PAT.matcher(t);
                if (m.find()) {
                    String kind = m.group(1);
                    String targetCls = m.group(2).replace('/', '.');
                    String targetMth = m.group(3);
                    Resolution res = ("static".equals(kind) || "direct".equals(kind))
                            ? Resolution.STATIC_OR_DIRECT
                            : (targetCls.equals("java.lang.reflect.Method") && targetMth.startsWith("invoke(")
                                || targetCls.equals("java.lang.Class") && targetMth.startsWith("forName("))
                            ? Resolution.REFLECTION_DYNAMIC
                            : Resolution.VIRTUAL_OR_INTERFACE;
                    MethodNode callee = new MethodNode(targetCls, targetMth);
                    CallEdge edge = new CallEdge(current, callee, res);
                    outgoing.computeIfAbsent(current.fullId(), k -> new ArrayList<>()).add(edge);
                    incoming.computeIfAbsent(callee.fullId(), k -> new ArrayList<>()).add(edge);
                }
            }
        }
    }

    public List<CallEdge> outgoingCalls(String fullMethodId) {
        return Collections.unmodifiableList(outgoing.getOrDefault(fullMethodId, List.of()));
    }

    public List<CallEdge> incomingCalls(String fullMethodId) {
        return Collections.unmodifiableList(incoming.getOrDefault(fullMethodId, List.of()));
    }

    public Set<String> detectRecursiveMethods() {
        Set<String> recursive = new LinkedHashSet<>();
        for (String start : outgoing.keySet()) {
            Set<String> visited = new HashSet<>();
            Deque<String> stack = new ArrayDeque<>();
            for (CallEdge e : outgoingCalls(start)) stack.push(e.callee().fullId());
            while (!stack.isEmpty()) {
                String cur = stack.pop();
                if (cur.equals(start)) {
                    recursive.add(start);
                    break;
                }
                if (visited.add(cur)) {
                    for (CallEdge e : outgoingCalls(cur)) stack.push(e.callee().fullId());
                }
            }
        }
        return recursive;
    }

    public List<CallEdge> traverseOutgoing(String rootMethodId, int maxDepth, String packagePrefix) {
        List<CallEdge> result = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        Deque<Map.Entry<String, Integer>> q = new ArrayDeque<>();
        q.add(Map.entry(rootMethodId, 0));
        visited.add(rootMethodId);
        while (!q.isEmpty()) {
            var cur = q.poll();
            if (cur.getValue() >= maxDepth) continue;
            for (CallEdge e : outgoingCalls(cur.getKey())) {
                if (packagePrefix != null && !packagePrefix.isBlank()
                        && !e.callee().className().startsWith(packagePrefix)) {
                    continue;
                }
                result.add(e);
                if (visited.add(e.callee().fullId())) {
                    q.add(Map.entry(e.callee().fullId(), cur.getValue() + 1));
                }
            }
        }
        return result;
    }

    public String toDot(String rootMethodId, int maxDepth) {
        var sb = new StringBuilder("digraph CallGraph {\n  rankdir=LR;\n");
        for (CallEdge e : traverseOutgoing(rootMethodId, maxDepth, "")) {
            sb.append("  \"").append(escDot(e.caller().fullId())).append("\" -> \"")
                    .append(escDot(e.callee().fullId())).append("\" [label=\"")
                    .append(escDot(e.resolution().name())).append("\"];\n");
        }
        return sb.append("}\n").toString();
    }

    private static String escDot(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

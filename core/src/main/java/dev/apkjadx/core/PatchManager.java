package dev.apkjadx.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tracks all Smali/Java patches with Active/Disabled state, bottom-up hunk reapplication,
 * unified diff, revert, and JSON export/import.
 */
public final class PatchManager {
    public record Hunk(int startLine, List<String> oldLines, List<String> newLines) {}

    public static final class PatchEntry {
        private final int id;
        private final String className;
        private final String methodId;
        private final String kind;
        private final int line;
        private final List<Hunk> hunks;
        private final String beforeSmali;
        private final String afterSmali;
        private final String diff;
        private final String timestamp;
        private volatile boolean enabled = true;

        PatchEntry(int id, String className, String methodId, String kind, int line,
                   List<Hunk> hunks, String beforeSmali, String afterSmali,
                   String diff, String timestamp, boolean enabled) {
            this.id = id;
            this.className = className;
            this.methodId = methodId == null ? "" : methodId;
            this.kind = kind;
            this.line = line;
            this.hunks = List.copyOf(hunks);
            this.beforeSmali = beforeSmali;
            this.afterSmali = afterSmali;
            this.diff = diff;
            this.timestamp = timestamp;
            this.enabled = enabled;
        }

        public int id() { return id; }
        public String className() { return className; }
        public String methodId() { return methodId; }
        public String kind() { return kind; }
        public int line() { return line; }
        public List<Hunk> hunks() { return hunks; }
        public String beforeSmali() { return beforeSmali; }
        public String afterSmali() { return afterSmali; }
        public String diff() { return diff; }
        public String timestamp() { return timestamp; }
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }

    private final AtomicInteger seq = new AtomicInteger(1);
    private final List<PatchEntry> entries = new CopyOnWriteArrayList<>();

    public PatchEntry record(String className, String methodId, String kind, int line,
                             String beforeSmali, String afterSmali) {
        String[] a = (beforeSmali == null ? "" : beforeSmali).split("\n", -1);
        String[] b = (afterSmali == null ? "" : afterSmali).split("\n", -1);
        List<Hunk> hunks = computeHunks(a, b);
        PatchEntry e = new PatchEntry(seq.getAndIncrement(), className, methodId, kind, line,
                hunks, beforeSmali, afterSmali,
                unifiedDiff(beforeSmali, afterSmali), Instant.now().toString(), true);
        entries.add(e);
        return e;
    }

    private static List<Hunk> computeHunks(String[] a, String[] b) {
        int m = a.length, n = b.length;
        int prefix = 0;
        while (prefix < m && prefix < n && a[prefix].equals(b[prefix])) prefix++;
        int suffix = 0;
        while (suffix < (m - prefix) && suffix < (n - prefix) && a[m - 1 - suffix].equals(b[n - 1 - suffix])) suffix++;
        int aEnd = m - suffix, bEnd = n - suffix;
        if (prefix == aEnd && prefix == bEnd) return List.of();

        // Split into minimal hunks across any common anchor lines inside [prefix..aEnd) x [prefix..bEnd)
        List<Hunk> hunks = new ArrayList<>();
        int ai = prefix, bi = prefix;
        while (ai < aEnd || bi < bEnd) {
            // Find next matching line
            int matchA = -1, matchB = -1;
            outer:
            for (int d = 0; ai + d < aEnd || bi + d < bEnd; d++) {
                if (ai + d < aEnd) {
                    for (int bj = bi; bj <= Math.min(bEnd - 1, bi + d); bj++) {
                        if (a[ai + d].equals(b[bj])) { matchA = ai + d; matchB = bj; break outer; }
                    }
                }
                if (bi + d < bEnd) {
                    for (int aj = ai; aj <= Math.min(aEnd - 1, ai + d); aj++) {
                        if (a[aj].equals(b[bi + d])) { matchA = aj; matchB = bi + d; break outer; }
                    }
                }
            }
            if (matchA < 0) {
                hunks.add(new Hunk(ai, Arrays.asList(a).subList(ai, aEnd), Arrays.asList(b).subList(bi, bEnd)));
                break;
            }
            if (matchA > ai || matchB > bi) {
                hunks.add(new Hunk(ai, Arrays.asList(a).subList(ai, matchA), Arrays.asList(b).subList(bi, matchB)));
            }
            ai = matchA;
            bi = matchB;
            while (ai < aEnd && bi < bEnd && a[ai].equals(b[bi])) { ai++; bi++; }
        }
        return hunks;
    }

    public List<PatchEntry> all() {
        return List.copyOf(entries);
    }

    public boolean toggle(int id) {
        for (PatchEntry e : entries) {
            if (e.id() == id) {
                e.setEnabled(!e.isEnabled());
                return e.isEnabled();
            }
        }
        return false;
    }

    public boolean revert(int id) {
        return entries.removeIf(e -> e.id() == id);
    }

    public void clear() {
        entries.clear();
    }

    /**
     * Reapplies all enabled patches for {@code className} bottom-up (highest line first)
     * onto {@code baseSmali} so earlier patches do not shift lines of later patches.
     * Returns {@code null} if no enabled patches exist for {@code className}.
     */
    public String computeEffectiveSmali(String className, String baseSmali) {
        List<PatchEntry> active = new ArrayList<>();
        for (PatchEntry e : entries) {
            if (e.className().equals(className) && e.isEnabled()) active.add(e);
        }
        if (active.isEmpty()) return null;
        if (baseSmali == null) return active.get(active.size() - 1).afterSmali();

        // Flatten all hunks and apply bottom-up (highest startLine first)
        record TaggedHunk(int id, Hunk h) {}
        List<TaggedHunk> allHunks = new ArrayList<>();
        for (PatchEntry e : active) {
            for (Hunk h : e.hunks()) allHunks.add(new TaggedHunk(e.id(), h));
        }
        allHunks.sort((x, y) -> {
            int cmp = Integer.compare(y.h().startLine(), x.h().startLine());
            return cmp != 0 ? cmp : Integer.compare(y.id(), x.id());
        });

        List<String> lines = new ArrayList<>(Arrays.asList(baseSmali.split("\n", -1)));
        for (TaggedHunk th : allHunks) {
            Hunk h = th.h();
            int idx = findHunkIndex(lines, h.startLine(), h.oldLines());
            if (idx >= 0) {
                for (int k = 0; k < h.oldLines().size(); k++) lines.remove(idx);
                lines.addAll(idx, h.newLines());
            }
        }
        return String.join("\n", lines);
    }

    private static int findHunkIndex(List<String> lines, int hint, List<String> oldLines) {
        if (oldLines.isEmpty()) {
            return (hint >= 0 && hint <= lines.size()) ? hint : -1;
        }
        if (matchesAt(lines, hint, oldLines)) return hint;
        for (int delta = 1; delta <= lines.size(); delta++) {
            if (hint - delta >= 0 && matchesAt(lines, hint - delta, oldLines)) return hint - delta;
            if (hint + delta <= lines.size() - oldLines.size() && matchesAt(lines, hint + delta, oldLines)) return hint + delta;
        }
        return -1;
    }

    private static boolean matchesAt(List<String> lines, int pos, List<String> oldLines) {
        if (pos < 0 || pos + oldLines.size() > lines.size()) return false;
        for (int i = 0; i < oldLines.size(); i++) {
            if (!lines.get(pos + i).equals(oldLines.get(i))) return false;
        }
        return true;
    }

    /** Legacy helper returning the latest enabled patch's afterSmali, or null. */
    public String effectiveSmali(String className) {
        String latest = null;
        for (PatchEntry e : entries) {
            if (e.className().equals(className) && e.isEnabled()) latest = e.afterSmali();
        }
        return latest;
    }

    public Map<String, String> activeClassSmaliMap() {
        Map<String, String> map = new LinkedHashMap<>();
        for (PatchEntry e : entries) {
            if (e.isEnabled()) map.put(e.className(), e.afterSmali());
        }
        return map;
    }

    public static String unifiedDiff(String before, String after) {
        String[] a = (before == null ? "" : before).split("\n", -1);
        String[] b = (after == null ? "" : after).split("\n", -1);
        int prefix = 0;
        while (prefix < a.length && prefix < b.length && a[prefix].equals(b[prefix])) prefix++;
        int suffix = 0;
        while (suffix < (a.length - prefix) && suffix < (b.length - prefix)
                && a[a.length - 1 - suffix].equals(b[b.length - 1 - suffix])) suffix++;

        int aEnd = a.length - suffix;
        int bEnd = b.length - suffix;
        if (prefix == a.length && prefix == b.length) return "(no changes)";

        int ctxStart = Math.max(0, prefix - 2);
        int ctxEndA = Math.min(a.length, aEnd + 2);
        var sb = new StringBuilder();
        sb.append("@@ -").append(ctxStart + 1).append(",").append(ctxEndA - ctxStart)
                .append(" +").append(ctxStart + 1).append(",").append(Math.min(b.length, bEnd + 2) - ctxStart).append(" @@\n");
        for (int i = ctxStart; i < prefix; i++) sb.append("  ").append(a[i]).append('\n');
        for (int i = prefix; i < aEnd; i++) sb.append("- ").append(a[i]).append('\n');
        for (int i = prefix; i < bEnd; i++) sb.append("+ ").append(b[i]).append('\n');
        for (int i = aEnd; i < ctxEndA; i++) sb.append("  ").append(a[i]).append('\n');
        return sb.toString();
    }

    public String toJson() {
        var sb = new StringBuilder("[\n");
        for (int i = 0; i < entries.size(); i++) {
            PatchEntry e = entries.get(i);
            sb.append("  {\n");
            sb.append("    \"id\": ").append(e.id()).append(",\n");
            sb.append("    \"className\": \"").append(esc(e.className())).append("\",\n");
            sb.append("    \"methodId\": \"").append(esc(e.methodId())).append("\",\n");
            sb.append("    \"kind\": \"").append(esc(e.kind())).append("\",\n");
            sb.append("    \"line\": ").append(e.line()).append(",\n");
            sb.append("    \"enabled\": ").append(e.isEnabled()).append(",\n");
            sb.append("    \"timestamp\": \"").append(esc(e.timestamp())).append("\",\n");
            sb.append("    \"hunks\": ").append(hunksToJson(e.hunks())).append(",\n");
            sb.append("    \"diff\": \"").append(esc(e.diff())).append("\"\n");
            sb.append("  }").append(i + 1 < entries.size() ? "," : "").append("\n");
        }
        sb.append("]\n");
        return sb.toString();
    }

    public void exportJson(Path file) throws IOException {
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        Files.writeString(file, toJson());
    }

    public List<PatchEntry> importJson(Path file) throws IOException {
        return importJsonList(Files.readString(file));
    }

    public int importJsonString(String raw) throws IOException {
        return importJsonList(raw).size();
    }

    private List<PatchEntry> importJsonList(String raw) throws IOException {
        List<PatchEntry> imported = parseJson(raw);
        entries.addAll(imported);
        return imported;
    }

    private List<PatchEntry> parseJson(String raw) throws IOException {
        List<PatchEntry> out = new ArrayList<>();
        // Split top-level objects inside [...]
        int i = raw.indexOf('[');
        if (i < 0) throw new IOException("Invalid patch JSON: missing '['");
        i++;
        while (i < raw.length()) {
            int objStart = raw.indexOf('{', i);
            if (objStart < 0) break;
            int depth = 0, objEnd = -1;
            boolean inStr = false;
            for (int j = objStart; j < raw.length(); j++) {
                char c = raw.charAt(j);
                if (c == '"' && (j == 0 || raw.charAt(j - 1) != '\\')) inStr = !inStr;
                if (!inStr) {
                    if (c == '{') depth++;
                    else if (c == '}' && --depth == 0) { objEnd = j; break; }
                }
            }
            if (objEnd < 0) throw new IOException("Unterminated JSON object");
            String obj = raw.substring(objStart, objEnd + 1);
            String cls = strField(obj, "className");
            String mth = strField(obj, "methodId");
            String kind = strField(obj, "kind");
            int line = intField(obj, "line", 0);
            boolean en = boolField(obj, "enabled", true);
            String ts = strField(obj, "timestamp");
            List<Hunk> hunks = parseHunks(obj);
            String diff = strField(obj, "diff");
            out.add(new PatchEntry(seq.getAndIncrement(), cls, mth, kind, line, hunks, "", "", diff, ts, en));
            i = objEnd + 1;
        }
        return out;
    }

    private static String hunksToJson(List<Hunk> hunks) {
        var sb = new StringBuilder("[");
        for (int i = 0; i < hunks.size(); i++) {
            Hunk h = hunks.get(i);
            if (i > 0) sb.append(", ");
            sb.append("{\"startLine\": ").append(h.startLine())
                    .append(", \"oldLines\": ").append(jsonArray(h.oldLines()))
                    .append(", \"newLines\": ").append(jsonArray(h.newLines())).append("}");
        }
        return sb.append(']').toString();
    }

    private static List<Hunk> parseHunks(String obj) {
        int idx = obj.indexOf("\"hunks\"");
        if (idx < 0) return List.of();
        int arrStart = obj.indexOf('[', idx);
        if (arrStart < 0) return List.of();
        List<Hunk> list = new ArrayList<>();
        int p = arrStart + 1;
        while (p < obj.length()) {
            int hs = obj.indexOf('{', p);
            if (hs < 0) break;
            int depth = 0, he = -1;
            boolean inStr = false;
            for (int j = hs; j < obj.length(); j++) {
                char c = obj.charAt(j);
                if (c == '"' && (j == 0 || obj.charAt(j - 1) != '\\')) inStr = !inStr;
                if (!inStr) {
                    if (c == '{') depth++;
                    else if (c == '}' && --depth == 0) { he = j; break; }
                }
            }
            if (he < 0) break;
            String hObj = obj.substring(hs, he + 1);
            list.add(new Hunk(intField(hObj, "startLine", 0), strArrayField(hObj, "oldLines"), strArrayField(hObj, "newLines")));
            p = he + 1;
        }
        return list;
    }

    private static String strField(String obj, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(obj);
        return m.find() ? unesc(m.group(1)) : "";
    }

    private static int intField(String obj, String key, int def) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+)").matcher(obj);
        return m.find() ? Integer.parseInt(m.group(1)) : def;
    }

    private static boolean boolField(String obj, String key, boolean def) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(true|false)").matcher(obj);
        return m.find() ? Boolean.parseBoolean(m.group(1)) : def;
    }

    private static List<String> strArrayField(String obj, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL).matcher(obj);
        if (!m.find()) return List.of();
        List<String> list = new ArrayList<>();
        Matcher item = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(m.group(1));
        while (item.find()) list.add(unesc(item.group(1)));
        return list;
    }

    private static String jsonArray(List<String> items) {
        var sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append('"').append(esc(items.get(i))).append('"');
        }
        return sb.append(']').toString();
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }

    private static String unesc(String s) {
        var sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    default -> sb.append(n);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}

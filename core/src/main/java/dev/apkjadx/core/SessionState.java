package dev.apkjadx.core;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Persists per-APK workspace session (.apkspy.json): patches, breakpoints, inspector filters, and open tabs. */
public final class SessionState {
    public record BreakpointEntry(String cls, String mth, long codeOffset) {}

    private String patchesJson = "[]";
    private List<BreakpointEntry> breakpoints = new ArrayList<>();
    private String inspectorCategory = "All";
    private String inspectorFilter = "";
    private List<String> openTabs = new ArrayList<>();
    private String activeTab = "";

    public static Path sessionFileForApk(Path apkPath) {
        return apkPath.toAbsolutePath().resolveSibling(apkPath.getFileName() + ".apkspy.json");
    }

    public String getPatchesJson() { return patchesJson; }
    public void setPatchesJson(String patchesJson) { this.patchesJson = patchesJson != null ? patchesJson : "[]"; }

    public List<BreakpointEntry> getBreakpoints() { return Collections.unmodifiableList(breakpoints); }
    public void setBreakpoints(List<BreakpointEntry> breakpoints) {
        this.breakpoints = new ArrayList<>(breakpoints != null ? breakpoints : List.of());
    }

    public String getInspectorCategory() { return inspectorCategory; }
    public void setInspectorCategory(String inspectorCategory) {
        this.inspectorCategory = inspectorCategory != null ? inspectorCategory : "All";
    }

    public String getInspectorFilter() { return inspectorFilter; }
    public void setInspectorFilter(String inspectorFilter) {
        this.inspectorFilter = inspectorFilter != null ? inspectorFilter : "";
    }

    public List<String> getOpenTabs() { return Collections.unmodifiableList(openTabs); }
    public void setOpenTabs(List<String> openTabs) {
        this.openTabs = new ArrayList<>(openTabs != null ? openTabs : List.of());
    }

    public String getActiveTab() { return activeTab; }
    public void setActiveTab(String activeTab) {
        this.activeTab = activeTab != null ? activeTab : "";
    }

    public String toJson() {
        var sb = new StringBuilder("{\n");
        sb.append("  \"inspectorCategory\": \"").append(esc(inspectorCategory)).append("\",\n");
        sb.append("  \"inspectorFilter\": \"").append(esc(inspectorFilter)).append("\",\n");
        sb.append("  \"activeTab\": \"").append(esc(activeTab)).append("\",\n");
        sb.append("  \"openTabs\": [");
        for (int i = 0; i < openTabs.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append('"').append(esc(openTabs.get(i))).append('"');
        }
        sb.append("],\n");
        sb.append("  \"breakpoints\": [");
        for (int i = 0; i < breakpoints.size(); i++) {
            var b = breakpoints.get(i);
            if (i > 0) sb.append(", ");
            sb.append("{\"cls\": \"").append(esc(b.cls())).append("\", \"mth\": \"")
                    .append(esc(b.mth())).append("\", \"codeOffset\": ").append(b.codeOffset()).append('}');
        }
        sb.append("],\n");
        sb.append("  \"patches\": ").append(patchesJson.isBlank() ? "[]" : patchesJson.trim()).append('\n');
        sb.append('}');
        return sb.toString();
    }

    public void save(Path file) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Path bak = file.resolveSibling(file.getFileName() + ".bak");
        Files.writeString(tmp, toJson());
        if (Files.isRegularFile(file)) {
            Files.copy(file, bak, StandardCopyOption.REPLACE_EXISTING);
        }
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static SessionState load(Path file) throws IOException {
        try {
            String raw = Files.readString(file);
            if (!raw.trim().startsWith("{")) throw new IOException("Corrupted session JSON");
            return fromJson(raw);
        } catch (IOException ex) {
            Path bak = file.resolveSibling(file.getFileName() + ".bak");
            if (Files.isRegularFile(bak)) {
                return fromJson(Files.readString(bak));
            }
            throw ex;
        }
    }

    public static SessionState fromJson(String json) {
        SessionState s = new SessionState();
        s.setInspectorCategory(strField(json, "inspectorCategory", "All"));
        s.setInspectorFilter(strField(json, "inspectorFilter", ""));
        s.setActiveTab(strField(json, "activeTab", ""));

        String tabsArr = extractArray(json, "openTabs");
        if (tabsArr != null) {
            List<String> tabs = new ArrayList<>();
            Matcher m = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(tabsArr);
            while (m.find()) tabs.add(unesc(m.group(1)));
            s.setOpenTabs(tabs);
        }

        String bpArr = extractArray(json, "breakpoints");
        if (bpArr != null) {
            List<BreakpointEntry> bps = new ArrayList<>();
            Matcher m = Pattern.compile("\\{([^}]*)\\}").matcher(bpArr);
            while (m.find()) {
                String obj = m.group(1);
                String cls = strField(obj, "cls", "");
                String mth = strField(obj, "mth", "");
                long off = longField(obj, "codeOffset", 0L);
                if (!cls.isEmpty() && !mth.isEmpty()) {
                    bps.add(new BreakpointEntry(cls, mth, off));
                }
            }
            s.setBreakpoints(bps);
        }

        String patchesArr = extractArray(json, "patches");
        if (patchesArr != null) {
            s.setPatchesJson(patchesArr);
        }
        return s;
    }

    private static String extractArray(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[").matcher(json);
        if (!m.find()) return null;
        int start = m.end() - 1;
        int depth = 0;
        boolean inStr = false;
        boolean escape = false;
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (escape) { escape = false; continue; }
            if (c == '\\' && inStr) { escape = true; continue; }
            if (c == '"') { inStr = !inStr; continue; }
            if (!inStr) {
                if (c == '[') depth++;
                else if (c == ']') {
                    depth--;
                    if (depth == 0) return json.substring(start, i + 1);
                }
            }
        }
        return null;
    }

    private static String strField(String src, String key, String def) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(src);
        return m.find() ? unesc(m.group(1)) : def;
    }

    private static long longField(String src, String key, long def) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+)").matcher(src);
        return m.find() ? Long.parseLong(m.group(1)) : def;
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "\\n");
    }

    private static String unesc(String s) {
        return s.replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\");
    }
}

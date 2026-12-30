package dev.apkjadx.core;

import jadx.api.JadxArgs;
import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;
import jadx.api.ResourceFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Semantic APK diff engine: classes, methods (functional vs cosmetic), Manifest, permissions, resources & native libs. */
public final class ApkDiff {
    public enum Kind { ADDED, REMOVED, MODIFIED }

    public record MethodDiff(Kind kind, String methodId, String v1Smali, String v2Smali, boolean cosmeticOnly) {
        public MethodDiff(Kind kind, String methodId, String v1Smali, String v2Smali) {
            this(kind, methodId, v1Smali, v2Smali,
                    kind == Kind.MODIFIED && normalizeSmali(v1Smali).equals(normalizeSmali(v2Smali)));
        }
    }

    public record ClassDiff(Kind kind, String className, String v1Smali, String v2Smali, List<MethodDiff> methods, boolean cosmeticOnly) {
        public ClassDiff(Kind kind, String className, String v1Smali, String v2Smali, List<MethodDiff> methods) {
            this(kind, className, v1Smali, v2Smali, methods,
                    kind == Kind.MODIFIED && !methods.isEmpty() && methods.stream().allMatch(MethodDiff::cosmeticOnly));
        }

        public String summary() {
            if (kind == Kind.ADDED) return "New class (" + methods.size() + " methods)";
            if (kind == Kind.REMOVED) return "Removed class (" + methods.size() + " methods)";
            long add = methods.stream().filter(m -> m.kind() == Kind.ADDED).count();
            long rem = methods.stream().filter(m -> m.kind() == Kind.REMOVED).count();
            long mod = methods.stream().filter(m -> m.kind() == Kind.MODIFIED).count();
            String base = "+" + add + " / -" + rem + " / ~" + mod + " methods";
            return cosmeticOnly ? base + " [cosmetic/debug only]" : base;
        }
    }

    public record ResourceDiff(Kind kind, String path, boolean nativeLib) {}

    public record ManifestDiff(
            String v1Xml,
            String v2Xml,
            List<String> addedPermissions,
            List<String> removedPermissions,
            List<String> addedExported,
            List<String> removedExported
    ) {
        public boolean changed() {
            return !Objects.equals(v1Xml, v2Xml);
        }
    }

    public record Result(
            Path v1Apk,
            Path v2Apk,
            ManifestDiff manifest,
            List<ClassDiff> classes,
            List<ResourceDiff> resources
    ) {
        public Result(Path v1Apk, Path v2Apk, ManifestDiff manifest, List<ClassDiff> classes) {
            this(v1Apk, v2Apk, manifest, classes, List.of());
        }

        public long functionalClassCount() {
            return classes.stream().filter(c -> !c.cosmeticOnly()).count();
        }

        public long cosmeticClassCount() {
            return classes.stream().filter(ClassDiff::cosmeticOnly).count();
        }

        public long nativeLibChangeCount() {
            return resources.stream().filter(ResourceDiff::nativeLib).count();
        }
    }

    private static final Pattern PERM_PAT = Pattern.compile("<uses-permission[^>]*android:name=\"([^\"]+)\"");
    private static final Pattern COMP_PAT = Pattern.compile("<(activity|service|receiver|provider)\\b([^>]*)>(.*?)</\\1>|<((?:activity|service|receiver|provider))\\b([^>]*)/>", Pattern.DOTALL);
    private static final Pattern NAME_ATTR = Pattern.compile("android:name=\"([^\"]+)\"");
    private static final Pattern EXPORTED_ATTR = Pattern.compile("android:exported=\"([^\"]+)\"");

    private ApkDiff() {}

    public static String normalizeSmali(String smali) {
        if (smali == null || smali.isEmpty()) return "";
        var sb = new StringBuilder();
        for (String line : smali.split("\n", -1)) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith(".line ") || t.startsWith(".local ")
                    || t.startsWith(".end local ") || t.startsWith(".restart local ")
                    || t.equals(".prologue") || t.startsWith("#")) {
                continue;
            }
            sb.append(t).append('\n');
        }
        return sb.toString();
    }

    public static Result compare(Path v1Apk, Path v2Apk) {
        Snapshot s1 = loadSnapshot(v1Apk);
        Snapshot s2 = loadSnapshot(v2Apk);

        ManifestDiff manifestDiff = diffManifest(s1.manifestXml, s2.manifestXml);

        TreeSet<String> allClasses = new TreeSet<>();
        allClasses.addAll(s1.classes.keySet());
        allClasses.addAll(s2.classes.keySet());

        List<ClassDiff> classDiffs = new ArrayList<>();
        for (String cls : allClasses) {
            String smali1 = s1.classes.get(cls);
            String smali2 = s2.classes.get(cls);
            if (smali1 == null) {
                Map<String, String> m2 = parseMethods(smali2);
                List<MethodDiff> md = m2.entrySet().stream()
                        .map(e -> new MethodDiff(Kind.ADDED, e.getKey(), "", e.getValue()))
                        .toList();
                classDiffs.add(new ClassDiff(Kind.ADDED, cls, "", smali2, md));
            } else if (smali2 == null) {
                Map<String, String> m1 = parseMethods(smali1);
                List<MethodDiff> md = m1.entrySet().stream()
                        .map(e -> new MethodDiff(Kind.REMOVED, e.getKey(), e.getValue(), ""))
                        .toList();
                classDiffs.add(new ClassDiff(Kind.REMOVED, cls, smali1, "", md));
            } else if (!smali1.equals(smali2)) {
                List<MethodDiff> md = diffMethods(parseMethods(smali1), parseMethods(smali2));
                if (!md.isEmpty()) {
                    classDiffs.add(new ClassDiff(Kind.MODIFIED, cls, smali1, smali2, md));
                }
            }
        }
        classDiffs.sort(Comparator.comparing(ClassDiff::kind).thenComparing(ClassDiff::className));

        List<ResourceDiff> resDiffs = diffResources(v1Apk, v2Apk);
        return new Result(v1Apk, v2Apk, manifestDiff, classDiffs, resDiffs);
    }

    private static List<ResourceDiff> diffResources(Path v1Apk, Path v2Apk) {
        Map<String, Long> r1 = readZipEntryCrcs(v1Apk);
        Map<String, Long> r2 = readZipEntryCrcs(v2Apk);
        TreeSet<String> all = new TreeSet<>();
        all.addAll(r1.keySet());
        all.addAll(r2.keySet());
        List<ResourceDiff> out = new ArrayList<>();
        for (String p : all) {
            if (p.matches("classes\\d*\\.dex") || p.startsWith("META-INF/")) continue;
            boolean isNative = p.endsWith(".so");
            Long c1 = r1.get(p);
            Long c2 = r2.get(p);
            if (c1 == null) out.add(new ResourceDiff(Kind.ADDED, p, isNative));
            else if (c2 == null) out.add(new ResourceDiff(Kind.REMOVED, p, isNative));
            else if (!c1.equals(c2)) out.add(new ResourceDiff(Kind.MODIFIED, p, isNative));
        }
        return out;
    }

    private static Map<String, Long> readZipEntryCrcs(Path apk) {
        Map<String, Long> map = new HashMap<>();
        try (ZipFile zip = new ZipFile(apk.toFile())) {
            Enumeration<? extends ZipEntry> e = zip.entries();
            while (e.hasMoreElements()) {
                ZipEntry ze = e.nextElement();
                if (!ze.isDirectory()) map.put(ze.getName(), ze.getCrc() ^ ze.getSize());
            }
        } catch (IOException ignored) {}
        return map;
    }

    public static String toJson(Result r) {
        var sb = new StringBuilder("{\n");
        sb.append("  \"functionalClasses\": ").append(r.functionalClassCount()).append(",\n");
        sb.append("  \"cosmeticClasses\": ").append(r.cosmeticClassCount()).append(",\n");
        sb.append("  \"resourceChanges\": ").append(r.resources().size()).append(",\n");
        sb.append("  \"nativeLibChanges\": ").append(r.nativeLibChangeCount()).append(",\n");
        sb.append("  \"manifestChanged\": ").append(r.manifest().changed()).append(",\n");
        sb.append("  \"classes\": [");
        for (int i = 0; i < r.classes().size(); i++) {
            var c = r.classes().get(i);
            if (i > 0) sb.append(", ");
            sb.append("{\"kind\": \"").append(c.kind().name()).append("\", \"className\": \"")
                    .append(esc(c.className())).append("\", \"cosmeticOnly\": ").append(c.cosmeticOnly())
                    .append(", \"summary\": \"").append(esc(c.summary())).append("\"}");
        }
        return sb.append("]\n}").toString();
    }

    public static String toHtml(Result r) {
        var sb = new StringBuilder("""
                <!doctype html><html><head><meta charset="utf-8"><title>ApkSpy Semantic Diff</title>
                <style>body{font-family:sans-serif;background:#151920;color:#d7e2ee;padding:24px}
                table{border-collapse:collapse;width:100%}th,td{border:1px solid #363e4e;padding:8px;text-align:left}
                .MODIFIED{color:#38bdf8}.ADDED{color:#4ade80}.REMOVED{color:#f87171}</style></head><body>
                """);
        sb.append("<h1>ApkSpy Semantic APK Diff</h1>")
                .append("<p>Functional classes: ").append(r.functionalClassCount())
                .append(" | Cosmetic-only: ").append(r.cosmeticClassCount())
                .append(" | Resources: ").append(r.resources().size())
                .append(" | Native (.so): ").append(r.nativeLibChangeCount()).append("</p>")
                .append("<table><tr><th>Kind</th><th>Class</th><th>Summary</th></tr>");
        for (var c : r.classes()) {
            sb.append("<tr><td class=\"").append(c.kind().name()).append("\">").append(c.kind().name())
                    .append("</td><td>").append(escHtml(c.className())).append("</td><td>")
                    .append(escHtml(c.summary())).append("</td></tr>");
        }
        return sb.append("</table></body></html>").toString();
    }

    private record Snapshot(String manifestXml, Map<String, String> classes) {}

    private static Snapshot loadSnapshot(Path apk) {
        JadxArgs args = new JadxArgs();
        args.setInputFile(apk.toFile());
        args.setSkipResources(false);
        args.setShowInconsistentCode(true);
        try (JadxDecompiler jadx = new JadxDecompiler(args)) {
            jadx.load();
            String manifest = "";
            for (ResourceFile rf : jadx.getResources()) {
                if ("AndroidManifest.xml".equalsIgnoreCase(rf.getOriginalName())) {
                    manifest = rf.loadContent().getText().getCodeStr().replace("\r\n", "\n");
                    break;
                }
            }
            Map<String, String> map = new LinkedHashMap<>();
            for (JavaClass cls : jadx.getClassesWithInners()) {
                String smali = cls.getSmali();
                if (smali != null) {
                    map.put(cls.getRawName(), smali.replace("\r\n", "\n"));
                }
            }
            return new Snapshot(manifest, map);
        }
    }

    static Map<String, String> parseMethods(String smali) {
        Map<String, String> methods = new LinkedHashMap<>();
        String[] lines = smali.split("\n", -1);
        String currentId = null;
        StringBuilder block = null;
        for (String line : lines) {
            String t = line.trim();
            if (currentId == null && t.startsWith(".method ")) {
                String[] parts = t.split("\\s+");
                currentId = parts[parts.length - 1];
                block = new StringBuilder(line).append('\n');
            } else if (currentId != null) {
                block.append(line).append('\n');
                if (t.equals(".end method")) {
                    methods.put(currentId, block.toString().stripTrailing());
                    currentId = null;
                    block = null;
                }
            }
        }
        return methods;
    }

    private static List<MethodDiff> diffMethods(Map<String, String> m1, Map<String, String> m2) {
        TreeSet<String> all = new TreeSet<>();
        all.addAll(m1.keySet());
        all.addAll(m2.keySet());
        List<MethodDiff> out = new ArrayList<>();
        for (String id : all) {
            String b1 = m1.get(id);
            String b2 = m2.get(id);
            if (b1 == null) out.add(new MethodDiff(Kind.ADDED, id, "", b2));
            else if (b2 == null) out.add(new MethodDiff(Kind.REMOVED, id, b1, ""));
            else if (!b1.equals(b2)) out.add(new MethodDiff(Kind.MODIFIED, id, b1, b2));
        }
        return out;
    }

    static ManifestDiff diffManifest(String v1, String v2) {
        Set<String> p1 = extractPermissions(v1);
        Set<String> p2 = extractPermissions(v2);
        List<String> addedPerm = p2.stream().filter(p -> !p1.contains(p)).sorted().toList();
        List<String> removedPerm = p1.stream().filter(p -> !p2.contains(p)).sorted().toList();

        Set<String> e1 = extractExportedComponents(v1);
        Set<String> e2 = extractExportedComponents(v2);
        List<String> addedExp = e2.stream().filter(e -> !e1.contains(e)).sorted().toList();
        List<String> removedExp = e1.stream().filter(e -> !e2.contains(e)).sorted().toList();

        return new ManifestDiff(v1, v2, addedPerm, removedPerm, addedExp, removedExp);
    }

    private static Set<String> extractPermissions(String xml) {
        Set<String> perms = new LinkedHashSet<>();
        Matcher m = PERM_PAT.matcher(xml);
        while (m.find()) perms.add(m.group(1));
        return perms;
    }

    private static Set<String> extractExportedComponents(String xml) {
        Set<String> out = new LinkedHashSet<>();
        Matcher m = COMP_PAT.matcher(xml);
        while (m.find()) {
            String type = m.group(1) != null ? m.group(1) : m.group(4);
            String attrs = m.group(2) != null ? m.group(2) : m.group(5);
            String body = m.group(3) != null ? m.group(3) : "";
            Matcher nm = NAME_ATTR.matcher(attrs);
            if (!nm.find()) continue;
            String name = nm.group(1);
            Matcher ex = EXPORTED_ATTR.matcher(attrs);
            boolean exported = ex.find() ? "true".equalsIgnoreCase(ex.group(1)) : body.contains("<intent-filter");
            if (exported) {
                out.add(type + ": " + name);
            }
        }
        return out;
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String escHtml(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}

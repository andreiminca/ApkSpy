package dev.apkjadx.core;

import jadx.api.JadxArgs;
import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;
import jadx.api.ResourceFile;

import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fast structural diff between two APKs: classes, methods, AndroidManifest.xml, permissions, and exported components. */
public final class ApkDiff {
    public enum Kind { ADDED, REMOVED, MODIFIED }

    public record MethodDiff(Kind kind, String methodId, String v1Smali, String v2Smali) {}

    public record ClassDiff(Kind kind, String className, String v1Smali, String v2Smali, List<MethodDiff> methods) {
        public String summary() {
            if (kind == Kind.ADDED) return "New class (" + methods.size() + " methods)";
            if (kind == Kind.REMOVED) return "Removed class (" + methods.size() + " methods)";
            long add = methods.stream().filter(m -> m.kind() == Kind.ADDED).count();
            long rem = methods.stream().filter(m -> m.kind() == Kind.REMOVED).count();
            long mod = methods.stream().filter(m -> m.kind() == Kind.MODIFIED).count();
            return "+" + add + " / -" + rem + " / ~" + mod + " methods";
        }
    }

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

    public record Result(Path v1Apk, Path v2Apk, ManifestDiff manifest, List<ClassDiff> classes) {}

    private static final Pattern PERM_PAT = Pattern.compile("<uses-permission[^>]*android:name=\"([^\"]+)\"");
    private static final Pattern COMP_PAT = Pattern.compile("<(activity|service|receiver|provider)\\b([^>]*)>(.*?)</\\1>|<((?:activity|service|receiver|provider))\\b([^>]*)/>", Pattern.DOTALL);
    private static final Pattern NAME_ATTR = Pattern.compile("android:name=\"([^\"]+)\"");
    private static final Pattern EXPORTED_ATTR = Pattern.compile("android:exported=\"([^\"]+)\"");

    private ApkDiff() {}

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
        return new Result(v1Apk, v2Apk, manifestDiff, classDiffs);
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
}

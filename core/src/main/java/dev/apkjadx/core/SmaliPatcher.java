package dev.apkjadx.core;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Instant, compiler-free Smali instruction and method patching utilities. */
public final class SmaliPatcher {
    public enum ReturnKind { TRUE, FALSE, VOID, NULL }

    private static final Map<String, String> BRANCH_INVERT = Map.ofEntries(
            Map.entry("if-eq", "if-ne"), Map.entry("if-ne", "if-eq"),
            Map.entry("if-lt", "if-ge"), Map.entry("if-ge", "if-lt"),
            Map.entry("if-gt", "if-le"), Map.entry("if-le", "if-gt"),
            Map.entry("if-eqz", "if-nez"), Map.entry("if-nez", "if-eqz"),
            Map.entry("if-ltz", "if-gez"), Map.entry("if-gez", "if-ltz"),
            Map.entry("if-gtz", "if-lez"), Map.entry("if-lez", "if-gtz")
    );
    private static final Pattern LOCALS_PAT = Pattern.compile("^(\\s*\\.(?:locals|registers)\\s+)(\\d+)(.*)$");
    private static final Pattern CONST_STR_PAT = Pattern.compile("^(\\s*const-string(?:/jumbo)?\\s+v\\d+\\s*,\\s*\")(.*)(\"\\s*)$");
    private static final Pattern CONST_NUM_PAT = Pattern.compile("^(\\s*const(?:/4|/16|/high16|-wide(?:/16|/32|/high16)?)?\\s+[vp]\\d+\\s*,\\s*)(-?(?:0x[0-9a-fA-F]+|\\d+))(.*)$");

    public static String extractConstant(String line) {
        Matcher ms = CONST_STR_PAT.matcher(line);
        if (ms.matches()) return ms.group(2);
        Matcher mn = CONST_NUM_PAT.matcher(line);
        if (mn.matches()) return mn.group(2);
        return null;
    }

    public static String editConstant(String line, String newValue) {
        Matcher ms = CONST_STR_PAT.matcher(line);
        if (ms.matches()) {
            String escaped = newValue.replace("\\", "\\\\").replace("\"", "\\\"");
            return ms.group(1) + escaped + ms.group(3);
        }
        Matcher mn = CONST_NUM_PAT.matcher(line);
        if (mn.matches()) {
            String v = newValue.trim();
            if (!v.matches("-?(?:0x[0-9a-fA-F]+|\\d+)")) return null;
            return mn.group(1) + v + mn.group(3);
        }
        return null;
    }

    public static String invertBranch(String line) {
        String trimmed = line.trim();
        for (var e : BRANCH_INVERT.entrySet()) {
            if (trimmed.startsWith(e.getKey() + " ")) {
                return line.replaceFirst(Pattern.quote(e.getKey()), e.getValue());
            }
        }
        return null;
    }

    public static String nopLine(String line) {
        String trimmed = line.trim();
        if (trimmed.isEmpty() || trimmed.startsWith(".") || trimmed.startsWith(":") || trimmed.startsWith("#")) {
            return null;
        }
        int indent = 0;
        while (indent < line.length() && Character.isWhitespace(line.charAt(indent))) indent++;
        return line.substring(0, indent) + "nop";
    }

    public static String forceMethodReturn(String methodBlock, ReturnKind kind) {
        String[] lines = methodBlock.split("\n", -1);
        if (lines.length == 0 || !lines[0].trim().startsWith(".method ")) return null;
        var out = new StringBuilder();
        out.append(lines[0]).append('\n');
        boolean sawLocals = false;
        for (int i = 1; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith(".locals ") || t.startsWith(".registers ")) {
                Matcher m = LOCALS_PAT.matcher(lines[i]);
                if (m.matches() && kind != ReturnKind.VOID) {
                    int n = Math.max(1, Integer.parseInt(m.group(2)));
                    out.append(m.group(1)).append(n).append(m.group(3)).append('\n');
                } else {
                    out.append(lines[i]).append('\n');
                }
                sawLocals = true;
                break;
            }
        }
        if (!sawLocals && kind != ReturnKind.VOID) {
            out.append("    .locals 1\n");
        }
        switch (kind) {
            case TRUE -> out.append("    const/4 v0, 0x1\n    return v0\n");
            case FALSE -> out.append("    const/4 v0, 0x0\n    return v0\n");
            case NULL -> out.append("    const/4 v0, 0x0\n    return-object v0\n");
            case VOID -> out.append("    return-void\n");
        }
        out.append(".end method");
        return out.toString();
    }

    public static Path resolveClassSmali(Path apktoolRoot, String rawClassName) throws IOException {
        Path base = apktoolRoot.toRealPath();
        String rel = rawClassName.replace('.', '/') + ".smali";
        try (var dirs = Files.list(base)) {
            List<Path> smaliRoots = dirs
                    .filter(p -> p.getFileName().toString().matches("smali(_classes[0-9]+)?"))
                    .sorted(Comparator.comparingInt(p -> {
                        String n = p.getFileName().toString();
                        return "smali".equals(n) ? 1 : Integer.parseInt(n.substring("smali_classes".length()));
                    }))
                    .toList();
            for (Path dir : smaliRoots) {
                Path file = dir.resolve(rel);
                if (Files.isRegularFile(file) && file.toRealPath().startsWith(base)) {
                    return file;
                }
            }
        }
        throw new IOException("Smali file not found for " + rawClassName);
    }

    public static Path applyClassSmali(Path apktoolRoot, String rawClassName, String newSmali) throws IOException {
        Path file = resolveClassSmali(apktoolRoot, rawClassName);
        Files.writeString(file, newSmali);
        return file;
    }
}

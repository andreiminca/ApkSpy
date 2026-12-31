package dev.apkjadx.core;

import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Recaf-inspired structured Dalvik bytecode & constant search across decoded Smali trees.
 */
public final class SmaliPatternSearch {
    public enum Mode { OPCODE_REGEX, NUMERIC_CONSTANT, CALL_SITE }
    public record Match(String className, String methodId, int line, String snippet) {}

    private SmaliPatternSearch() {}

    public static List<Match> search(JadxDecompiler decompiler, Mode mode, String query, int maxResults) {
        if (decompiler == null || query == null || query.isBlank()) return List.of();
        int cap = maxResults > 0 ? maxResults : 500;
        Pattern pat = compilePattern(mode, query);
        List<Match> out = new ArrayList<>();
        for (JavaClass jc : decompiler.getClassesWithInners()) {
            String smali = jc.getSmali();
            if (smali == null || smali.isEmpty()) continue;
            scanLines(jc.getFullName(), Arrays.asList(smali.split("\\R")), pat, cap, out);
            if (out.size() >= cap) return out;
        }
        return out;
    }

    public static List<Match> search(Path apktoolDir, Mode mode, String query, int maxResults) throws IOException {
        if (apktoolDir == null || !Files.isDirectory(apktoolDir) || query == null || query.isBlank()) return List.of();
        int cap = maxResults > 0 ? maxResults : 500;
        Pattern pat = compilePattern(mode, query);

        List<Path> smaliRoots = new ArrayList<>();
        try (var s = Files.list(apktoolDir)) {
            s.filter(Files::isDirectory)
                    .filter(p -> p.getFileName().toString().equals("smali") || p.getFileName().toString().startsWith("smali_classes"))
                    .forEach(smaliRoots::add);
        }

        List<Match> out = new ArrayList<>();
        for (Path root : smaliRoots) {
            try (var walk = Files.walk(root)) {
                for (Path file : walk.filter(Files::isRegularFile).filter(p -> p.toString().endsWith(".smali")).toList()) {
                    String rel = root.relativize(file).toString().replace('\\', '/');
                    String clsName = rel.substring(0, rel.length() - ".smali".length()).replace('/', '.');
                    List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                    scanLines(clsName, lines, pat, cap, out);
                    if (out.size() >= cap) return out;
                }
            }
        }
        return out;
    }

    private static Pattern compilePattern(Mode mode, String query) {
        return mode == Mode.OPCODE_REGEX
                ? Pattern.compile(query, Pattern.CASE_INSENSITIVE)
                : mode == Mode.NUMERIC_CONSTANT
                ? Pattern.compile("\\bconst(?:/\\d+|/high16|-wide(?:/\\d+|/high16)?)?\\s+[vp]\\d+,\\s*" + Pattern.quote(query.trim()) + "\\b")
                : Pattern.compile("^\\s*(?:invoke-|iget|sget|iput|sput).*" + Pattern.quote(query.trim()));
    }

    private static void scanLines(String clsName, List<String> lines, Pattern pat, int cap, List<Match> out) {
        String currentMethod = "<class>";
        for (int i = 0; i < lines.size(); i++) {
            String t = lines.get(i).trim();
            if (t.startsWith(".method ")) {
                String[] parts = t.split("\\s+");
                currentMethod = parts[parts.length - 1];
            } else if (t.equals(".end method")) {
                currentMethod = "<class>";
            } else if (pat.matcher(t).find()) {
                out.add(new Match(clsName, currentMethod, i + 1, t));
                if (out.size() >= cap) return;
            }
        }
    }
}

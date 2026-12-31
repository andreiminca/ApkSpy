package dev.apkjadx.core;

import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recaf-inspired Smali Register Read/Write analyzer and inline EXPR expander.
 */
public final class SmaliRegisterAnalyzer {
    public record RegAccess(int lineIndex, boolean write, String line) {}

    private static final Pattern REG_PAT = Pattern.compile("\\b([vp]\\d+)\\b");
    private static final Set<String> DEST_FIRST_PREFIXES = Set.of(
            "const", "move", "iget", "sget", "aget", "new-instance", "new-array",
            "array-length", "instance-of", "cmp", "add-", "sub-", "rsub-", "mul-",
            "div-", "rem-", "and-", "or-", "xor-", "shl-", "shr-", "ushr-", "neg-", "not-"
    );

    private SmaliRegisterAnalyzer() {}

    public static List<RegAccess> analyzeRegister(String smaliText, String regName) {
        if (smaliText == null || regName == null || !regName.matches("[vp]\\d+")) return List.of();
        String[] lines = smaliText.replace("\r\n", "\n").split("\n", -1);
        List<RegAccess> out = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.isEmpty() || t.startsWith(".") || t.startsWith("#") || t.startsWith(":")) continue;
            String opcode = t.split("\\s+", 2)[0];
            boolean writesFirst = isDestFirstOpcode(opcode);
            Matcher m = REG_PAT.matcher(t);
            boolean first = true;
            boolean sawWrite = false, sawRead = false;
            while (m.find()) {
                if (m.group(1).equals(regName)) {
                    if (first && writesFirst) sawWrite = true;
                    else sawRead = true;
                }
                first = false;
            }
            if (sawWrite) out.add(new RegAccess(i, true, t));
            else if (sawRead) out.add(new RegAccess(i, false, t));
        }
        return out;
    }

    private static boolean isDestFirstOpcode(String opcode) {
        for (String p : DEST_FIRST_PREFIXES) {
            if (opcode.startsWith(p)) return true;
        }
        return opcode.contains("-to-");
    }

    /** Expands all {@code EXPR <java>;} lines in {@code classSmali} bottom-up using SnippetInjector. */
    public static String expandInlineExpr(String classSmali, Path phantomJar) throws Exception {
        List<String> lines = new ArrayList<>(Arrays.asList(classSmali.replace("\r\n", "\n").split("\n", -1)));
        List<Integer> exprLines = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().startsWith("EXPR ")) exprLines.add(i);
        }
        if (exprLines.isEmpty()) return classSmali;
        String current = String.join("\n", lines);
        for (int k = exprLines.size() - 1; k >= 0; k--) {
            int idx = exprLines.get(k);
            String[] curLines = current.split("\n", -1);
            String javaCode = curLines[idx].trim().substring("EXPR ".length()).trim();
            if (!javaCode.endsWith(";") && !javaCode.endsWith("}")) javaCode += ";";
            String header = findEnclosingMethodHeader(curLines, idx);
            var ctx = header != null ? SnippetInjector.parseMethodHeader(header) : new SnippetInjector.MethodContext("", List.of());
            var compiled = SnippetInjector.compileContextSnippet(javaCode, ctx, phantomJar);
            curLines[idx] = "    # EXPR " + javaCode;
            current = SnippetInjector.spliceIntoClass(String.join("\n", curLines), idx, compiled);
        }
        return current;
    }

    private static String findEnclosingMethodHeader(String[] lines, int lineIdx) {
        for (int i = lineIdx; i >= 0; i--) {
            String t = lines[i].trim();
            if (t.startsWith(".method ")) return t;
            if (t.equals(".end method") && i < lineIdx) return null;
        }
        return null;
    }
}

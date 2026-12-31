package dev.apkjadx.core;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.apkjadx.core.ApktoolFacade.*;

/**
 * Compiles an isolated Java snippet against android.jar (no obfuscated class dependencies)
 * and splices the resulting Smali instructions into any target method with automatic register relocation.
 */
public final class SnippetInjector {
    public record Param(String reg, String javaType) {}
    public record MethodContext(String header, List<Param> params) {
        public String summary() {
            if (params.isEmpty()) return "(no params)";
            var sb = new StringBuilder();
            for (int i = 0; i < params.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(params.get(i).javaType()).append(' ').append(params.get(i).reg());
            }
            return sb.toString();
        }
    }
    public record CompiledSnippet(int localsNeeded, List<String> instructions) {}

    private static final AtomicInteger SEQ = new AtomicInteger(1);
    private static final Pattern VREG_PAT = Pattern.compile("\\bv(\\d+)\\b");
    private static final Pattern LABEL_PAT = Pattern.compile(":([A-Za-z0-9_]+)");
    private static final Pattern LOCALS_LINE = Pattern.compile("^(\\s*)\\.(locals|registers)\\s+(\\d+)(.*)$");

    public static MethodContext parseMethodHeader(String methodHeader) {
        if (methodHeader == null || !methodHeader.trim().startsWith(".method ")) {
            return new MethodContext("", List.of());
        }
        String t = methodHeader.trim();
        boolean isStatic = Arrays.asList(t.split("\\s+")).contains("static");
        int open = t.indexOf('('), close = t.indexOf(')');
        if (open < 0 || close < open) return new MethodContext(t, List.of());

        List<Param> params = new ArrayList<>();
        int reg = 0;
        if (!isStatic) {
            params.add(new Param("p0", "Object"));
            reg = 1;
        }
        String sig = t.substring(open + 1, close);
        for (int i = 0; i < sig.length(); ) {
            char ch = sig.charAt(i);
            switch (ch) {
                case 'Z' -> { params.add(new Param("p" + reg, "boolean")); reg++; i++; }
                case 'B' -> { params.add(new Param("p" + reg, "byte")); reg++; i++; }
                case 'S' -> { params.add(new Param("p" + reg, "short")); reg++; i++; }
                case 'C' -> { params.add(new Param("p" + reg, "char")); reg++; i++; }
                case 'I' -> { params.add(new Param("p" + reg, "int")); reg++; i++; }
                case 'F' -> { params.add(new Param("p" + reg, "float")); reg++; i++; }
                case 'J' -> { params.add(new Param("p" + reg, "long")); reg += 2; i++; }
                case 'D' -> { params.add(new Param("p" + reg, "double")); reg += 2; i++; }
                case 'L' -> {
                    int semi = sig.indexOf(';', i);
                    String desc = semi > i ? sig.substring(i, semi + 1) : "Ljava/lang/Object;";
                    String jt = switch (desc) {
                        case "Ljava/lang/String;" -> "String";
                        case "Ljava/lang/CharSequence;" -> "CharSequence";
                        case "Landroid/content/Context;" -> "android.content.Context";
                        case "Landroid/os/Bundle;" -> "android.os.Bundle";
                        case "Landroid/content/Intent;" -> "android.content.Intent";
                        default -> "Object";
                    };
                    params.add(new Param("p" + reg, jt));
                    reg++;
                    i = semi > i ? semi + 1 : sig.length();
                }
                case '[' -> {
                    int j = i + 1;
                    while (j < sig.length() && sig.charAt(j) == '[') j++;
                    if (j < sig.length() && sig.charAt(j) == 'L') {
                        int semi = sig.indexOf(';', j);
                        j = semi > j ? semi + 1 : sig.length();
                    } else if (j < sig.length()) {
                        j++;
                    }
                    params.add(new Param("p" + reg, "Object"));
                    reg++;
                    i = j;
                }
                default -> i++;
            }
        }
        return new MethodContext(t, List.copyOf(params));
    }

    public static String returnTypeFromHeader(String methodHeader) {
        if (methodHeader == null) return "void";
        int close = methodHeader.lastIndexOf(')');
        if (close < 0 || close + 1 >= methodHeader.length()) return "void";
        String ret = methodHeader.substring(close + 1).trim();
        if (ret.isEmpty()) return "void";
        return switch (ret.charAt(0)) {
            case 'V' -> "void";
            case 'Z' -> "boolean";
            case 'B' -> "byte";
            case 'S' -> "short";
            case 'C' -> "char";
            case 'I' -> "int";
            case 'F' -> "float";
            case 'J' -> "long";
            case 'D' -> "double";
            case 'L' -> switch (ret) {
                case "Ljava/lang/String;" -> "String";
                case "Ljava/lang/CharSequence;" -> "CharSequence";
                default -> "Object";
            };
            case '[' -> "Object";
            default -> "Object";
        };
    }

    public static String replaceMethodWithJava(String classSmali, String methodHeader, String javaBody) throws Exception {
        return replaceMethodWithJava(classSmali, methodHeader, javaBody, null);
    }

    public static String replaceMethodWithJava(String classSmali, String methodHeader, String javaBody, Path phantomJar) throws Exception {
        MethodContext ctx = parseMethodHeader(methodHeader);
        boolean isStatic = Arrays.asList(methodHeader.trim().split("\\s+")).contains("static");
        String retType = returnTypeFromHeader(methodHeader);

        var sigParams = new StringBuilder();
        for (Param p : ctx.params()) {
            if (!isStatic && p.reg().equals("p0")) continue; // instance method gets `this` automatically
            if (sigParams.length() > 0) sigParams.append(", ");
            sigParams.append(p.javaType()).append(' ').append(p.reg());
        }

        Path tmp = Files.createTempDirectory("apkspy-rep-");
        List<String> newBodyLines;
        try {
            Path android = tool("platforms", "android.jar");
            String src = "public final class _ApkSpyReplace {\n"
                    + "    public " + (isStatic ? "static " : "") + retType + " _target(" + sigParams + ") throws Throwable {\n"
                    + javaBody + "\n    }\n}\n";
            Path javaFile = Files.writeString(tmp.resolve("_ApkSpyReplace.java"), src);
            Path classes = Files.createDirectory(tmp.resolve("classes"));
            if (phantomJar != null && Files.isRegularFile(phantomJar)) {
                run(BIN.resolve("javac"), "-proc:none", "-encoding", "UTF-8", "-source", "8", "-target", "8",
                        "-bootclasspath", android, "-cp", phantomJar, "-d", classes, javaFile);
            } else {
                run(BIN.resolve("javac"), "-proc:none", "-encoding", "UTF-8", "-source", "8", "-target", "8",
                        "-bootclasspath", android, "-d", classes, javaFile);
            }
            Path clsFile = classes.resolve("_ApkSpyReplace.class");
            run(JAVA, "-cp", tool("build-tools", "lib/d8.jar"), "com.android.tools.r8.D8",
                    "--lib", android, "--output", tmp, clsFile);
            Path smaliDir = CompilerBridge.disassemble(tmp);
            Path smaliFile = smaliDir.resolve("_ApkSpyReplace.smali");
            if (!Files.isRegularFile(smaliFile)) throw new IOException("Disassembled replacement not found");

            newBodyLines = new ArrayList<>();
            boolean inTarget = false;
            for (String l : Files.readAllLines(smaliFile)) {
                String t = l.trim();
                if (!inTarget) {
                    if (t.startsWith(".method ") && t.contains("_target(")) inTarget = true;
                    continue;
                }
                if (t.equals(".end method")) break;
                if (t.startsWith(".line ")) continue;
                newBodyLines.add(l);
            }
            if (!inTarget) throw new IOException("Compiled replacement missing _target method");
        } finally {
            try (var walk = Files.walk(tmp)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                });
            }
        }

        List<String> lines = new ArrayList<>(Arrays.asList(classSmali.split("\n", -1)));
        String targetHeader = methodHeader.trim();
        int mStart = -1, mEnd = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().equals(targetHeader)) {
                mStart = i;
                for (int j = i + 1; j < lines.size(); j++) {
                    if (lines.get(j).trim().equals(".end method")) { mEnd = j; break; }
                }
                break;
            }
        }
        if (mStart < 0 || mEnd < 0) throw new IOException("Target method not found: " + targetHeader);

        List<String> out = new ArrayList<>(lines.subList(0, mStart + 1));
        out.addAll(newBodyLines);
        out.addAll(lines.subList(mEnd, lines.size()));
        return String.join("\n", out);
    }

    public static CompiledSnippet compileSnippet(String javaBody) throws Exception {
        return compileContextSnippet(javaBody, new MethodContext("", List.of()));
    }

    public static CompiledSnippet compileContextSnippet(String javaBody, MethodContext ctx) throws Exception {
        return compileContextSnippet(javaBody, ctx, null);
    }

    public static CompiledSnippet compileContextSnippet(String javaBody, MethodContext ctx, Path phantomJar) throws Exception {
        Path tmp = Files.createTempDirectory("apkspy-snip-");
        try {
            Path android = tool("platforms", "android.jar");
            StringBuilder sigParams = new StringBuilder();
            if (ctx != null && !ctx.params().isEmpty()) {
                for (int i = 0; i < ctx.params().size(); i++) {
                    if (i > 0) sigParams.append(", ");
                    var p = ctx.params().get(i);
                    sigParams.append(p.javaType()).append(' ').append(p.reg());
                }
            }
            String src = "public final class _ApkSpySnippet {\n"
                    + "    public static void run(" + sigParams + ") throws Throwable {\n"
                    + javaBody + "\n    }\n}\n";
            Path javaFile = Files.writeString(tmp.resolve("_ApkSpySnippet.java"), src);
            Path classes = Files.createDirectory(tmp.resolve("classes"));
            if (phantomJar != null && Files.isRegularFile(phantomJar)) {
                run(BIN.resolve("javac"), "-proc:none", "-encoding", "UTF-8", "-source", "8", "-target", "8",
                        "-bootclasspath", android, "-cp", phantomJar, "-d", classes, javaFile);
            } else {
                run(BIN.resolve("javac"), "-proc:none", "-encoding", "UTF-8", "-source", "8", "-target", "8",
                        "-bootclasspath", android, "-d", classes, javaFile);
            }
            Path clsFile = classes.resolve("_ApkSpySnippet.class");
            run(JAVA, "-cp", tool("build-tools", "lib/d8.jar"), "com.android.tools.r8.D8",
                    "--lib", android, "--output", tmp, clsFile);
            Path smaliDir = CompilerBridge.disassemble(tmp);
            Path smaliFile = smaliDir.resolve("_ApkSpySnippet.smali");
            if (!Files.isRegularFile(smaliFile)) throw new IOException("Disassembled snippet not found");
            return extractRunMethod(Files.readAllLines(smaliFile));
        } finally {
            try (var walk = Files.walk(tmp)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                });
            }
        }
    }

    static CompiledSnippet extractRunMethod(List<String> lines) throws IOException {
        boolean inRun = false;
        boolean inAnnotation = false;
        int locals = 0;
        List<String> body = new ArrayList<>();
        for (String line : lines) {
            String t = line.trim();
            if (!inRun) {
                if (t.startsWith(".method ") && t.contains("run(")) inRun = true;
                continue;
            }
            if (t.equals(".end method")) break;
            if (t.startsWith(".annotation ")) {
                inAnnotation = true;
                continue;
            }
            if (inAnnotation) {
                if (t.equals(".end annotation")) inAnnotation = false;
                continue;
            }
            if (t.startsWith(".locals ") || t.startsWith(".registers ")) {
                locals = Integer.parseInt(t.split("\\s+")[1]);
                continue;
            }
            if (t.startsWith(".line ") || t.isEmpty()) continue;
            body.add(line);
        }
        if (!inRun) throw new IOException("Compiled snippet missing run()V");
        if (!body.isEmpty() && body.get(body.size() - 1).trim().equals("return-void")) {
            body.remove(body.size() - 1);
        }
        return new CompiledSnippet(locals, List.copyOf(body));
    }

    /**
     * Splices compiled instructions into {@code classSmali} right after {@code targetLineIndex} (0-based),
     * bumping the enclosing method's {@code .locals} and relocating {@code v0..vN} + labels.
     */
    public static String spliceIntoClass(String classSmali, int targetLineIndex, CompiledSnippet snippet) throws IOException {
        List<String> lines = new ArrayList<>(Arrays.asList(classSmali.replace("\r\n", "\n").split("\n", -1)));
        if (targetLineIndex < 0 || targetLineIndex >= lines.size()) {
            throw new IOException("Target line out of range");
        }
        int mStart = -1, mEnd = -1, localsIdx = -1, existingLocals = 0;
        for (int i = targetLineIndex; i >= 0; i--) {
            if (lines.get(i).trim().startsWith(".method ")) { mStart = i; break; }
            if (lines.get(i).trim().equals(".end method") && i < targetLineIndex) break;
        }
        if (mStart < 0) throw new IOException("Caret is not inside a .method");
        for (int i = mStart + 1; i < lines.size(); i++) {
            String t = lines.get(i).trim();
            if (t.equals(".end method")) { mEnd = i; break; }
            if (localsIdx < 0) {
                Matcher lm = LOCALS_LINE.matcher(lines.get(i));
                if (lm.matches()) {
                    localsIdx = i;
                    existingLocals = Integer.parseInt(lm.group(3));
                    if (lm.group(2).equals("registers")) {
                        throw new IOException("Method uses .registers; switch to .locals or edit directly");
                    }
                }
            }
        }
        if (mEnd < 0 || targetLineIndex >= mEnd) throw new IOException("Malformed .method block");

        int id = SEQ.getAndIncrement();
        int totalLocals = existingLocals + snippet.localsNeeded();
        List<String> relocated = new ArrayList<>(snippet.instructions().size() + 2);
        relocated.add("    # ApkSpy Java snippet #" + id);
        for (String instr : snippet.instructions()) {
            String shifted = shiftRegisters(instr, existingLocals);
            shifted = LABEL_PAT.matcher(shifted).replaceAll(":apkspy_" + id + "_$1");
            validateShiftedInstruction(shifted);
            relocated.add(shifted);
        }

        if (localsIdx >= 0 && snippet.localsNeeded() > 0) {
            Matcher lm = LOCALS_LINE.matcher(lines.get(localsIdx));
            if (lm.matches()) {
                lines.set(localsIdx, lm.group(1) + ".locals " + totalLocals + lm.group(4));
            }
        } else if (localsIdx < 0 && snippet.localsNeeded() > 0) {
            lines.add(mStart + 1, "    .locals " + snippet.localsNeeded());
            if (targetLineIndex >= mStart) targetLineIndex++;
            mEnd++;
        }
        int insertAt = Math.min(targetLineIndex + 1, mEnd);
        lines.addAll(insertAt, relocated);
        return String.join("\n", lines);
    }

    private static void validateShiftedInstruction(String instr) throws IOException {
        Matcher m = VREG_PAT.matcher(instr);
        while (m.find()) {
            int reg = Integer.parseInt(m.group(1));
            if (reg >= 16) {
                throw new IOException("Register budget exceeded (v" + reg + " >= v16) for inline splice. Use 'Replace Method with Java...' instead.");
            }
        }
    }

    private static String shiftRegisters(String line, int offset) {
        if (offset == 0) return line;
        Matcher m = VREG_PAT.matcher(line);
        var sb = new StringBuilder();
        while (m.find()) {
            int reg = Integer.parseInt(m.group(1)) + offset;
            m.appendReplacement(sb, "v" + reg);
        }
        m.appendTail(sb);
        return sb.toString();
    }
}

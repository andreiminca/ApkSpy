package dev.apkjadx.core;

import java.util.*;

/**
 * Safe peephole Smali deobfuscator: removes dead nop instructions and fallthrough gotos.
 */
public final class SmaliDeobfuscator {
    public record Result(String smali, int removedNops, int removedDeadGotos) {}

    private SmaliDeobfuscator() {}

    public static Result simplify(String classSmali) {
        if (classSmali == null || classSmali.isBlank()) return new Result("", 0, 0);
        String[] lines = classSmali.replace("\r\n", "\n").split("\n", -1);
        List<String> out = new ArrayList<>(lines.length);
        int nops = 0, gotos = 0;

        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.equals("nop")) {
                nops++;
                continue;
            }
            if (t.startsWith("goto ") || t.startsWith("goto/16 ") || t.startsWith("goto/32 ")) {
                String target = t.split("\\s+", 2)[1].trim();
                int next = i + 1;
                while (next < lines.length && lines[next].trim().isEmpty()) next++;
                if (next < lines.length && lines[next].trim().equals(target)) {
                    gotos++;
                    continue;
                }
            }
            out.add(lines[i]);
        }
        return new Result(String.join("\n", out), nops, gotos);
    }
}

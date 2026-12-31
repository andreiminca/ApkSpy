package dev.apkjadx.core;

import java.util.*;

/**
 * Recaf-inspired ProGuard & Tiny v2 mapping parser and JADX/ApkSpy mapping bridge.
 */
public final class MappingImporter {
    public record MappingSet(
            Map<String, String> classes,
            Map<String, String> methods,
            Map<String, String> fields
    ) {
        public int totalEntries() {
            return classes.size() + methods.size() + fields.size();
        }
    }

    private MappingImporter() {}

    public static MappingSet parseProguard(String text) {
        Map<String, String> classes = new LinkedHashMap<>();
        Map<String, String> methods = new LinkedHashMap<>();
        Map<String, String> fields = new LinkedHashMap<>();
        if (text == null || text.isBlank()) return new MappingSet(classes, methods, fields);

        String currentDeobf = null;
        for (String raw : text.replace("\r\n", "\n").split("\n", -1)) {
            String t = raw.trim();
            if (t.isEmpty() || t.startsWith("#")) continue;
            if (!raw.startsWith(" ") && !raw.startsWith("\t") && t.endsWith(":") && t.contains("->")) {
                String[] parts = t.substring(0, t.length() - 1).split("\\s*->\\s*", 2);
                if (parts.length == 2) {
                    currentDeobf = parts[0].trim();
                    String obf = parts[1].trim();
                    classes.put(obf, currentDeobf);
                }
            } else if (currentDeobf != null && t.contains("->")) {
                String[] parts = t.split("\\s*->\\s*", 2);
                if (parts.length == 2) {
                    String left = parts[0].replaceAll("^\\d+:\\d+:", "").trim();
                    String obfName = parts[1].trim();
                    if (left.contains("(")) {
                        int sp = left.indexOf(' ');
                        String deobfMth = sp > 0 ? left.substring(sp + 1, left.indexOf('(')).trim() : obfName;
                        methods.put(currentDeobf + "." + obfName, deobfMth);
                    } else {
                        int sp = left.lastIndexOf(' ');
                        String deobfFld = sp > 0 ? left.substring(sp + 1).trim() : obfName;
                        fields.put(currentDeobf + "." + obfName, deobfFld);
                    }
                }
            }
        }
        return new MappingSet(Collections.unmodifiableMap(classes),
                Collections.unmodifiableMap(methods),
                Collections.unmodifiableMap(fields));
    }

    public static MappingSet parseTinyV2(String text) {
        Map<String, String> classes = new LinkedHashMap<>();
        Map<String, String> methods = new LinkedHashMap<>();
        Map<String, String> fields = new LinkedHashMap<>();
        if (text == null || text.isBlank()) return new MappingSet(classes, methods, fields);

        String currentCls = null;
        for (String raw : text.replace("\r\n", "\n").split("\n", -1)) {
            if (raw.isBlank() || raw.startsWith("tiny\t")) continue;
            String[] cols = raw.split("\t", -1);
            if (cols.length >= 3 && cols[0].equals("c")) {
                currentCls = cols[2].replace('/', '.');
                classes.put(cols[1].replace('/', '.'), currentCls);
            } else if (currentCls != null && cols.length >= 5 && cols[1].equals("m")) {
                methods.put(currentCls + "." + cols[3], cols[4]);
            } else if (currentCls != null && cols.length >= 5 && cols[1].equals("f")) {
                fields.put(currentCls + "." + cols[3], cols[4]);
            }
        }
        return new MappingSet(Collections.unmodifiableMap(classes),
                Collections.unmodifiableMap(methods),
                Collections.unmodifiableMap(fields));
    }
}

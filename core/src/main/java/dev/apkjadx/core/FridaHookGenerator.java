package dev.apkjadx.core;

import java.util.ArrayList;
import java.util.List;

/** Generates ready-to-paste Frida JavaScript hooks from Dalvik/Smali method headers. */
public final class FridaHookGenerator {
    private FridaHookGenerator() {}

    public static String fromSmaliMethod(String rawClassName, String methodHeader) {
        if (rawClassName == null || rawClassName.isBlank() || methodHeader == null || methodHeader.isBlank()) {
            throw new IllegalArgumentException("Class name and method header are required");
        }
        String className = rawClassName.replace('/', '.');
        if (className.startsWith("L") && className.endsWith(";")) {
            className = className.substring(1, className.length() - 1);
        }

        String[] tokens = methodHeader.trim().split("\\s+");
        String sig = tokens[tokens.length - 1];
        int lp = sig.indexOf('(');
        int rp = sig.indexOf(')');
        if (lp <= 0 || rp < lp) {
            throw new IllegalArgumentException("Invalid Dalvik method signature: " + methodHeader);
        }
        String methodName = sig.substring(0, lp);
        String paramsDesc = sig.substring(lp + 1, rp);
        String retDesc = sig.substring(rp + 1);
        List<String> fridaTypes = parseFridaTypes(paramsDesc);

        StringBuilder argList = new StringBuilder();
        StringBuilder overloadArgs = new StringBuilder();
        for (int i = 0; i < fridaTypes.size(); i++) {
            if (i > 0) {
                argList.append(", ");
                overloadArgs.append(", ");
            }
            argList.append("arg").append(i);
            overloadArgs.append('\'').append(fridaTypes.get(i)).append('\'');
        }

        String jsMethod = "<init>".equals(methodName) ? "$init" : methodName;
        boolean isVoid = "V".equals(retDesc);
        String safeVar = className.substring(className.lastIndexOf('.') + 1).replaceAll("[^A-Za-z0-9_]", "_");
        if (safeVar.isEmpty() || Character.isDigit(safeVar.charAt(0))) safeVar = "Target_" + safeVar;

        var sb = new StringBuilder();
        sb.append("Java.perform(function () {\n");
        sb.append("    var ").append(safeVar).append(" = Java.use(\"").append(className).append("\");\n");
        sb.append("    ").append(safeVar).append("[\"").append(jsMethod).append("\"].overload(")
                .append(overloadArgs).append(").implementation = function (").append(argList).append(") {\n");
        sb.append("        console.log(\"[ApkSpy] ").append(className).append(".").append(jsMethod).append("(\"");
        for (int i = 0; i < fridaTypes.size(); i++) {
            if (i > 0) sb.append(" + \", \"");
            sb.append(" + arg").append(i);
        }
        sb.append(" + \")\");\n");
        if (isVoid) {
            sb.append("        this[\"").append(jsMethod).append("\"](").append(argList).append(");\n");
        } else {
            sb.append("        var ret = this[\"").append(jsMethod).append("\"](").append(argList).append(");\n");
            sb.append("        console.log(\"[ApkSpy]   => \" + ret);\n");
            sb.append("        return ret;\n");
        }
        sb.append("    };\n");
        sb.append("});");
        return sb.toString();
    }

    public static String overrideReturn(String rawClassName, String methodHeader, String returnJsExpr) {
        String className = rawClassName.replace('/', '.');
        if (className.startsWith("L") && className.endsWith(";")) {
            className = className.substring(1, className.length() - 1);
        }
        String[] tokens = methodHeader.trim().split("\\s+");
        String sig = tokens[tokens.length - 1];
        int lp = sig.indexOf('(');
        int rp = sig.indexOf(')');
        if (lp <= 0 || rp < lp) throw new IllegalArgumentException("Invalid method signature: " + methodHeader);
        String methodName = sig.substring(0, lp);
        List<String> fridaTypes = parseFridaTypes(sig.substring(lp + 1, rp));
        StringBuilder argList = new StringBuilder();
        StringBuilder overloadArgs = new StringBuilder();
        for (int i = 0; i < fridaTypes.size(); i++) {
            if (i > 0) { argList.append(", "); overloadArgs.append(", "); }
            argList.append("arg").append(i);
            overloadArgs.append('\'').append(fridaTypes.get(i)).append('\'');
        }
        String jsMethod = "<init>".equals(methodName) ? "$init" : methodName;
        String safeVar = className.substring(className.lastIndexOf('.') + 1).replaceAll("[^A-Za-z0-9_]", "_");
        if (safeVar.isEmpty() || Character.isDigit(safeVar.charAt(0))) safeVar = "Target_" + safeVar;
        return "Java.perform(function () {\n"
                + "    var " + safeVar + " = Java.use(\"" + className + "\");\n"
                + "    " + safeVar + "[\"" + jsMethod + "\"].overload(" + overloadArgs + ").implementation = function (" + argList + ") {\n"
                + "        console.log(\"[ApkSpy Override] " + className + "." + jsMethod + " -> " + returnJsExpr.replace("\"", "\\\"") + "\");\n"
                + "        return " + returnJsExpr + ";\n"
                + "    };\n"
                + "});\n";
    }

    static List<String> parseFridaTypes(String desc) {
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < desc.length()) {
            int arrayDim = 0;
            while (i < desc.length() && desc.charAt(i) == '[') {
                arrayDim++;
                i++;
            }
            if (i >= desc.length()) break;
            char c = desc.charAt(i++);
            String base;
            if (c == 'L') {
                int semi = desc.indexOf(';', i);
                if (semi < 0) break;
                base = desc.substring(i, semi).replace('/', '.');
                i = semi + 1;
            } else {
                base = switch (c) {
                    case 'Z' -> "boolean";
                    case 'B' -> "byte";
                    case 'S' -> "short";
                    case 'C' -> "char";
                    case 'I' -> "int";
                    case 'J' -> "long";
                    case 'F' -> "float";
                    case 'D' -> "double";
                    default -> "java.lang.Object";
                };
            }
            if (arrayDim > 0) {
                String prefix = "[".repeat(arrayDim);
                if (c == 'L') {
                    out.add(prefix + "L" + base + ";");
                } else {
                    out.add(prefix + c);
                }
            } else {
                out.add(base);
            }
        }
        return out;
    }
}

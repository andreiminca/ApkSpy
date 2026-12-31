package dev.apkjadx.core;

import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/**
 * Recaf-inspired Phantom Class Generator: synthesizes minimal JVM .class skeletons
 * from decoded Smali headers so javac can compile Java snippets that reference
 * obfuscated or app-internal classes, fields, and methods directly.
 */
public final class PhantomJarBuilder {
    private static final Map<Object, Path> CACHE = new ConcurrentHashMap<>();

    private PhantomJarBuilder() {}

    public static Path buildCached(JadxDecompiler decompiler) throws IOException {
        if (decompiler == null) return null;
        Path cached = CACHE.get(decompiler);
        if (cached != null && Files.isRegularFile(cached)) return cached;
        Path jar = Files.createTempFile("apkspy-phantom-jadx-", ".jar");
        jar.toFile().deleteOnExit();
        Set<String> seen = new HashSet<>();
        try (var jos = new JarOutputStream(Files.newOutputStream(jar))) {
            for (JavaClass jc : decompiler.getClassesWithInners()) {
                byte[] bytes = synthesizeFromSmali(jc.getSmali(), seen);
                if (bytes != null) {
                    String entryName = jc.getRawName().replace('.', '/') + ".class";
                    jos.putNextEntry(new JarEntry(entryName));
                    jos.write(bytes);
                    jos.closeEntry();
                }
            }
        }
        CACHE.put(decompiler, jar);
        return jar;
    }

    public static Path buildCached(Path apktoolDir) throws IOException {
        if (apktoolDir == null || !Files.isDirectory(apktoolDir)) return null;
        Path norm = apktoolDir.toAbsolutePath().normalize();
        Path cached = CACHE.get(norm);
        if (cached != null && Files.isRegularFile(cached)) return cached;
        Path jar = Files.createTempFile("apkspy-phantom-", ".jar");
        jar.toFile().deleteOnExit();
        build(norm, jar);
        CACHE.put(norm, jar);
        return jar;
    }

    public static void invalidate(Path apktoolDir) {
        if (apktoolDir != null) CACHE.remove(apktoolDir.toAbsolutePath().normalize());
    }

    public static int build(Path apktoolDir, Path outJar) throws IOException {
        if (apktoolDir == null || !Files.isDirectory(apktoolDir)) return 0;
        List<Path> smaliRoots = new ArrayList<>();
        try (var s = Files.list(apktoolDir)) {
            s.filter(Files::isDirectory)
                    .filter(p -> p.getFileName().toString().equals("smali")
                            || p.getFileName().toString().startsWith("smali_classes"))
                    .forEach(smaliRoots::add);
        }
        int count = 0;
        Set<String> seen = new HashSet<>();
        try (var jos = new JarOutputStream(Files.newOutputStream(outJar))) {
            for (Path root : smaliRoots) {
                try (var walk = Files.walk(root)) {
                    for (Path file : walk.filter(Files::isRegularFile)
                            .filter(p -> p.getFileName().toString().endsWith(".smali")).toList()) {
                        byte[] bytes = synthesizeFromSmali(Files.readString(file, StandardCharsets.UTF_8), seen);
                        if (bytes != null) {
                            String rel = root.relativize(file).toString().replace('\\', '/');
                            String entryName = rel.substring(0, rel.length() - ".smali".length()) + ".class";
                            jos.putNextEntry(new JarEntry(entryName));
                            jos.write(bytes);
                            jos.closeEntry();
                            count++;
                        }
                    }
                }
            }
        }
        return count;
    }

    static byte[] synthesizeFromSmali(String smali, Set<String> seenInternalNames) {
        if (smali == null || smali.isBlank()) return null;
        String[] lines = smali.replace("\r\n", "\n").split("\n", -1);
        String internalName = null;
        int classAcc = Opcodes.ACC_PUBLIC;
        String superName = "java/lang/Object";
        List<String> interfaces = new ArrayList<>();
        List<String> fieldLines = new ArrayList<>();
        List<String> methodLines = new ArrayList<>();

        for (String raw : lines) {
            String t = raw.trim();
            if (t.startsWith(".class ")) {
                String[] parts = t.split("\\s+");
                String desc = parts[parts.length - 1];
                if (desc.startsWith("L") && desc.endsWith(";")) {
                    internalName = desc.substring(1, desc.length() - 1);
                    classAcc = parseAccess(parts, true);
                }
            } else if (t.startsWith(".super ")) {
                String desc = t.substring(".super ".length()).trim();
                if (desc.startsWith("L") && desc.endsWith(";")) superName = desc.substring(1, desc.length() - 1);
            } else if (t.startsWith(".implements ")) {
                String desc = t.substring(".implements ".length()).trim();
                if (desc.startsWith("L") && desc.endsWith(";")) interfaces.add(desc.substring(1, desc.length() - 1));
            } else if (t.startsWith(".field ")) {
                fieldLines.add(t);
            } else if (t.startsWith(".method ")) {
                methodLines.add(t);
            }
        }
        if (internalName == null || internalName.startsWith("java/") || internalName.startsWith("javax/")) return null;
        if (seenInternalNames != null && !seenInternalNames.add(internalName)) return null;

        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_8, classAcc, internalName, null, superName,
                interfaces.isEmpty() ? null : interfaces.toArray(String[]::new));

        for (String fl : fieldLines) {
            String head = fl.split("=", 2)[0].trim();
            String[] parts = head.split("\\s+");
            String nameDesc = parts[parts.length - 1];
            int colon = nameDesc.indexOf(':');
            if (colon > 0 && colon + 1 < nameDesc.length()) {
                String fname = nameDesc.substring(0, colon);
                String fdesc = nameDesc.substring(colon + 1);
                if (isValidDescriptor(fdesc)) {
                    cw.visitField(parseAccess(parts, false), fname, fdesc, null, null).visitEnd();
                }
            }
        }

        for (String ml : methodLines) {
            String[] parts = ml.split("\\s+");
            String sig = parts[parts.length - 1];
            int open = sig.indexOf('(');
            int close = sig.indexOf(')');
            if (open > 0 && close > open && close + 1 < sig.length()) {
                String mname = sig.substring(0, open);
                String mdesc = sig.substring(open);
                int acc = parseAccess(parts, false);
                if ((acc & Opcodes.ACC_BRIDGE) != 0 || (acc & Opcodes.ACC_SYNTHETIC) != 0) continue;
                MethodVisitor mv = cw.visitMethod(acc, mname, mdesc, null, null);
                if ((acc & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0) {
                    mv.visitCode();
                    mv.visitInsn(Opcodes.ACONST_NULL);
                    mv.visitInsn(Opcodes.ATHROW);
                    mv.visitMaxs(1, 32);
                }
                mv.visitEnd();
            }
        }
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static boolean isValidDescriptor(String d) {
        return d.length() == 1 || d.startsWith("L") || d.startsWith("[");
    }

    private static int parseAccess(String[] parts, boolean isClass) {
        int acc = 0;
        for (int i = 1; i < parts.length - 1; i++) {
            switch (parts[i]) {
                case "public" -> acc |= Opcodes.ACC_PUBLIC;
                case "private" -> acc |= Opcodes.ACC_PRIVATE;
                case "protected" -> acc |= Opcodes.ACC_PROTECTED;
                case "static" -> acc |= Opcodes.ACC_STATIC;
                case "final" -> acc |= Opcodes.ACC_FINAL;
                case "abstract" -> acc |= Opcodes.ACC_ABSTRACT;
                case "interface" -> acc |= Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
                case "enum" -> acc |= Opcodes.ACC_ENUM;
                case "synthetic" -> acc |= Opcodes.ACC_SYNTHETIC;
                case "bridge" -> acc |= Opcodes.ACC_BRIDGE;
                case "native" -> { if (!isClass) acc |= Opcodes.ACC_NATIVE; }
                default -> {}
            }
        }
        if ((acc & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) == 0) {
            acc |= Opcodes.ACC_PUBLIC;
        }
        return acc;
    }
}

package dev.apkjadx.core;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Injects libfrida-gadget.so into a decoded Apktool workspace and patches target class <clinit> + Manifest. */
public final class FridaGadgetInjector {
    public static final List<String> SUPPORTED_ABIS = List.of("arm64-v8a", "armeabi-v7a", "x86_64", "x86");

    private static final Pattern LOCALS_PAT = Pattern.compile("^(\\s*\\.(?:locals|registers)\\s+)(\\d+)(.*)$");
    private static final Pattern APP_NAME_PAT = Pattern.compile("<application\\b[^>]*android:name=\"([^\"]+)\"");
    private static final Pattern PKG_PAT = Pattern.compile("package=\"([^\"]+)\"");
    private static final Pattern MAIN_ACTIVITY_PAT = Pattern.compile("<activity\\b[^>]*android:name=\"([^\"]+)\"[^>]*>.*?android\\.intent\\.action\\.MAIN", Pattern.DOTALL);

    private FridaGadgetInjector() {}

    public static void inject(Path apktoolDir, Path gadgetSo, String abi, String targetClassName, String gadgetConfigJson) throws IOException {
        if (!SUPPORTED_ABIS.contains(abi)) {
            throw new IllegalArgumentException("Unsupported ABI: " + abi + " (expected one of " + SUPPORTED_ABIS + ")");
        }
        if (!Files.isRegularFile(gadgetSo)) {
            throw new NoSuchFileException("Frida gadget .so not found: " + gadgetSo);
        }

        Path libDir = Files.createDirectories(apktoolDir.resolve("lib").resolve(abi));
        Files.copy(gadgetSo, libDir.resolve("libfrida-gadget.so"), StandardCopyOption.REPLACE_EXISTING);
        if (gadgetConfigJson != null && !gadgetConfigJson.isBlank()) {
            Files.writeString(libDir.resolve("libfrida-gadget.config.so"), gadgetConfigJson);
        }

        String cls = (targetClassName != null && !targetClassName.isBlank())
                ? targetClassName.trim()
                : detectEntrypointClass(apktoolDir);
        if (cls == null || cls.isBlank()) {
            throw new IOException("Could not detect Application or MainActivity class from AndroidManifest.xml");
        }

        Path smaliFile = SmaliPatcher.resolveClassSmali(apktoolDir, cls);
        String smali = Files.readString(smaliFile);
        String patched = injectLoadLibraryInSmali(smali, "frida-gadget");
        Files.writeString(smaliFile, patched);

        patchManifestForGadget(apktoolDir);
    }

    public static String detectEntrypointClass(Path apktoolDir) throws IOException {
        Path manifest = apktoolDir.resolve("AndroidManifest.xml");
        if (!Files.isRegularFile(manifest)) return null;
        String xml = Files.readString(manifest);
        String pkg = find(PKG_PAT, xml);
        String app = find(APP_NAME_PAT, xml);
        if (app != null) return qualify(pkg, app);
        String act = find(MAIN_ACTIVITY_PAT, xml);
        return act != null ? qualify(pkg, act) : null;
    }

    public static String injectLoadLibraryInSmali(String classSmali, String libName) {
        String norm = classSmali.replace("\r\n", "\n");
        if (norm.contains("const-string v0, \"" + libName + "\"") && norm.contains("System;->loadLibrary")) {
            return norm;
        }
        String snippet = "    const-string v0, \"" + libName + "\"\n"
                + "    invoke-static {v0}, Ljava/lang/System;->loadLibrary(Ljava/lang/String;)V";

        String[] lines = norm.split("\n", -1);
        int clinitStart = -1;
        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith(".method ") && t.endsWith("<clinit>()V")) {
                clinitStart = i;
                break;
            }
        }

        var out = new StringBuilder();
        if (clinitStart >= 0) {
            boolean injected = false;
            for (int i = 0; i < lines.length; i++) {
                if (!injected && i > clinitStart) {
                    Matcher m = LOCALS_PAT.matcher(lines[i]);
                    if (m.matches()) {
                        int n = Math.max(1, Integer.parseInt(m.group(2)));
                        out.append(m.group(1)).append(n).append(m.group(3)).append('\n');
                        out.append(snippet).append('\n');
                        injected = true;
                        continue;
                    }
                    if (lines[i].trim().equals(".end method")) {
                        out.append("    .locals 1\n").append(snippet).append('\n');
                        out.append(lines[i]).append('\n');
                        injected = true;
                        continue;
                    }
                }
                out.append(lines[i]);
                if (i < lines.length - 1) out.append('\n');
            }
            return out.toString();
        }

        out.append(norm.stripTrailing()).append("\n\n")
                .append(".method static constructor <clinit>()V\n")
                .append("    .locals 1\n")
                .append(snippet).append('\n')
                .append("    return-void\n")
                .append(".end method\n");
        return out.toString();
    }

    private static void patchManifestForGadget(Path apktoolDir) throws IOException {
        Path manifest = apktoolDir.resolve("AndroidManifest.xml");
        if (!Files.isRegularFile(manifest)) return;
        String xml = Files.readString(manifest);
        if (!xml.contains("android.permission.INTERNET")) {
            xml = xml.replaceFirst("<application\\b",
                    "<uses-permission android:name=\"android.permission.INTERNET\"/>\n    <application");
        }
        if (xml.contains("android:extractNativeLibs=")) {
            xml = xml.replaceAll("android:extractNativeLibs=\"[^\"]*\"", "android:extractNativeLibs=\"true\"");
        } else {
            xml = xml.replaceFirst("<application\\b", "<application android:extractNativeLibs=\"true\"");
        }
        Files.writeString(manifest, xml);
    }

    private static String find(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() ? m.group(1) : null;
    }

    private static String qualify(String pkg, String name) {
        if (name.startsWith(".") && pkg != null) return pkg + name;
        if (!name.contains(".") && pkg != null) return pkg + "." + name;
        return name;
    }
}

package dev.apkjadx.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class MultiDexPatchTest {
    @TempDir Path temp;

    @Test
    void patchesAndRebuildsClassInClasses2DexWithFastDexOnly() throws Exception {
        Path apk = Path.of("sample/build/sample.apk");
        if (!Files.exists(apk)) {
            apk = Path.of("../sample/build/sample.apk");
        }
        Assumptions.assumeTrue(Files.isRegularFile(apk), "Run sample/build.ps1 first");

        try (var zip = new ZipFile(apk.toFile())) {
            assertNotNull(zip.getEntry("classes.dex"), "Expected classes.dex in sample.apk");
            assertNotNull(zip.getEntry("classes2.dex"), "Expected classes2.dex in sample.apk");
        }

        Path root = temp.resolve("ws");
        Files.createDirectories(root);
        Workspace ws = new Workspace(root, root.resolve("apktool"), root.resolve("jadx"));
        ApktoolFacade facade = new ApktoolFacade();
        facade.decode(Files.copy(apk, root.resolve("input.apk")), ws.apktoolDir(), true);

        String targetClass = "com.google.gson.Gson";
        Path smaliFile = SmaliPatcher.resolveClassSmali(ws.apktoolDir(), targetClass);
        assertTrue(smaliFile.toString().replace('\\', '/').contains("/smali_classes2/"),
                "Expected Gson in smali_classes2, got: " + smaliFile);
        assertFalse(Files.exists(ws.apktoolDir().resolve("smali/com/google/gson/Gson.smali")),
                "Gson.smali must not exist in primary smali/");

        String originalSmali = Files.readString(smaliFile).replace("\r\n", "\n");
        String[] lines = originalSmali.split("\n", -1);

        // Find toJson(Object)Ljava/lang/String; and inject a Java snippet
        int methodIdx = -1;
        int insertLine = -1;
        String methodHeader = null;
        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith(".method ") && t.contains("toJson(Ljava/lang/Object;)Ljava/lang/String;")) {
                methodIdx = i;
                methodHeader = t;
            } else if (methodIdx >= 0 && t.startsWith(".locals ")) {
                insertLine = i + 2; // 1-based line right after .locals
                break;
            }
        }
        assertTrue(methodIdx >= 0 && insertLine > 0, "Could not locate toJson(Object) in Gson.smali");

        var ctx = SnippetInjector.parseMethodHeader(methodHeader);
        var injected = SnippetInjector.compileContextSnippet(
                "android.util.Log.i(\"ApkSpyMultiDex\", \"p1=\" + p1);", ctx);
        String afterInject = SnippetInjector.spliceIntoClass(originalSmali, insertLine, injected);

        // Also test Replace Method with Java on another method in the same smali_classes2 class (serializeNulls()Z)
        String serializeNullsHeader = null;
        for (String l : lines) {
            String t = l.trim();
            if (t.startsWith(".method ") && t.contains("serializeNulls()Z")) {
                serializeNullsHeader = t;
                break;
            }
        }
        assertNotNull(serializeNullsHeader, "Could not locate serializeNulls()Z in Gson.smali");
        String afterReplace = SnippetInjector.replaceMethodWithJava(
                afterInject, serializeNullsHeader, "return true;");

        PatchManager pm = new PatchManager();
        pm.record(targetClass, "toJson(Ljava/lang/Object;)Ljava/lang/String;", "Inject Java",
                insertLine, originalSmali, afterInject);
        pm.record(targetClass, "serializeNulls()Z", "Replace Method",
                1, afterInject, afterReplace);

        String effective = pm.computeEffectiveSmali(targetClass, originalSmali);
        assertNotNull(effective);
        assertTrue(effective.contains("ApkSpyMultiDex"));

        for (var entry : pm.activeClassSmaliMap().entrySet()) {
            Path written = SmaliPatcher.applyClassSmali(ws.apktoolDir(), entry.getKey(), entry.getValue());
            assertEquals(smaliFile.toRealPath(), written.toRealPath(),
                    "Patched smali must be written back to smali_classes2, not smali/");
        }

        // Fast DEX-only (-r) rebuild & sign
        Path outApk = temp.resolve("patched-multidex.apk");
        SigningConfig cfg = new SigningConfig(
                SigningConfig.defaultDebugKeystore(), "android", "debug", "android",
                outApk, true, true, true, true, null, false, false, true);
        Path signed = facade.sign(ws, cfg);
        assertTrue(Files.isRegularFile(signed));

        try (var zip = new ZipFile(signed.toFile())) {
            assertNotNull(zip.getEntry("classes.dex"), "Rebuilt APK missing classes.dex");
            assertNotNull(zip.getEntry("classes2.dex"), "Rebuilt APK missing classes2.dex");
        }

        // Re-decode the rebuilt APK and verify classes2.dex has both patches
        Path verifyDir = temp.resolve("verify");
        facade.decode(signed, verifyDir, true);
        Path verifiedSmali = SmaliPatcher.resolveClassSmali(verifyDir, targetClass);
        assertTrue(verifiedSmali.toString().replace('\\', '/').contains("/smali_classes2/"));
        String verifiedText = Files.readString(verifiedSmali);
        assertTrue(verifiedText.contains("ApkSpyMultiDex"), "Injected Java missing in classes2.dex");
        assertTrue(verifiedText.contains("serializeNulls()Z"), "serializeNulls()Z missing in classes2.dex");
    }
}

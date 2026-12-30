package dev.apkjadx.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ApkDiffTest {
    @TempDir Path temp;

    @Test
    void comparesTwoApksAndDetectsModifiedMethodAndManifestChanges() throws Exception {
        Path v1 = Path.of("sample/build/sample.apk");
        if (!Files.exists(v1)) v1 = Path.of("../sample/build/sample.apk");
        Assumptions.assumeTrue(Files.isRegularFile(v1), "Run sample/build.ps1 first");

        // Build v2 by patching MainActivity and enabling debuggable in AndroidManifest.xml
        Path root = temp.resolve("ws");
        Files.createDirectories(root);
        Workspace ws = new Workspace(root, root.resolve("apktool"), root.resolve("jadx"));
        ApktoolFacade facade = new ApktoolFacade();
        facade.decode(Files.copy(v1, root.resolve("input.apk")), ws.apktoolDir(), false);

        String target = "dev.apkjadx.sample.MainActivity";
        Path smaliFile = SmaliPatcher.resolveClassSmali(ws.apktoolDir(), target);
        String original = Files.readString(smaliFile).replace("\r\n", "\n");
        String patched = SnippetInjector.replaceMethodWithJava(
                original, ".method public message()Ljava/lang/String;", "return \"V2 Patched\";");
        SmaliPatcher.applyClassSmali(ws.apktoolDir(), target, patched);

        SigningConfig cfg = new SigningConfig(
                SigningConfig.defaultDebugKeystore(), "android", "debug", "android",
                temp.resolve("v2.apk"), true, true, true, true, null, true, false, false);
        Path v2 = facade.sign(ws, cfg);

        ApkDiff.Result diff = ApkDiff.compare(v1, v2);
        assertTrue(diff.manifest().changed(), "Expected AndroidManifest.xml diff (debuggable=true)");
        assertTrue(diff.manifest().v2Xml().contains("android:debuggable=\"true\""));

        var mainDiff = diff.classes().stream()
                .filter(c -> c.className().equals(target))
                .findFirst().orElseThrow(() -> new AssertionError("Expected MainActivity in diff"));
        assertEquals(ApkDiff.Kind.MODIFIED, mainDiff.kind());
        assertFalse(mainDiff.cosmeticOnly());
        assertTrue(mainDiff.methods().stream()
                .anyMatch(m -> m.kind() == ApkDiff.Kind.MODIFIED && m.methodId().equals("message()Ljava/lang/String;")));

        // Verify cosmetic-only detection (.line change only)
        String s1 = ".method public foo()V\n    .line 10\n    return-void\n.end method";
        String s2 = ".method public foo()V\n    .line 99\n    return-void\n.end method";
        var cosmetic = new ApkDiff.MethodDiff(ApkDiff.Kind.MODIFIED, "foo()V", s1, s2);
        assertTrue(cosmetic.cosmeticOnly());

        String json = ApkDiff.toJson(diff);
        assertTrue(json.contains("\"functionalClasses\""));
        String html = ApkDiff.toHtml(diff);
        assertTrue(html.contains("ApkSpy Semantic APK Diff"));
    }
}

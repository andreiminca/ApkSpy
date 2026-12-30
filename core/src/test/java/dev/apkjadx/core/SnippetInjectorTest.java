package dev.apkjadx.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SnippetInjectorTest {
    @Test
    void compilesAndSplicesJavaSnippetWithRegisterRelocation() throws Exception {
        var snippet = SnippetInjector.compileSnippet("android.util.Log.i(\"ApkSpy\", \"HIT_TEST\");");
        assertTrue(snippet.localsNeeded() >= 2, "Expected >=2 locals for Log.i");
        assertFalse(snippet.instructions().isEmpty());

        String targetClass = """
                .class public Lc2/b;
                .super Ljava/lang/Object;

                .method public final a()V
                    .locals 3
                    const/4 v0, 0x1
                    return-void
                .end method""";

        // Insert right after `const/4 v0, 0x1` (line index 5)
        String patched = SnippetInjector.spliceIntoClass(targetClass, 5, snippet);
        assertTrue(patched.contains(".locals " + (3 + snippet.localsNeeded())), "Expected bumped .locals");
        assertTrue(patched.contains("const-string v3, \"ApkSpy\"") || patched.contains("v3"), "Expected v0 shifted to v3");
        assertTrue(patched.contains("HIT_TEST"));
    }

    @Test
    void editsStringAndNumericConstants() {
        String strLine = "    const-string v1, \"https://old.example.com\"";
        assertEquals("https://old.example.com", SmaliPatcher.extractConstant(strLine));
        assertEquals("    const-string v1, \"https://new.local\"", SmaliPatcher.editConstant(strLine, "https://new.local"));

        String numLine = "    const/4 v0, 0x1";
        assertEquals("0x1", SmaliPatcher.extractConstant(numLine));
        assertEquals("    const/4 v0, 0x0", SmaliPatcher.editConstant(numLine, "0x0"));
    }

    @Test
    void parsesMethodContextAndCompilesParameterAwareSnippet() throws Exception {
        var ctx = SnippetInjector.parseMethodHeader(".method public final check(ILjava/lang/String;J)Z");
        assertEquals(4, ctx.params().size());
        assertEquals("p0", ctx.params().get(0).reg());
        assertEquals("Object", ctx.params().get(0).javaType());
        assertEquals("p1", ctx.params().get(1).reg());
        assertEquals("int", ctx.params().get(1).javaType());
        assertEquals("p2", ctx.params().get(2).reg());
        assertEquals("String", ctx.params().get(2).javaType());

        var snip = SnippetInjector.compileContextSnippet("android.util.Log.i(\"ApkSpy\", p1 + \":\" + p2);", ctx);
        assertFalse(snip.instructions().isEmpty());
        assertTrue(snip.instructions().stream().anyMatch(l -> l.contains("p1") || l.contains("p2")),
                "Expected snippet to reference p1/p2 directly: " + snip.instructions());
    }

    @Test
    void replacesEntireMethodBodyWithCleanJava() throws Exception {
        String smali = """
                .class public Lc2/b;
                .super Ljava/lang/Object;

                .method public final isLicenseValid(ILjava/lang/String;)Z
                    .locals 1
                    const/4 v0, 0x0
                    return v0
                .end method""";
        String replaced = SnippetInjector.replaceMethodWithJava(
                smali,
                ".method public final isLicenseValid(ILjava/lang/String;)Z",
                "android.util.Log.i(\"ApkSpy\", \"bypassed \" + p1 + \":\" + p2);\nreturn true;");
        assertTrue(replaced.contains(".method public final isLicenseValid(ILjava/lang/String;)Z"));
        assertTrue(replaced.contains("bypassed "));
        assertTrue(replaced.contains("0x1") && replaced.contains("return "), "Expected return true in Smali:\n" + replaced);
        assertFalse(replaced.contains("_target"));
    }
}

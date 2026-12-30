package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class JavaSmaliValidationTest {
    @Test
    void preservesTryCatchHandlersAndInsertsMissingLocals() throws Exception {
        String smali = """
                .class public Lpkg/TryDemo;
                .super Ljava/lang/Object;

                .method public run(Ljava/lang/String;)I
                    .locals 1
                    :try_start_0
                    const/4 v0, 0x1
                    :try_end_0
                    .catch Ljava/lang/Exception; {:try_start_0 .. :try_end_0} :catch_0
                    return v0
                    :catch_0
                    const/4 v0, 0x0
                    return v0
                .end method
                """;
        var ctx = SnippetInjector.parseMethodHeader(".method public run(Ljava/lang/String;)I");
        var compiled = SnippetInjector.compileContextSnippet("android.util.Log.i(\"Try\", \"p1=\" + p1);", ctx);
        String patched = SnippetInjector.spliceIntoClass(smali, 5, compiled);
        assertTrue(patched.contains(".catch Ljava/lang/Exception; {:try_start_0 .. :try_end_0} :catch_0"));
        assertTrue(patched.contains("Log;->i"));
    }

    @Test
    void rejectsInlineSpliceWhenRegisterBudgetExceedsV15() {
        String bigLocals = """
                .class public Lpkg/Big;
                .method public big()V
                    .locals 15
                    return-void
                .end method
                """;
        var snippet = new SnippetInjector.CompiledSnippet(2, List.of("    const/4 v1, 0x1"));
        IOException ex = assertThrows(IOException.class, () ->
                SnippetInjector.spliceIntoClass(bigLocals, 2, snippet));
        assertTrue(ex.getMessage().contains("Register budget exceeded"));
    }

    @Test
    void handlesWideRegistersCrlfAndRejectsRegistersDirectiveAtomically() throws Exception {
        var wideCtx = SnippetInjector.parseMethodHeader(".method public calc(JDJ)V");
        assertEquals(4, wideCtx.params().size());
        assertEquals("p0", wideCtx.params().get(0).reg());
        assertEquals("long", wideCtx.params().get(1).javaType());
        assertEquals("p1", wideCtx.params().get(1).reg());
        assertEquals("double", wideCtx.params().get(2).javaType());
        assertEquals("p3", wideCtx.params().get(2).reg());
        assertEquals("long", wideCtx.params().get(3).javaType());
        assertEquals("p5", wideCtx.params().get(3).reg());

        String crlfSmali = ".class public Lpkg/Crlf;\r\n.method public a()V\r\n    .locals 2\r\n    return-void\r\n.end method\r\n";
        var snippet = new SnippetInjector.CompiledSnippet(2, List.of("    const/4 v0, 0x1"));
        String patched = SnippetInjector.spliceIntoClass(crlfSmali, 2, snippet);
        assertTrue(patched.contains(".locals 4"));
        assertFalse(patched.contains(".locals 2\n    .locals"));

        String regDirective = ".class public Lpkg/Reg;\n.method public a()V\n    .registers 4\n    return-void\n.end method\n";
        IOException ex = assertThrows(IOException.class, () ->
                SnippetInjector.spliceIntoClass(regDirective, 2, snippet));
        assertTrue(ex.getMessage().contains(".registers"));
    }
}

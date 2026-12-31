package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SmaliRegisterAnalyzerTest {
    @Test
    void distinguishesRegisterWritesFromReadsAndExpandsInlineExpr() throws Exception {
        String smali = """
                .class public Lpkg/Demo;
                .super Ljava/lang/Object;

                .method public test(I)I
                    .locals 2
                    const/4 v0, 0x1
                    add-int v1, v0, p1
                    EXPR android.util.Log.i("Expr", "p1=" + p1);
                    return v1
                .end method
                """;
        var v0Access = SmaliRegisterAnalyzer.analyzeRegister(smali, "v0");
        assertEquals(2, v0Access.size());
        assertTrue(v0Access.get(0).write());
        assertFalse(v0Access.get(1).write());

        String expanded = SmaliRegisterAnalyzer.expandInlineExpr(smali, null);
        assertFalse(expanded.contains("\n    EXPR "));
        assertTrue(expanded.contains("Log;->i"));
        assertTrue(expanded.contains("# EXPR android.util.Log.i"));
    }
}

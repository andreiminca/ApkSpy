package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SmaliDeobfuscatorTest {
    @Test
    void removesDeadNopsAndFallthroughGotos() {
        String obf = """
                .method public a()V
                    .locals 0
                    nop
                    goto :next

                    :next
                    return-void
                .end method
                """;
        var res = SmaliDeobfuscator.simplify(obf);
        assertEquals(1, res.removedNops());
        assertEquals(1, res.removedDeadGotos());
        assertFalse(res.smali().contains("\n    nop\n"));
        assertFalse(res.smali().contains("goto :next"));
    }
}

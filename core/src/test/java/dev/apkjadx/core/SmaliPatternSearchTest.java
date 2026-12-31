package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SmaliPatternSearchTest {
    @TempDir Path temp;

    @Test
    void findsNumericConstantsCallSitesAndOpcodeRegexAcrossMultiDex() throws Exception {
        Path d2 = Files.createDirectories(temp.resolve("smali_classes2/com/demo"));
        Files.writeString(d2.resolve("Crypto.smali"), """
                .class public Lcom/demo/Crypto;
                .super Ljava/lang/Object;

                .method public static check()I
                    .locals 2
                    const/16 v0, 0x1337
                    invoke-static {}, Ljavax/crypto/Cipher;->getInstance()Ljavax/crypto/Cipher;
                    return v0
                .end method
                """);

        var num = SmaliPatternSearch.search(temp, SmaliPatternSearch.Mode.NUMERIC_CONSTANT, "0x1337", 50);
        assertEquals(1, num.size());
        assertEquals("com.demo.Crypto", num.get(0).className());
        assertEquals("check()I", num.get(0).methodId());

        var calls = SmaliPatternSearch.search(temp, SmaliPatternSearch.Mode.CALL_SITE, "Cipher;->getInstance", 50);
        assertEquals(1, calls.size());

        var regex = SmaliPatternSearch.search(temp, SmaliPatternSearch.Mode.OPCODE_REGEX, "const/16.*0x1337", 50);
        assertEquals(1, regex.size());
    }
}

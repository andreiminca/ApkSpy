package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PhantomJarBuilderTest {
    @TempDir Path temp;

    @Test
    void generatesPhantomJarAndCompilesSnippetReferencingObfuscatedAppClass() throws Exception {
        Path apktoolDir = Files.createDirectories(temp.resolve("apktool/smali/a/b"));
        Files.writeString(apktoolDir.resolve("c.smali"), """
                .class public La/b/c;
                .super Ljava/lang/Object;

                .field public static token:Ljava/lang/String;

                .method public static getSecret(I)Ljava/lang/String;
                    .locals 1
                    const-string v0, "secret"
                    return-object v0
                .end method
                """);

        Path phantomJar = temp.resolve("phantom.jar");
        int count = PhantomJarBuilder.build(temp.resolve("apktool"), phantomJar);
        assertEquals(1, count);
        assertTrue(Files.isRegularFile(phantomJar));

        var snippet = SnippetInjector.compileContextSnippet(
                "String s = a.b.c.getSecret(42) + a.b.c.token; android.util.Log.i(\"Phantom\", s);",
                new SnippetInjector.MethodContext("", java.util.List.of()),
                phantomJar);
        assertTrue(snippet.instructions().stream().anyMatch(l -> l.contains("La/b/c;->getSecret(I)Ljava/lang/String;")));
        assertTrue(snippet.instructions().stream().anyMatch(l -> l.contains("La/b/c;->token:Ljava/lang/String;")));
    }
}

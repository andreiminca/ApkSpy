package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class SmaliPatcherTest {
    @Test
    void invertBranchNopAndForceReturn() {
        assertEquals("    if-eqz v2, :cond_3a", SmaliPatcher.invertBranch("    if-nez v2, :cond_3a"));
        assertEquals("    if-nez v0, :lbl", SmaliPatcher.invertBranch("    if-eqz v0, :lbl"));
        assertEquals("    if-ge v0, v1, :lbl", SmaliPatcher.invertBranch("    if-lt v0, v1, :lbl"));
        assertNull(SmaliPatcher.invertBranch("    invoke-virtual {v0}, La;->b()V"));

        assertEquals("    nop", SmaliPatcher.nopLine("    invoke-virtual {v0}, La;->b()V"));
        assertNull(SmaliPatcher.nopLine("    .line 56"));

        String method = """
                .method public final isValid()Z
                    .locals 0
                    const/4 v0, 0x0
                    return v0
                .end method""";
        String patched = SmaliPatcher.forceMethodReturn(method, SmaliPatcher.ReturnKind.TRUE);
        assertNotNull(patched);
        assertTrue(patched.contains(".locals 1"));
        assertTrue(patched.contains("const/4 v0, 0x1"));
        assertTrue(patched.contains("return v0"));
    }

    @Test
    void appliesSmaliDirectlyToWorkspace(@TempDir Path tmp) throws Exception {
        Path smaliDir = Files.createDirectories(tmp.resolve("smali_classes2/c2"));
        Path target = smaliDir.resolve("b.smali");
        Files.writeString(target, ".class public Lc2/b;\n");
        Path written = SmaliPatcher.applyClassSmali(tmp, "c2.b", ".class public Lc2/b;\n# patched\n");
        assertEquals(target.toRealPath(), written.toRealPath());
        assertTrue(Files.readString(target).contains("# patched"));
    }
}

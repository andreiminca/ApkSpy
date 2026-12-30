package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class PatchManagerTest {
    @Test
    void recordsTogglesRevertsDiffsAndExportsImportsJson(@TempDir Path tmp) throws Exception {
        var pm = new PatchManager();
        String orig = """
                .method public a()V
                    .locals 2
                    const-string v0, "OLD_CONST"
                    const/4 v1, 0x1
                    return-void
                .end method""";

        // Patch 1: Edit Const on line 2 (0-based)
        String afterConst = orig.replace("\"OLD_CONST\"", "\"NEW_CONST\"");
        var p1 = pm.record("c2.b", "a()V", "Edit Const", 3, orig, afterConst);

        // Patch 2: Inject Java Snippet after `const/4 v1, 0x1` (0-based line 3)
        var snip = SnippetInjector.compileSnippet("android.util.Log.i(\"ApkSpy\", \"TWO_PATCHES\");");
        String afterBoth = SnippetInjector.spliceIntoClass(afterConst, 3, snip);
        var p2 = pm.record("c2.b", "a()V", "Inject Java", 4, afterConst, afterBoth);

        String combined = pm.computeEffectiveSmali("c2.b", orig);
        assertNotNull(combined);
        assertTrue(combined.contains("\"NEW_CONST\""));
        assertTrue(combined.contains("TWO_PATCHES"));

        // Revert ONLY Patch 1 (Edit Const) -> Patch 2 (Inject Java) must remain intact on top of OLD_CONST!
        assertTrue(pm.revert(p1.id()));
        String onlyP2 = pm.computeEffectiveSmali("c2.b", orig);
        assertNotNull(onlyP2);
        assertTrue(onlyP2.contains("\"OLD_CONST\""), "Original constant should be restored");
        assertTrue(onlyP2.contains("TWO_PATCHES"), "Injected Java snippet should still be active");

        // Export & Import JSON into a fresh PatchManager
        Path json = tmp.resolve("patches.json");
        pm.exportJson(json);
        var pm2 = new PatchManager();
        var imported = pm2.importJson(json);
        assertEquals(1, imported.size());
        assertEquals("Inject Java", imported.get(0).kind());
        String reapplied = pm2.computeEffectiveSmali("c2.b", orig);
        assertNotNull(reapplied);
        assertTrue(reapplied.contains("TWO_PATCHES"));

        // Toggle off -> null effective Smali
        assertFalse(pm2.toggle(imported.get(0).id()));
        assertNull(pm2.computeEffectiveSmali("c2.b", orig));
    }
}

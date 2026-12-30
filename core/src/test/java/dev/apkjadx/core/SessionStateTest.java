package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SessionStateTest {
    @TempDir Path temp;

    @Test
    void savesAndRestoresPatchesBreakpointsInspectorFiltersAndOpenTabs() throws Exception {
        String base = """
                .class public Lpkg/Demo;
                .method public test()Z
                    .locals 1
                    const/4 v0, 0x0
                    return v0
                .end method
                """;
        String patched = base.replace("const/4 v0, 0x0", "const/4 v0, 0x1");

        PatchManager pm = new PatchManager();
        pm.record("pkg.Demo", "test()Z", "Edit Const", 4, base, patched);

        SessionState state = new SessionState();
        state.setPatchesJson(pm.toJson());
        state.setBreakpoints(List.of(new SessionState.BreakpointEntry("pkg.Demo", "test()Z", 12L)));
        state.setInspectorCategory("URLs");
        state.setInspectorFilter("https://api");
        state.setOpenTabs(List.of("pkg.Demo", "pkg.Other"));
        state.setActiveTab("pkg.Demo");

        Path apk = temp.resolve("app.apk");
        Path sessionFile = SessionState.sessionFileForApk(apk);
        state.save(sessionFile);

        SessionState loaded = SessionState.load(sessionFile);
        assertEquals("URLs", loaded.getInspectorCategory());
        assertEquals("https://api", loaded.getInspectorFilter());
        assertEquals(List.of("pkg.Demo", "pkg.Other"), loaded.getOpenTabs());
        assertEquals("pkg.Demo", loaded.getActiveTab());
        assertEquals(1, loaded.getBreakpoints().size());
        assertEquals("pkg.Demo", loaded.getBreakpoints().get(0).cls());
        assertEquals(12L, loaded.getBreakpoints().get(0).codeOffset());

        PatchManager restoredPm = new PatchManager();
        int count = restoredPm.importJsonString(loaded.getPatchesJson());
        assertEquals(1, count);
        String effective = restoredPm.computeEffectiveSmali("pkg.Demo", base);
        assertNotNull(effective);
        assertTrue(effective.contains("const/4 v0, 0x1"));

        // Save second state (creates .bak of first), corrupt primary, verify recovery from .bak
        state.setInspectorFilter("recovered");
        state.save(sessionFile);
        java.nio.file.Files.writeString(sessionFile, "CORRUPTED{{{");
        SessionState recovered = SessionState.load(sessionFile);
        assertEquals("https://api", recovered.getInspectorFilter());
    }
}

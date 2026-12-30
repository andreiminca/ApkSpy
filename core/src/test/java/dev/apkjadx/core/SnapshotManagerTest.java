package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SnapshotManagerTest {
    @TempDir Path temp;

    @Test
    void createsRestoresAndVerifiesSha256IntegrityOfSnapshots() throws Exception {
        Path apk = temp.resolve("demo.apk");
        SnapshotManager mgr = new SnapshotManager(apk);

        SessionState state = new SessionState();
        state.setInspectorCategory("Crypto / SSL");
        state.setOpenTabs(List.of("com.demo.Main"));

        var meta = mgr.createSnapshot("before-bypass", state);
        assertEquals(List.of("before-bypass"), mgr.listSnapshots());

        SessionState restored = mgr.restoreSnapshot("before-bypass");
        assertEquals("Crypto / SSL", restored.getInspectorCategory());
        assertEquals(List.of("com.demo.Main"), restored.getOpenTabs());

        // Tamper snapshot file -> SHA-256 check must fail
        Files.writeString(meta.file(), "{\"inspectorCategory\":\"Tampered\"}");
        assertThrows(IOException.class, () -> mgr.restoreSnapshot("before-bypass"));
    }
}

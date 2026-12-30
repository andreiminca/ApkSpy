package dev.apkjadx.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class EmulatorManagerTest {
    @Test
    void listsRealLocalAvdsAndParsesSnapshots() throws Exception {
        String sampleOut = """
                List of snapshots:
                ID    TAG                 SIZE         DATE                    VM CLOCK
                1     default_boot        512M         2026-12-30 10:00:00     00:01:23.456
                2     clean_state         420M         2026-12-30 11:00:00     00:02:10.000
                OK
                """;
        List<String> snaps = EmulatorManager.parseSnapshots(sampleOut);
        assertEquals(List.of("default_boot", "clean_state"), snaps);

        Assumptions.assumeTrue(Files.isRegularFile(EmulatorManager.emulatorExe()), "No local Android emulator installed");
        List<EmulatorManager.AvdInfo> avds = EmulatorManager.listAvds();
        assertNotNull(avds);
        for (EmulatorManager.AvdInfo avd : avds) {
            assertFalse(avd.name().isBlank(), "AVD name must not be blank");
        }
    }
}

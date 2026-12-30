package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnvironmentDiagnosticsTest {
    @Test
    void inspectsLocalEnvironmentWithoutThrowingOrModifyingSystem() {
        var r = EnvironmentDiagnostics.inspect();
        assertNotNull(r.javaVersion());
        assertFalse(r.javaVersion().isBlank());
        assertTrue(r.canDecompileAndInspect());
        assertFalse(r.guidance().isEmpty());
    }
}

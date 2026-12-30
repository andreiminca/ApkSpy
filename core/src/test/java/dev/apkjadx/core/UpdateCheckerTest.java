package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UpdateCheckerTest {
    @Test
    void comparesSemverAndRespectsPrereleaseChannel() {
        assertTrue(UpdateChecker.compareVersions("v1.1.0", "v1.0.0") > 0);
        assertTrue(UpdateChecker.compareVersions("v1.1.0", "v1.1.0-rc1") > 0);
        assertTrue(UpdateChecker.compareVersions("1.10.0", "1.9.0") > 0);
        assertEquals(0, UpdateChecker.compareVersions("v1.1.0", "1.1.0"));
        assertEquals(0, UpdateChecker.compareVersions("1.1.0-rc1", "v1.1.0-rc1"));

        var malformed = UpdateChecker.parseReleasesJson("not-json", "v1.1.0-rc1", true);
        assertFalse(malformed.updateAvailable());

        String mockJson = """
                [
                  {"tag_name": "v1.2.0-rc1", "prerelease": true, "html_url": "https://github.com/andreiminca/ApkSpy/releases/tag/v1.2.0-rc1"},
                  {"tag_name": "v1.1.0", "prerelease": false, "html_url": "https://github.com/andreiminca/ApkSpy/releases/tag/v1.1.0"}
                ]
                """;
        var stableOnly = UpdateChecker.parseReleasesJson(mockJson, "v1.1.0-rc1", false);
        assertTrue(stableOnly.updateAvailable());
        assertEquals("v1.1.0", stableOnly.latestTag());

        var withPre = UpdateChecker.parseReleasesJson(mockJson, "v1.1.0-rc1", true);
        assertTrue(withPre.updateAvailable());
        assertEquals("v1.2.0-rc1", withPre.latestTag());
    }
}

package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ManifestRiskAnalyzerTest {
    @Test
    void detectsDebuggableCleartextExportedComponentAndDangerousPermission() {
        String xml = """
                <manifest package="com.demo">
                    <uses-permission android:name="android.permission.READ_SMS"/>
                    <application android:debuggable="true" android:allowBackup="true" android:usesCleartextTraffic="true">
                        <activity android:name=".SecretActivity" android:exported="true"/>
                        <service android:name=".ProtectedSvc" android:exported="true" android:permission="com.demo.PERM"/>
                    </application>
                </manifest>
                """;
        var findings = ManifestRiskAnalyzer.analyze(xml);
        assertEquals(5, findings.size());
        assertEquals(ManifestRiskAnalyzer.Severity.CRITICAL, findings.get(0).severity());
        assertTrue(findings.stream().anyMatch(f -> f.detail().contains(".SecretActivity")));
        assertFalse(findings.stream().anyMatch(f -> f.detail().contains(".ProtectedSvc")));
    }
}

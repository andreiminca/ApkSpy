package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ManifestRiskAnalyzerTest {
    @Test
    void detectsDebuggableCleartextExportedComponentAndFormatsJsonAndSarif() {
        String xml = """
                <manifest package="com.demo">
                    <uses-sdk android:targetSdkVersion="27"/>
                    <uses-permission android:name="android.permission.READ_SMS"/>
                    <application android:debuggable="true" android:allowBackup="true">
                        <activity android:name=".MainActivity">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN"/>
                                <category android:name="android.intent.category.LAUNCHER"/>
                            </intent-filter>
                        </activity>
                        <activity android:name=".SecretActivity" android:exported="true"/>
                        <service android:name=".ProtectedSvc" android:exported="true" android:permission="com.demo.PERM"/>
                    </application>
                </manifest>
                """;
        var findings = ManifestRiskAnalyzer.analyze(xml);
        assertEquals(5, findings.size());
        assertEquals(ManifestRiskAnalyzer.Severity.CRITICAL, findings.get(0).severity());
        assertEquals(ManifestRiskAnalyzer.Confidence.CONFIRMED, findings.get(0).confidence());
        assertTrue(findings.stream().anyMatch(f -> f.ruleId().equals("MASVS-MANIFEST-CLEARTEXT-DEFAULT")));
        assertTrue(findings.stream().anyMatch(f -> f.affectedComponent().equals(".SecretActivity")));
        assertFalse(findings.stream().anyMatch(f -> f.affectedComponent().equals(".MainActivity")));
        assertFalse(findings.stream().anyMatch(f -> f.affectedComponent().equals(".ProtectedSvc")));

        // Sensitive permission is INFO / MANUAL_VERIFICATION, not HIGH/CRITICAL
        var permFinding = findings.stream().filter(f -> f.ruleId().equals("MASVS-MANIFEST-PERM")).findFirst().orElseThrow();
        assertEquals(ManifestRiskAnalyzer.Severity.INFO, permFinding.severity());
        assertEquals(ManifestRiskAnalyzer.Confidence.MANUAL_VERIFICATION, permFinding.confidence());

        String json = ManifestRiskAnalyzer.toJson(xml);
        assertTrue(json.contains("\"ruleId\": \"MASVS-MANIFEST-DEBUG\""));
        String sarif = ManifestRiskAnalyzer.toSarif(xml);
        assertTrue(sarif.contains("\"version\": \"2.1.0\""));
        assertTrue(sarif.contains("\"uri\": \"AndroidManifest.xml\""));
    }
}

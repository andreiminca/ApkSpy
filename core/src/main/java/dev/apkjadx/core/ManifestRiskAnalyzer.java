package dev.apkjadx.core;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Analyzes AndroidManifest.xml against OWASP MASVS security checks and permission risks. */
public final class ManifestRiskAnalyzer {
    public enum Severity { CRITICAL, HIGH, MEDIUM, LOW }

    public record RiskFinding(Severity severity, String masvsId, String title, String detail) {}

    private static final Map<String, String> DANGEROUS_PERMS = Map.ofEntries(
            Map.entry("android.permission.READ_SMS", "Read SMS / OTP interception risk"),
            Map.entry("android.permission.RECEIVE_SMS", "Receive SMS / OTP interception risk"),
            Map.entry("android.permission.READ_CONTACTS", "Access user contacts"),
            Map.entry("android.permission.ACCESS_FINE_LOCATION", "Precise GPS location tracking"),
            Map.entry("android.permission.RECORD_AUDIO", "Microphone recording"),
            Map.entry("android.permission.CAMERA", "Camera capture"),
            Map.entry("android.permission.WRITE_EXTERNAL_STORAGE", "Shared external storage write"),
            Map.entry("android.permission.REQUEST_INSTALL_PACKAGES", "Arbitrary APK install capability"),
            Map.entry("android.permission.SYSTEM_ALERT_WINDOW", "Screen overlay / tapjacking risk")
    );

    private static final Pattern COMP_PAT = Pattern.compile("<(activity|service|receiver|provider)\\b([^>]*)>(.*?)</\\1>|<((?:activity|service|receiver|provider))\\b([^>]*)/>", Pattern.DOTALL);
    private static final Pattern PERM_PAT = Pattern.compile("<uses-permission\\b[^>]*android:name=\"([^\"]+)\"");
    private static final Pattern NAME_ATTR = Pattern.compile("android:name=\"([^\"]+)\"");
    private static final Pattern EXPORTED_ATTR = Pattern.compile("android:exported=\"([^\"]+)\"");
    private static final Pattern PERM_ATTR = Pattern.compile("android:permission=\"([^\"]+)\"");

    private ManifestRiskAnalyzer() {}

    public static List<RiskFinding> analyze(String manifestXml) {
        if (manifestXml == null || manifestXml.isBlank()) return List.of();
        List<RiskFinding> findings = new ArrayList<>();

        if (manifestXml.contains("android:debuggable=\"true\"")) {
            findings.add(new RiskFinding(Severity.CRITICAL, "MASVS-RESILIENCE-1",
                    "Application is Debuggable", "android:debuggable=\"true\" allows JDWP debugger attachment and memory inspection."));
        }
        if (manifestXml.contains("android:allowBackup=\"true\"")) {
            findings.add(new RiskFinding(Severity.HIGH, "MASVS-STORAGE-1",
                    "Backup Enabled (allowBackup=true)", "App private data may be extracted via adb backup or cloud backup."));
        }
        if (manifestXml.contains("android:usesCleartextTraffic=\"true\"")) {
            findings.add(new RiskFinding(Severity.HIGH, "MASVS-NETWORK-1",
                    "Cleartext HTTP Traffic Permitted", "android:usesCleartextTraffic=\"true\" exposes unencrypted HTTP traffic to MITM."));
        }

        Matcher m = COMP_PAT.matcher(manifestXml);
        while (m.find()) {
            String type = m.group(1) != null ? m.group(1) : m.group(4);
            String attrs = m.group(2) != null ? m.group(2) : m.group(5);
            String body = m.group(3) != null ? m.group(3) : "";
            Matcher nm = NAME_ATTR.matcher(attrs);
            if (!nm.find()) continue;
            String name = nm.group(1);
            Matcher ex = EXPORTED_ATTR.matcher(attrs);
            boolean exported = ex.find() ? "true".equalsIgnoreCase(ex.group(1)) : body.contains("<intent-filter");
            if (exported && !PERM_ATTR.matcher(attrs).find()) {
                findings.add(new RiskFinding(Severity.MEDIUM, "MASVS-PLATFORM-1",
                        "Unprotected Exported " + type, name + " is exported without android:permission."));
            }
        }

        Matcher pm = PERM_PAT.matcher(manifestXml);
        while (pm.find()) {
            String perm = pm.group(1);
            String reason = DANGEROUS_PERMS.get(perm);
            if (reason != null) {
                findings.add(new RiskFinding(Severity.LOW, "MASVS-PLATFORM-1",
                        "Sensitive Permission: " + perm.substring(perm.lastIndexOf('.') + 1), reason));
            }
        }

        findings.sort(Comparator.comparing(RiskFinding::severity).thenComparing(RiskFinding::masvsId));
        return findings;
    }

    public static String formatReport(String manifestXml) {
        List<RiskFinding> list = analyze(manifestXml);
        if (list.isEmpty()) return "No high-risk Manifest flags or unprotected exported components detected.";
        var sb = new StringBuilder("=== OWASP MASVS MANIFEST RISK SUMMARY (" + list.size() + " findings) ===\n");
        for (RiskFinding f : list) {
            sb.append(String.format("  [%-8s] [%s] %s — %s%n", f.severity(), f.masvsId(), f.title(), f.detail()));
        }
        return sb.toString();
    }
}

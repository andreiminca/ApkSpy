package dev.apkjadx.core;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Analyzes AndroidManifest.xml against OWASP MASVS/MASTG security checks.
 * Note: Static manifest analysis highlights potential configuration risks and is not a full MASVS certification.
 */
public final class ManifestRiskAnalyzer {
    public enum Severity { CRITICAL, HIGH, MEDIUM, INFO }
    public enum Confidence { CONFIRMED, POTENTIAL, MANUAL_VERIFICATION }

    public record RiskFinding(
            String ruleId,
            Severity severity,
            Confidence confidence,
            String masvsId,
            String title,
            String affectedComponent,
            String detail,
            String remediation
    ) {}

    private static final Map<String, String> SENSITIVE_PERMS = Map.ofEntries(
            Map.entry("android.permission.READ_SMS", "Read SMS / OTP interception surface"),
            Map.entry("android.permission.RECEIVE_SMS", "Receive SMS / OTP interception surface"),
            Map.entry("android.permission.READ_CONTACTS", "Access user contacts"),
            Map.entry("android.permission.ACCESS_FINE_LOCATION", "Precise GPS location tracking"),
            Map.entry("android.permission.RECORD_AUDIO", "Microphone recording"),
            Map.entry("android.permission.CAMERA", "Camera capture"),
            Map.entry("android.permission.WRITE_EXTERNAL_STORAGE", "Shared external storage write"),
            Map.entry("android.permission.REQUEST_INSTALL_PACKAGES", "Arbitrary APK install capability"),
            Map.entry("android.permission.SYSTEM_ALERT_WINDOW", "Screen overlay / tapjacking surface")
    );

    private static final Pattern COMP_PAT = Pattern.compile("<(activity|service|receiver|provider)\\b([^>]*)>(.*?)</\\1>|<((?:activity|service|receiver|provider))\\b([^>]*)/>", Pattern.DOTALL);
    private static final Pattern PERM_PAT = Pattern.compile("<uses-permission\\b[^>]*android:name=\"([^\"]+)\"");
    private static final Pattern NAME_ATTR = Pattern.compile("android:name=\"([^\"]+)\"");
    private static final Pattern EXPORTED_ATTR = Pattern.compile("android:exported=\"([^\"]+)\"");
    private static final Pattern PERM_ATTR = Pattern.compile("android:permission=\"([^\"]+)\"");
    private static final Pattern TARGET_SDK_PAT = Pattern.compile("android:targetSdkVersion=\"(\\d+)\"");

    private ManifestRiskAnalyzer() {}

    public static List<RiskFinding> analyze(String manifestXml) {
        if (manifestXml == null || manifestXml.isBlank()) return List.of();
        List<RiskFinding> findings = new ArrayList<>();

        int targetSdk = -1;
        Matcher sdkM = TARGET_SDK_PAT.matcher(manifestXml);
        if (sdkM.find()) targetSdk = Integer.parseInt(sdkM.group(1));

        if (manifestXml.contains("android:debuggable=\"true\"")) {
            findings.add(new RiskFinding(
                    "MASVS-MANIFEST-DEBUG", Severity.CRITICAL, Confidence.CONFIRMED, "MASVS-RESILIENCE-1",
                    "Application is Debuggable", "<application>",
                    "android:debuggable=\"true\" allows JDWP debugger attachment and memory inspection.",
                    "Remove android:debuggable=\"true\" from release builds."));
        }
        if (manifestXml.contains("android:allowBackup=\"true\"")) {
            findings.add(new RiskFinding(
                    "MASVS-MANIFEST-BACKUP", Severity.HIGH, Confidence.POTENTIAL, "MASVS-STORAGE-1",
                    "Backup Enabled (allowBackup=true)", "<application>",
                    "App private data may be extracted via adb backup or cloud backup unless backup rules restrict sensitive files.",
                    "Set android:allowBackup=\"false\" or define strict dataExtractionRules."));
        }
        if (manifestXml.contains("android:usesCleartextTraffic=\"true\"")) {
            findings.add(new RiskFinding(
                    "MASVS-MANIFEST-CLEARTEXT", Severity.HIGH, Confidence.CONFIRMED, "MASVS-NETWORK-1",
                    "Cleartext HTTP Traffic Permitted", "<application>",
                    "android:usesCleartextTraffic=\"true\" exposes unencrypted HTTP traffic to interception.",
                    "Set android:usesCleartextTraffic=\"false\" and enforce HTTPS via networkSecurityConfig."));
        } else if (targetSdk > 0 && targetSdk < 28 && !manifestXml.contains("android:networkSecurityConfig=")) {
            findings.add(new RiskFinding(
                    "MASVS-MANIFEST-CLEARTEXT-DEFAULT", Severity.MEDIUM, Confidence.POTENTIAL, "MASVS-NETWORK-1",
                    "Cleartext Permitted by Legacy targetSdkVersion", "<application>",
                    "targetSdkVersion=" + targetSdk + " (<28) permits cleartext HTTP by default without networkSecurityConfig.",
                    "Raise targetSdkVersion >= 28 or configure a strict networkSecurityConfig."));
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
            boolean hasFilter = body.contains("<intent-filter");
            boolean isLauncher = body.contains("android.intent.action.MAIN") && body.contains("android.intent.category.LAUNCHER");
            boolean exported = ex.find() ? "true".equalsIgnoreCase(ex.group(1)) : hasFilter;
            if (exported && !isLauncher && !PERM_ATTR.matcher(attrs).find()) {
                findings.add(new RiskFinding(
                        "MASVS-MANIFEST-EXPORTED", Severity.MEDIUM, Confidence.MANUAL_VERIFICATION, "MASVS-PLATFORM-1",
                        "Unprotected Exported " + type, name,
                        name + " is exported without android:permission (verify intent/input validation).",
                        "Set android:exported=\"false\" or enforce a signature/normal android:permission."));
            }
        }

        Matcher pm = PERM_PAT.matcher(manifestXml);
        while (pm.find()) {
            String perm = pm.group(1);
            String reason = SENSITIVE_PERMS.get(perm);
            if (reason != null) {
                findings.add(new RiskFinding(
                        "MASVS-MANIFEST-PERM", Severity.INFO, Confidence.MANUAL_VERIFICATION, "MASVS-PLATFORM-1",
                        "Sensitive Permission: " + perm.substring(perm.lastIndexOf('.') + 1), perm,
                        reason + " — verify least-privilege usage.",
                        "Confirm this permission is strictly required by core app functionality."));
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
            sb.append(String.format("  [%-8s | %-19s] [%s] %s (%s) — %s%n",
                    f.severity(), f.confidence(), f.masvsId(), f.title(), f.affectedComponent(), f.detail()));
        }
        return sb.toString();
    }

    public static String toJson(String manifestXml) {
        List<RiskFinding> list = analyze(manifestXml);
        var sb = new StringBuilder("[\n");
        for (int i = 0; i < list.size(); i++) {
            var f = list.get(i);
            sb.append("  {\"ruleId\": \"").append(esc(f.ruleId()))
                    .append("\", \"severity\": \"").append(f.severity().name())
                    .append("\", \"confidence\": \"").append(f.confidence().name())
                    .append("\", \"masvsId\": \"").append(esc(f.masvsId()))
                    .append("\", \"title\": \"").append(esc(f.title()))
                    .append("\", \"component\": \"").append(esc(f.affectedComponent()))
                    .append("\", \"detail\": \"").append(esc(f.detail()))
                    .append("\", \"remediation\": \"").append(esc(f.remediation()))
                    .append("\"}");
            if (i + 1 < list.size()) sb.append(',');
            sb.append('\n');
        }
        return sb.append(']').toString();
    }

    public static String toSarif(String manifestXml) {
        List<RiskFinding> list = analyze(manifestXml);
        var sb = new StringBuilder("""
                {
                  "$schema": "https://json.schemastore.org/sarif-2.1.0.json",
                  "version": "2.1.0",
                  "runs": [{
                    "tool": { "driver": { "name": "ApkSpy ManifestRiskAnalyzer" } },
                    "results": [
                """);
        for (int i = 0; i < list.size(); i++) {
            var f = list.get(i);
            String level = (f.severity() == Severity.CRITICAL || f.severity() == Severity.HIGH) ? "error"
                    : (f.severity() == Severity.MEDIUM ? "warning" : "note");
            sb.append("      {\"ruleId\": \"").append(esc(f.ruleId()))
                    .append("\", \"level\": \"").append(level)
                    .append("\", \"message\": {\"text\": \"").append(esc(f.title() + " (" + f.affectedComponent() + "): " + f.detail()))
                    .append("\"}, \"locations\": [{\"physicalLocation\": {\"artifactLocation\": {\"uri\": \"AndroidManifest.xml\"}}}]}");
            if (i + 1 < list.size()) sb.append(',');
            sb.append('\n');
        }
        return sb.append("    ]\n  }]\n}").toString();
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}

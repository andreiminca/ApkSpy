package dev.apkjadx.core;

import java.util.ArrayList;
import java.util.List;

/** Detects common SSL Pinning and Root/Emulator detection methods in Smali and builds instant bypass patches. */
public final class BypassPresets {
    public record Candidate(
            String category,
            String className,
            String methodId,
            SmaliPatcher.ReturnKind patchKind,
            String description,
            String patchedSmali
    ) {}

    private BypassPresets() {}

    public static List<Candidate> scanClass(String rawClassName, String classSmali) {
        if (classSmali == null || classSmali.isBlank()) return List.of();
        String norm = classSmali.replace("\r\n", "\n");
        String[] lines = norm.split("\n", -1);
        List<Candidate> out = new ArrayList<>();

        int start = -1;
        String header = null;
        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (start < 0 && t.startsWith(".method ") && !t.contains(" abstract ") && !t.contains(" native ")) {
                start = i;
                header = t;
            } else if (start >= 0 && t.equals(".end method")) {
                String methodId = extractMethodId(header);
                Match match = classify(rawClassName, methodId, lines, start, i);
                if (match != null) {
                    StringBuilder block = new StringBuilder();
                    for (int k = start; k <= i; k++) {
                        if (k > start) block.append('\n');
                        block.append(lines[k]);
                    }
                    String forced = SmaliPatcher.forceMethodReturn(block.toString(), match.kind);
                    if (forced != null) {
                        StringBuilder full = new StringBuilder();
                        for (int k = 0; k < start; k++) full.append(lines[k]).append('\n');
                        full.append(forced);
                        for (int k = i + 1; k < lines.length; k++) full.append('\n').append(lines[k]);
                        out.add(new Candidate(match.category, rawClassName, methodId, match.kind, match.desc, full.toString()));
                    }
                }
                start = -1;
                header = null;
            }
        }
        return out;
    }

    private record Match(String category, SmaliPatcher.ReturnKind kind, String desc) {}

    private static Match classify(String cls, String methodId, String[] lines, int start, int end) {
        String lowerCls = cls.toLowerCase();
        String lowerMth = methodId.toLowerCase();

        // OkHttp CertificatePinner
        if (lowerCls.contains("certificatepinner") && (lowerMth.startsWith("check(") || lowerMth.startsWith("check$okhttp("))
                && methodId.endsWith(")V")) {
            return new Match("SSL Pinning", SmaliPatcher.ReturnKind.VOID, "Bypass OkHttp CertificatePinner");
        }
        // X509TrustManager.checkServerTrusted
        if (lowerMth.startsWith("checkservertrusted(") && methodId.endsWith(")V")) {
            return new Match("SSL Pinning", SmaliPatcher.ReturnKind.VOID, "Bypass TrustManager.checkServerTrusted");
        }
        // HostnameVerifier.verify(...)Z
        if (lowerMth.equals("verify(ljava/lang/string;ljavax/net/ssl/sslsession;)z")) {
            return new Match("SSL Pinning", SmaliPatcher.ReturnKind.TRUE, "Force HostnameVerifier.verify -> true");
        }
        // Root detection boolean methods
        if (methodId.endsWith(")Z") && (lowerMth.contains("isrooted") || lowerMth.contains("checkroot")
                || lowerMth.contains("detectroot") || lowerMth.contains("isdevicerooted"))) {
            return new Match("Root Detection", SmaliPatcher.ReturnKind.FALSE, "Force root check -> false");
        }
        // Emulator detection boolean methods
        if (methodId.endsWith(")Z") && (lowerMth.contains("isemulator") || lowerMth.contains("detectemulator"))) {
            return new Match("Emulator Detection", SmaliPatcher.ReturnKind.FALSE, "Force emulator check -> false");
        }
        // Check body for explicit /system/bin/su or test-keys returning boolean
        if (methodId.endsWith(")Z")) {
            for (int i = start; i <= end; i++) {
                String l = lines[i];
                if (l.contains("/system/xbin/su") || l.contains("/system/bin/su") || l.contains("Superuser.apk")) {
                    return new Match("Root Detection", SmaliPatcher.ReturnKind.FALSE, "Bypass su binary check -> false");
                }
            }
        }
        return null;
    }

    private static String extractMethodId(String header) {
        String[] parts = header.trim().split("\\s+");
        return parts[parts.length - 1];
    }
}

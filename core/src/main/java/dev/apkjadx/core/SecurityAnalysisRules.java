package dev.apkjadx.core;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Built-in defensive static analysis rules for Smali/DEX inspection. */
public final class SecurityAnalysisRules {
    private SecurityAnalysisRules() {}

    public static void registerAll(AnalysisRuleRegistry registry) {
        registry.register(new InsecureCryptoRule());
        registry.register(new InsecureWebViewRule());
        registry.register(new InsecureRandomRule());
        registry.register(new SensitiveLoggingRule());
    }

    static final class InsecureCryptoRule implements AnalysisRule {
        private static final Pattern WEAK_CRYPTO = Pattern.compile("\"((?:AES/ECB|DES|DESede|RC4|MD5|SHA-1|SHA1)(?:/[^\"]*)?)\"");
        @Override public String id() { return "apkspy.crypto.weak"; }
        @Override public String name() { return "Weak Cryptographic Algorithm Indicator"; }
        @Override public Set<Permission> requiredPermissions() { return Set.of(Permission.READ_SMALI); }
        @Override public List<Finding> analyze(Context ctx) {
            List<Finding> out = new ArrayList<>();
            for (var c : ctx.classes()) {
                Matcher m = WEAK_CRYPTO.matcher(c.smali());
                if (m.find()) {
                    out.add(new Finding(id(), "MEDIUM", c.className(),
                            "Potential weak algorithm \"" + m.group(1) + "\" — verify if used for security-sensitive crypto; prefer AES/GCM/NoPadding & SHA-256+."));
                }
            }
            return out;
        }
    }

    static final class InsecureWebViewRule implements AnalysisRule {
        @Override public String id() { return "apkspy.webview.js"; }
        @Override public String name() { return "WebView JavaScript / Bridge Indicator"; }
        @Override public Set<Permission> requiredPermissions() { return Set.of(Permission.READ_SMALI); }
        @Override public List<Finding> analyze(Context ctx) {
            List<Finding> out = new ArrayList<>();
            for (var c : ctx.classes()) {
                String s = c.smali();
                if (s.contains("WebSettings;->setJavaScriptEnabled(Z)") && s.contains("addJavascriptInterface")) {
                    out.add(new Finding(id(), "HIGH", c.className(),
                            "WebView enables JavaScript + addJavascriptInterface — verify origin allowlists and @JavascriptInterface exposure."));
                }
            }
            return out;
        }
    }

    static final class InsecureRandomRule implements AnalysisRule {
        @Override public String id() { return "apkspy.random.util"; }
        @Override public String name() { return "Non-Cryptographic PRNG Indicator"; }
        @Override public Set<Permission> requiredPermissions() { return Set.of(Permission.READ_SMALI); }
        @Override public List<Finding> analyze(Context ctx) {
            List<Finding> out = new ArrayList<>();
            for (var c : ctx.classes()) {
                if (c.smali().contains("Ljava/util/Random;->") && c.smali().contains("Ljavax/crypto/")) {
                    out.add(new Finding(id(), "MEDIUM", c.className(),
                            "java.util.Random used alongside javax.crypto — verify tokens/IVs use java.security.SecureRandom."));
                }
            }
            return out;
        }
    }

    static final class SensitiveLoggingRule implements AnalysisRule {
        private static final Pattern LOG_PAT = Pattern.compile("Landroid/util/Log;->[dviwe]\\(");
        @Override public String id() { return "apkspy.logging.sensitive"; }
        @Override public String name() { return "Potential Sensitive Logging Indicator"; }
        @Override public Set<Permission> requiredPermissions() { return Set.of(Permission.READ_SMALI); }
        @Override public List<Finding> analyze(Context ctx) {
            List<Finding> out = new ArrayList<>();
            for (var c : ctx.classes()) {
                String s = c.smali();
                if (LOG_PAT.matcher(s).find() && (s.contains("\"token") || s.contains("\"password") || s.contains("\"secret"))) {
                    out.add(new Finding(id(), "LOW", c.className(),
                            "Log.* call near token/password/secret literal — verify sensitive values are not logged in release builds."));
                }
            }
            return out;
        }
    }
}

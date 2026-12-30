package dev.apkjadx.core;

import java.util.*;
import java.util.concurrent.*;

/** Discovers and runs built-in and ServiceLoader AnalysisRule plugins with timeout, exception, and result-size isolation. */
public final class AnalysisRuleRegistry {
    public static final int MAX_FINDINGS_PER_RULE = 500;
    public static final long DEFAULT_TIMEOUT_SECONDS = 10;

    private final Map<String, AnalysisRule> rules = new LinkedHashMap<>();

    public AnalysisRuleRegistry() {
        register(new OwaspManifestRule());
        ServiceLoader.load(AnalysisRule.class).forEach(r -> {
            if (!rules.containsKey(r.id())) register(r);
        });
    }

    public void register(AnalysisRule rule) {
        Objects.requireNonNull(rule, "rule");
        if (rule.apiVersion() != AnalysisRule.API_VERSION) {
            throw new IllegalArgumentException("Incompatible AnalysisRule API version: " + rule.apiVersion());
        }
        String id = rule.id();
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Rule id must not be blank");
        if (rules.containsKey(id)) throw new IllegalArgumentException("Duplicate AnalysisRule id: " + id);
        rules.put(id, rule);
    }

    public Collection<AnalysisRule> rules() {
        return Collections.unmodifiableCollection(rules.values());
    }

    public List<AnalysisRule.Finding> runAll(AnalysisRule.Context fullContext) {
        return runAll(fullContext, DEFAULT_TIMEOUT_SECONDS);
    }

    public List<AnalysisRule.Finding> runAll(AnalysisRule.Context fullContext, long timeoutSeconds) {
        List<AnalysisRule.Finding> out = new ArrayList<>();
        ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "apkspy-rule-runner");
            t.setDaemon(true);
            return t;
        });
        try {
            for (AnalysisRule rule : rules.values()) {
                Set<AnalysisRule.Permission> perms = rule.requiredPermissions();
                String manifest = perms.contains(AnalysisRule.Permission.READ_MANIFEST) ? fullContext.manifestXml() : "";
                List<AnalysisRule.Context.ClassSource> classes = perms.contains(AnalysisRule.Permission.READ_SMALI)
                        ? fullContext.classes() : List.of();
                List<String> resources = perms.contains(AnalysisRule.Permission.READ_RESOURCES)
                        ? fullContext.resourcePaths() : List.of();
                var scoped = new AnalysisRule.Context(manifest, classes, resources);

                Future<List<AnalysisRule.Finding>> fut = exec.submit(() -> rule.analyze(scoped));
                try {
                    List<AnalysisRule.Finding> res = fut.get(timeoutSeconds, TimeUnit.SECONDS);
                    if (res != null) {
                        int count = 0;
                        for (var f : res) {
                            out.add(f);
                            if (++count >= MAX_FINDINGS_PER_RULE) break;
                        }
                    }
                } catch (TimeoutException te) {
                    fut.cancel(true);
                    out.add(new AnalysisRule.Finding(rule.id(), "WARN", "plugin",
                            "Rule timed out after " + timeoutSeconds + "s"));
                } catch (Throwable t) {
                    Throwable cause = t instanceof ExecutionException && t.getCause() != null ? t.getCause() : t;
                    out.add(new AnalysisRule.Finding(rule.id(), "WARN", "plugin",
                            "Rule failed safely: " + cause.getMessage()));
                }
            }
        } finally {
            exec.shutdownNow();
        }
        return out;
    }

    private static final class OwaspManifestRule implements AnalysisRule {
        @Override public String id() { return "apkspy.owasp.manifest"; }
        @Override public String name() { return "OWASP MASVS Manifest Risk Analyzer"; }
        @Override public Set<Permission> requiredPermissions() { return Set.of(Permission.READ_MANIFEST); }
        @Override public List<Finding> analyze(Context ctx) {
            return ManifestRiskAnalyzer.analyze(ctx.manifestXml()).stream()
                    .map(r -> new Finding(id(), r.severity().name(), r.affectedComponent(),
                            "[" + r.masvsId() + "/" + r.confidence() + "] " + r.title() + ": " + r.detail()))
                    .toList();
        }
    }
}

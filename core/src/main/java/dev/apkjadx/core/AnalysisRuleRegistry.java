package dev.apkjadx.core;

import java.util.*;

/** Discovers and runs built-in and ServiceLoader AnalysisRule plugins with permission isolation. */
public final class AnalysisRuleRegistry {
    private final List<AnalysisRule> rules = new ArrayList<>();

    public AnalysisRuleRegistry() {
        rules.add(new OwaspManifestRule());
        ServiceLoader.load(AnalysisRule.class).forEach(rules::add);
    }

    public void register(AnalysisRule rule) {
        if (rule != null) rules.add(rule);
    }

    public List<AnalysisRule> rules() {
        return Collections.unmodifiableList(rules);
    }

    public List<AnalysisRule.Finding> runAll(AnalysisRule.Context fullContext) {
        List<AnalysisRule.Finding> out = new ArrayList<>();
        for (AnalysisRule rule : rules) {
            Set<AnalysisRule.Permission> perms = rule.requiredPermissions();
            String manifest = perms.contains(AnalysisRule.Permission.READ_MANIFEST) ? fullContext.manifestXml() : "";
            List<AnalysisRule.Context.ClassSource> classes = perms.contains(AnalysisRule.Permission.READ_SMALI)
                    ? fullContext.classes() : List.of();
            List<String> resources = perms.contains(AnalysisRule.Permission.READ_RESOURCES)
                    ? fullContext.resourcePaths() : List.of();
            var scoped = new AnalysisRule.Context(manifest, classes, resources);
            out.addAll(rule.analyze(scoped));
        }
        return out;
    }

    private static final class OwaspManifestRule implements AnalysisRule {
        @Override public String id() { return "apkspy.owasp.manifest"; }
        @Override public String name() { return "OWASP MASVS Manifest Risk Analyzer"; }
        @Override public Set<Permission> requiredPermissions() { return Set.of(Permission.READ_MANIFEST); }
        @Override public List<Finding> analyze(Context ctx) {
            return ManifestRiskAnalyzer.analyze(ctx.manifestXml()).stream()
                    .map(r -> new Finding(id(), r.severity().name(), "AndroidManifest.xml", "[" + r.masvsId() + "] " + r.title() + ": " + r.detail()))
                    .toList();
        }
    }
}

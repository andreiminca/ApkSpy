package dev.apkjadx.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AnalysisRuleTest {
    @Test
    void enforcesPermissionsIsolatesExceptionsAndRejectsDuplicateIds() {
        var registry = new AnalysisRuleRegistry();
        registry.register(new AnalysisRule() {
            @Override public String id() { return "test.manifestOnly"; }
            @Override public String name() { return "Manifest Only Rule"; }
            @Override public Set<Permission> requiredPermissions() { return Set.of(Permission.READ_MANIFEST); }
            @Override public List<Finding> analyze(Context ctx) {
                assertTrue(ctx.classes().isEmpty(), "Undeclared READ_SMALI must be isolated");
                assertTrue(ctx.resourcePaths().isEmpty(), "Undeclared READ_RESOURCES must be isolated");
                return List.of(new Finding(id(), "INFO", "AndroidManifest.xml", "Checked manifest"));
            }
        });

        assertThrows(IllegalArgumentException.class, () -> registry.register(new AnalysisRule() {
            @Override public String id() { return "test.manifestOnly"; }
            @Override public String name() { return "Dup"; }
            @Override public Set<Permission> requiredPermissions() { return Set.of(); }
            @Override public List<Finding> analyze(Context ctx) { return List.of(); }
        }));

        registry.register(new AnalysisRule() {
            @Override public String id() { return "test.buggy"; }
            @Override public String name() { return "Buggy Rule"; }
            @Override public Set<Permission> requiredPermissions() { return Set.of(); }
            @Override public List<Finding> analyze(Context ctx) { throw new RuntimeException("boom"); }
        });

        var ctx = new AnalysisRule.Context(
                "<manifest><application android:debuggable=\"true\"/></manifest>",
                List.of(new AnalysisRule.Context.ClassSource("com.demo.A", ".class public Lcom/demo/A;")),
                List.of("res/values/strings.xml"));

        var findings = registry.runAll(ctx);
        assertTrue(findings.stream().anyMatch(f -> f.ruleId().equals("apkspy.owasp.manifest") && f.severity().equals("CRITICAL")));
        assertTrue(findings.stream().anyMatch(f -> f.ruleId().equals("test.manifestOnly")));
        assertTrue(findings.stream().anyMatch(f -> f.ruleId().equals("test.buggy") && f.message().contains("boom")));
    }
}

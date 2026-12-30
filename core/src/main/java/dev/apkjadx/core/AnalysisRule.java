package dev.apkjadx.core;

import java.util.List;
import java.util.Set;

/**
 * Sandboxed extension point for static analysis plugins and custom security rules.
 * Rules only receive inputs matching their declared {@link Permission} set.
 */
public interface AnalysisRule {
    enum Permission {
        READ_MANIFEST,
        READ_SMALI,
        READ_RESOURCES
    }

    record Finding(String ruleId, String severity, String location, String message) {}

    record Context(
            String manifestXml,
            List<ClassSource> classes,
            List<String> resourcePaths
    ) {
        public record ClassSource(String className, String smali) {}
    }

    String id();

    String name();

    Set<Permission> requiredPermissions();

    List<Finding> analyze(Context sandboxedContext);
}

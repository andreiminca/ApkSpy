package dev.apkjadx.core;

import java.util.List;
import java.util.Set;

/**
 * Extension point for static analysis plugins and custom security rules.
 * Note: In-JVM ServiceLoader plugins run with full JVM privileges and are trusted local plugins;
 * permission declarations scope the data passed via {@link Context}.
 */
public interface AnalysisRule {
    int API_VERSION = 1;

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
        public Context {
            manifestXml = manifestXml != null ? manifestXml : "";
            classes = classes != null ? List.copyOf(classes) : List.of();
            resourcePaths = resourcePaths != null ? List.copyOf(resourcePaths) : List.of();
        }

        public record ClassSource(String className, String smali) {}
    }

    default int apiVersion() { return API_VERSION; }

    String id();

    String name();

    Set<Permission> requiredPermissions();

    List<Finding> analyze(Context scopedContext);
}

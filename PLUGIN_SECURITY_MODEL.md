# Plugin Security Model (`AnalysisRule` & `AnalysisRuleRegistry`)

## Trust Model
1. **Trusted Built-in Rules** (e.g., `apkspy.owasp.manifest`): Shipped with ApkSpy `core` and maintained in-tree.
2. **Trusted Local Plugins** (`ServiceLoader<AnalysisRule>`): Loaded into the same JVM. **Important:** Because in-JVM plugins run in the same JVM process, they can invoke standard Java APIs directly; `AnalysisRule.Context` permission scoping (`READ_MANIFEST`, `READ_SMALI`, `READ_RESOURCES`) is an **API data-minimization boundary**, NOT an OS/VM security sandbox against malicious code.
3. **Untrusted Third-Party Plugins**: Not supported in-process. Running untrusted plugins safely requires an out-of-process worker with OS-level sandboxing and structured IPC (planned for a future release).

## Implemented Protections (`AnalysisRuleRegistry`)
- **API Versioning**: Enforces `AnalysisRule.API_VERSION == 1`.
- **Unique IDs**: Rejects blank or duplicate `rule.id()`.
- **Immutable Context**: `AnalysisRule.Context` defensively copies `classes` and `resourcePaths` via `List.copyOf`.
- **Exception & Timeout Isolation**: Each rule executes on a dedicated daemon runner with a 10-second timeout (`DEFAULT_TIMEOUT_SECONDS = 10`) and `Throwable` isolation so one failing rule cannot abort the analysis pipeline.
- **Result Size Limits**: Capped at `MAX_FINDINGS_PER_RULE = 500`.

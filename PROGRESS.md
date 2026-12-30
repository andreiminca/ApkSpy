# Phase 2 Progress Log

- [x] Independent verification of `75b1c1b`, `eace866`, and CodeQL alerts (identified & fixed CodeQL Alert #1 `java/redos` in `PatchManager.java`).
- [x] Atomic `.apkspy.json` saves + `.bak` corruption recovery in `SessionState.java` + test.
- [x] Bounded LRU `sslCache`, `keytool` timeout, and `pool.shutdownNow()` in `TrafficProxy.java` + test.
- [x] Entry-count limit, drive-path blocking, and partial extraction cleanup in `SplitApkSupport.java` + tests.
- [x] Bounded `ThreadPoolExecutor` queues in `EmulatorDialog.java` and `InspectorDialog.java`.
- [x] `AnalysisRule` / `AnalysisRuleRegistry` API versioning, duplicate ID rejection, 10s timeout, exception isolation, and result cap + test.
- [x] `ManifestRiskAnalyzer` `Confidence` levels, `targetSdkVersion` check, JSON & SARIF 2.1.0 export + tests.
- [x] Reproducible `BenchmarkRunnerTest` timings recorded in `BENCHMARK_REPORT.md`.
- [x] Phase 2 documentation deliverables written (`AUDIT_PHASE2.md`, `THREAT_MODEL.md`, `PLUGIN_SECURITY_MODEL.md`, `MCP_SECURITY_MODEL.md`, `BENCHMARK_REPORT.md`, `E2E_TEST_REPORT.md`, `COMPATIBILITY_MATRIX.md`, `PRODUCTION_READINESS.md`).

# Phase 3 Progress Log

- [x] P0 — Java/Smali Engine validation & hardening (`SnippetInjector.java` shifted-register `v16+` guard + missing `.locals` insertion, `JavaSmaliValidationTest`, `JAVA_SMALI_VALIDATION.md`).
- [x] P1 — Semantic APK Diff Engine (`ApkDiff.java` `normalizeSmali`, `cosmeticOnly` detection, `ResourceDiff` native library tracking, `toJson`/`toHtml` export, `ApkDiffTest`, `SEMANTIC_DIFF_DESIGN.md`).
- [x] P1 — Interactive Call Graph & Control Flow Graph (`CallGraphBuilder`, `ControlFlowGraphBuilder`, `LinkedSmali` `CFG / Calls` viewer, `CallGraphBuilderTest`, `ControlFlowGraphBuilderTest`, `GRAPH_ENGINE_DESIGN.md`).
- [x] P2 — Security Analysis Rules (`SecurityAnalysisRules.java`: `InsecureCryptoRule`, `InsecureWebViewRule`, `InsecureRandomRule`, `SensitiveLoggingRule`, `ANALYSIS_RULES_CATALOG.md`).
- [x] P2 — Project Snapshots (`SnapshotManager.java` SHA-256 integrity & restore, `SnapshotManagerTest`).
- [x] Phase 3 planning & matrix (`PHASE3_PLAN.md`, `FEATURE_MATRIX.md`).
- [x] Full verification suite (`:core:test`, `:cli:test`, `JdwpLiveTest`, `:jadx-gui:installDist`) passed.

# Phase 5 Progress Log

- [x] Baseline `456bcfd` verified (`CI 52847949193`, `CodeQL 52847949161`, 0 open alerts).
- [x] Live Android Emulator E2E (`AndroidRuntimeE2ETest` on `emulator-5554`, `sdk_gphone64_x86_64`) passed (`RUNTIME_OK`, 0 `VerifyError`/`ClassNotFoundException`).
- [x] Java/Smali wide-register (`J`/`D`), CRLF, and atomic `.registers` regression tests added (`JavaSmaliValidationTest`) and DOT escaping added (`CallGraphBuilder`).
- [x] 10-iteration warm-up benchmark suite (`BenchmarkRunnerTest`) executed and recorded (`BENCHMARK_REPORT.md`).
- [x] Cross-platform CI matrix (`ubuntu-latest`, `windows-latest`, `macos-latest`) + `permissions: contents: read` added to `.github/workflows/ci.yml`.
- [x] `standalone/Launcher.cs` (`1.1.0.0`) & `standalone/package.ps1` (`SHA256SUMS.txt`) verified in `release/ApkSpy-rc`.
- [x] Release Candidate & Commercial Readiness deliverables written (`RELEASE_NOTES.md`, `RELEASE_CHECKLIST.md`, `KNOWN_LIMITATIONS.md`, `LICENSE_AUDIT.md`, `BENCHMARK_REPORT.md`, `PRODUCTION_READINESS.md`).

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

# Phase 6 Progress Log

- [x] Phase 5 committed (`2989026`) and pushed to `origin/main`; `CodeQL 52851254968` (`1m25s`), `core-test (ubuntu-latest)`, `gui-build (ubuntu-latest)`, `gui-build (windows-latest)` passed; `core-test (windows-latest)` failed in `52851255046` (pending log inspection after `macos-latest` completes).
- [x] First-run `WelcomeDialog.java`, `EnvironmentDiagnostics.java`, and opt-in `UpdateChecker.java` implemented + unit tests (`EnvironmentDiagnosticsTest`, `UpdateCheckerTest`) passed.
- [x] Built-in demo APK (`demo/sample.apk`) bundled into `standalone/package.ps1` (`release/ApkSpy-rc`, `264.9 MB` total, `ApkSpy.exe` `35,840 B` + `SHA256SUMS.txt` `9,989 B`).
- [x] International English `README.md`, responsive zero-tracking GitHub Pages site (`docs/index.html`), `COMPETITIVE_ANALYSIS.md`, `DEMO_SCRIPT.md`, `PUBLIC_LAUNCH_PLAN.md`, `BETA_TEST_GUIDE.md`, `FEEDBACK_TEMPLATE.md`, `COMMERCIAL_STRATEGY.md`, `CODE_OF_CONDUCT.md`, `.github/pull_request_template.md` written.

# Phase 6.1 Progress Log

- [x] Diagnosed and fixed `windows-latest` CI failure (`52851255046`, `EmulatorManagerTest` on runners with `emulator.exe` and 0 AVDs) — `WINDOWS_CI_ROOT_CAUSE.md`.
- [x] Hardened `UpdateChecker` (256 KB response cap, `andreiminca/ApkSpy` URL check, rate-limit & malformed JSON tests).
- [x] Generated CycloneDX 1.5 `sbom.cdx.json`, `SHA256SUMS.txt`, and `ApkSpy-v1.1.0-rc1-win-x64.zip` (`213,079,722` bytes, SHA-256 `35d3bd1ba084ec6514185c4a80c8b6555dc72e1e306e087baac83fd2a14bee35`).
- [x] Executed `--rerun-tasks` full regression suite (`42 PASSED, 0 FAILED, 1 SKIPPED` for `AndroidRuntimeE2ETest` without booted emulator; `AndroidRuntimeE2ETest` previously `PASSED` on `emulator-5554`).

# Phase 7 Progress Log

- [x] Independent post-release verification (`POST_RELEASE_VERIFICATION.md`): tag `v1.1.0-rc1` (`6beaf94`), `main` (`ec205d7`), `Release 52856197510`, `CodeQL 52856189908` / `52856504595`, `CI 52856504617`, GitHub Pages `https://andreiminca.github.io/ApkSpy/` (**HTTP 200**), and downloaded ZIP SHA-256 (`0cb0fd4e...`) verified.
- [x] Verified extracted `runtime/bin/java.exe` (`openjdk 25.0.4.1`) from the GitHub-downloaded ZIP with `JAVA_HOME=""` and `ANDROID_HOME=""`.
- [x] Created Phase 7 community, metrics, triage, compatibility, and roadmap deliverables (`COMMUNITY_METRICS.md`, `USER_FEEDBACK_REPORT.md`, `BUG_TRIAGE.md`, `STABLE_RELEASE_CHECKLIST.md`, `ROADMAP.md`, `COMPATIBILITY_MATRIX.md`).

# Phase 7.1 Progress Log

- [x] Committed and pushed Phase 7 docs (`28fa6c8`) without modifying `v1.1.0-rc1` tag or release assets.
- [x] Optimized GitHub repository metadata (description, homepage `https://andreiminca.github.io/ApkSpy/`, 14 topics) and website SEO/Open Graph/canonical/favicon/`sitemap.xml`/`robots.txt`.
- [x] Tailored 8 platform-specific English community launch drafts in `COMMUNITY_LAUNCH.md` (not auto-published).

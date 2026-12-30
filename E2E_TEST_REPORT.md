# End-to-End Test Report

## Executed Automated Suites
1. **`:core:test`** — Multi-DEX (`MultiDexPatchTest`, `IntegrationTest`), `BridgeTest`, `SnippetInjectorTest`, `PatchManagerTest`, `SmaliPatcherTest`, `ApkDiffTest`, `SessionStateTest`, `SplitApkSupportTest`, `ElfSymbolScannerTest`, `FridaHookGeneratorTest`, `FridaGadgetInjectorTest`, `BypassPresetsTest`, `ManifestRiskAnalyzerTest`, `AnalysisRuleTest`, `TrafficProxyTest`, `EmulatorManagerTest`, `CompilationShellTest`, `BenchmarkRunnerTest`.
2. **`:cli:test`** — `DesktopCheck` (CLI/Studio edit round-trip) and `McpServerTest` (read-only mode, path traversal, negative offset enforcement).
3. **`:jadx-gui:test --tests jadx.gui.device.debugger.JdwpLiveTest`** + **`:jadx-gui:installDist`** — Verified GUI compilation and JDWP debugger test.

## Not Executed in This Phase
- **macOS / Linux Desktop GUI Launch**: Compiled on Ubuntu Linux in GitHub Actions (`:jadx-gui:installDist`), but interactive Swing window launch was only tested on Windows 11 (`ApkSpy.exe`).
- **Live Emulator Split-APK Install**: `SplitApkSupportTest` verified extraction, zip-bomb/traversal rejection, and multi-APK signing locally; `adb install-multiple` against a booted emulator was not re-run in this Phase 2 pass.

## Phase 4 Corpus & AI/MCP Validation
- **`RealWorldCorpusTest` (`:core:test`)**: Built a reproducible Multi-DEX corpus APK containing a Java class with an inner class (`CorpusTarget$Helper`), a lambda expression, `try/catch` exception handling, and weak crypto / PRNG indicators (`AES/ECB/PKCS5Padding`, `java.util.Random`). Verified end-to-end ingestion, `SnapshotManager` create/restore, `CallGraphBuilder`, `ControlFlowGraphBuilder`, `SecurityAnalysisRules`, `SnippetInjector` patching (which also uncovered and fixed CRLF `.locals` matching and `.annotation` skipping in `SnippetInjector`), rebuild, and `apksigner` v2/v3 verification (**PASSED**).
- **`McpServerTest` (`:cli:test`)**: Verified read-only AI/RE MCP tools (`method_cfg`, `call_graph`, `security_scorecard`, `snapshot_list`) and `--allow-write` gating for `snapshot_create` (**PASSED**).

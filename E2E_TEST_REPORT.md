# End-to-End Test Report

## Executed Automated Suites
1. **`:core:test`** — Multi-DEX (`MultiDexPatchTest`, `IntegrationTest`), `BridgeTest`, `SnippetInjectorTest`, `PatchManagerTest`, `SmaliPatcherTest`, `ApkDiffTest`, `SessionStateTest`, `SplitApkSupportTest`, `ElfSymbolScannerTest`, `FridaHookGeneratorTest`, `FridaGadgetInjectorTest`, `BypassPresetsTest`, `ManifestRiskAnalyzerTest`, `AnalysisRuleTest`, `TrafficProxyTest`, `EmulatorManagerTest`, `CompilationShellTest`, `BenchmarkRunnerTest`.
2. **`:cli:test`** — `DesktopCheck` (CLI/Studio edit round-trip) and `McpServerTest` (read-only mode, path traversal, negative offset enforcement).
3. **`:jadx-gui:test --tests jadx.gui.device.debugger.JdwpLiveTest`** + **`:jadx-gui:installDist`** — Verified GUI compilation and JDWP debugger test.

## Not Executed in This Phase
- **macOS / Linux Desktop GUI Launch**: Compiled on Ubuntu Linux in GitHub Actions (`:jadx-gui:installDist`), but interactive Swing window launch was only tested on Windows 11 (`ApkSpy.exe`).
- **Live Emulator Split-APK Install**: `SplitApkSupportTest` verified extraction, zip-bomb/traversal rejection, and multi-APK signing locally; `adb install-multiple` against a booted emulator was not re-run in this Phase 2 pass.

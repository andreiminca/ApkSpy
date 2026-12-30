# ApkSpy v1.1.0-rc1 — Release Checklist

- [x] Baseline `456bcfd` clean working tree, `CI` (`52847949193`) & `CodeQL` (`52847949161`) green, 0 open Code Scanning alerts.
- [x] `:core:test` and `:cli:test` passed (`BUILD SUCCESSFUL`).
- [x] Live Android Emulator E2E (`AndroidRuntimeE2ETest` on `emulator-5554`, `sdk_gphone64_x86_64`) passed (`RUNTIME_OK` verified in `logcat`, 0 `VerifyError`/`ClassNotFoundException`).
- [x] `RealWorldCorpusTest` (Java + inner class + lambda + `try/catch` + Multi-DEX + `SnippetInjector` + `SnapshotManager` + `SecurityAnalysisRules` + `apksigner` v2/v3) passed.
- [x] `:jadx-gui:test --tests jadx.gui.device.debugger.JdwpLiveTest` and `:jadx-gui:installDist` passed.
- [x] `BenchmarkRunnerTest` 10-iteration warm-up metrics recorded in `BENCHMARK_REPORT.md`.
- [x] `standalone/package.ps1` verified cleanly into `release/ApkSpy-rc` with `ApkSpy.exe` (`1.1.0.0`) and `SHA256SUMS.txt`.
- [ ] Windows Authenticode code-signing certificate for `ApkSpy.exe` (NOT AVAILABLE — unsigned binary, documented in `KNOWN_LIMITATIONS.md`).
- [ ] Multi-OS runtime execution of CI matrix (`ubuntu-latest`, `windows-latest`, `macos-latest`) pending push of updated `.github/workflows/ci.yml`.

# Real-World Compatibility Matrix (`COMPATIBILITY_MATRIX.md`)

> Results reflect only scenarios actually executed. Unexecuted scenarios are explicitly marked `NOT TESTED` or `BLOCKED` and are never extrapolated.

| Scenario / Target | Status | Evidence / Notes |
| --- | --- | --- |
| Java APK (`sample.apk`, Multi-DEX) | **PASS** | `MultiDexPatchTest`, `IntegrationTest`, `AndroidRuntimeE2ETest` (`emulator-5554`) |
| Java + Inner Class + Lambda + `try/catch` | **PASS** | `RealWorldCorpusTest` (compile, ingest, CFG, Call Graph, Security Rules, patch, `apksigner` v2/v3) |
| Windows 11 x64 (`ApkSpy.exe` + CI `windows-latest`) | **PASS** | Local `--rerun-tasks`, `CI 52854285704`, downloaded ZIP `java.exe` (`25.0.4.1`) |
| Ubuntu Linux (`ubuntu-latest` CI) | **PARTIAL** | `core-test` & `gui-build` pass on CI; interactive Swing GUI **NOT TESTED** |
| macOS (`macos-latest` CI) | **PARTIAL** | `gui-build` passes on CI (`4m30s`); interactive Swing GUI **NOT TESTED** |
| Clean Windows Sandbox / VM (no dev tools) | **BLOCKED** | No clean VM/Sandbox in session (`CLEAN_INSTALL_TEST_REPORT.md`) |
| Kotlin / Jetpack Compose / R8 Obfuscation Live E2E | **NOT TESTED** | Not yet executed on booted Android emulator |
| Native JNI (`.so`) Live E2E | **PARTIAL** | Static ELF JNI symbol scanning (`ElfSymbolScannerTest`) **PASS**; live JNI emulator E2E **NOT TESTED** |
| Split APK (`.apks` / `.xapk`) Live E2E | **PARTIAL** | `SplitApkSupportTest` (extraction, zip-bomb/traversal, signing) **PASS**; live `install-multiple` **NOT TESTED** |

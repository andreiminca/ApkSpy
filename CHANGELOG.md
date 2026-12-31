# Changelog

All notable changes to **ApkSpy** are documented in this file.

## [v1.2.1] - 2026-12-31

### Fixed & Improved
- **ClamAV `.cvd` & Official Android Signature Feed**: Added `.cvd`/`.cld` archive parsing (`loadFromCvd`), local ClamAV DB auto-discovery, and automated daily `cvdupdate` sync workflow (`.github/workflows/clamav-sync.yml`, `14,000+` Android signatures). Fixed `InspectorDialog` to wait for initial ClamAV sync and scan all open project files (`.apk`, `.dex`, `.apks`, `.xapk`).
- **Immediate JADX `PhantomJar` & `Bytecode Search`**: Added `JadxDecompiler` fallbacks so `Inject Java...`, `Replace Method...`, `Expand EXPR`, and `Bytecode Search` work immediately without running `Build & Sign` first.
- **Startup & Navigation**: Auto-open `WelcomeDialog` when launched without arguments, apply ProGuard/Tiny v2 mappings directly via `RenameMappingsGui`, extend `Ctrl+G` Quick Symbol Jump to methods, and add `Live Override...` (Frida) in `LinkedSmali`.

## [v1.2.0] - 2026-12-31

### Added (Recaf-Inspired Bytecode & ClamAV Integration)
- **Phantom Class Generator (`PhantomJarBuilder`)**: Synthesizes JVM `.class` skeletons from decoded Smali via ASM 9.8 so `SnippetInjector` can compile Java snippets referencing app-internal and obfuscated classes directly.
- **Register Read/Write Highlighting & Inline `EXPR`**: `SmaliRegisterAnalyzer` highlights Dalvik register writes vs reads in `LinkedSmali` and compiles inline `EXPR <java>;` statements in Smali.
- **Bytecode & Constant Pattern Search**: Added `SmaliPatternSearch` (`OPCODE_REGEX`, `NUMERIC_CONSTANT`, `CALL_SITE`) and the `Bytecode Search` tab in `InspectorDialog`.
- **Mappings, Deobfuscation & Quick Jump**: Added `MappingImporter` (ProGuard / Tiny v2), `SmaliDeobfuscator` (`Simplify` button), and `Quick Symbol Jump (Ctrl+G)`.
- **ClamAV Android Signature Sync & Scanner**: Added `ClamAvScanner` with async startup signature sync (`signatures/android.ndb`, `signatures/android.hdb`) and `CRITICAL` detection integration in `Security Scorecard`.

## [v1.1.0] - 2026-12-31

### Phase 6 & 6.1 — Public Launch Preparation & Release Stabilization
- **First-Run Experience & Diagnostics**: Added `WelcomeDialog`, `EnvironmentDiagnostics`, `Explore Demo Project` (`demo/sample.apk`), and opt-in HTTPS `UpdateChecker` (256 KB cap, repository URL validation, rate-limit handling).
- **Windows CI Root Cause Fix**: Fixed `EmulatorManagerTest` assertion on clean `windows-latest` CI runners with `emulator.exe` installed and zero pre-provisioned AVDs (`WINDOWS_CI_ROOT_CAUSE.md`).
- **Release Packaging & SBOM**: Updated `standalone/package.ps1` to bundle `demo/sample.apk`, generate `SHA256SUMS.txt` (excluding itself), CycloneDX 1.5 `sbom.cdx.json`, and `ApkSpy-v1.1.0-rc1-win-x64.zip`.
- **Documentation & Community**: Published international English `README.md`, zero-tracking `docs/index.html`, `COMPETITIVE_ANALYSIS.md`, `DEMO_SCRIPT.md`, `PUBLIC_LAUNCH_PLAN.md`, `BETA_TEST_GUIDE.md`, `FEEDBACK_TEMPLATE.md`, `COMMERCIAL_STRATEGY.md`, `DISTRIBUTION_MANIFEST.md`, `CLEAN_INSTALL_TEST_REPORT.md`, `CODE_OF_CONDUCT.md`, and PR template.

### Phase 5 — Runtime Validation & Release Readiness
- **Android Emulator Runtime E2E**: Added `AndroidRuntimeE2ETest` validating `Import -> Decompile -> Patch -> Rebuild -> Sign -> adb install -r -> am start -> pidof/logcat` on a booted Android emulator (`RUNTIME_OK`, zero `VerifyError`/`ClassNotFoundException`).
- **Java/Smali & Graph Hardening**: Added wide-register (`J`/`D`), CRLF, and atomic `.registers` regression tests (`JavaSmaliValidationTest`) and DOT label escaping (`CallGraphBuilder`).
- **Benchmarks**: Extended `BenchmarkRunnerTest` with warm-up + 10-iteration `median`, `p95`, `min`, `max`, and `peakHeapMb` reporting (`BENCHMARK_REPORT.md`).
- **Cross-Platform CI & Packaging**: Added `ubuntu-latest`, `windows-latest`, `macos-latest` matrix and `permissions: contents: read` in `.github/workflows/ci.yml`; updated `Launcher.cs` (`1.1.0.0`) and `SHA256SUMS.txt` generation in `standalone/package.ps1`.
- **RC & Commercial Audits**: Added `RELEASE_NOTES.md`, `RELEASE_CHECKLIST.md`, `KNOWN_LIMITATIONS.md`, `LICENSE_AUDIT.md`, and updated `PRODUCTION_READINESS.md`.

### Phase 3 — Advanced Reverse Engineering & Visual IDE
- **Java/Smali Engine Hardening**: Added Dalvik 4-bit register boundary validation (`v16+` guard) and missing `.locals` insertion in `SnippetInjector`, plus `JavaSmaliValidationTest` and `JAVA_SMALI_VALIDATION.md`.
- **Interactive CFG & Call Graph Viewer**: Added `CfgGraphDialog` (dark `Graphics2D` canvas with layered basic blocks, color-coded branch/loop/catch edges, zoom/pan, click-to-jump Smali sync, SVG/DOT export, and Call Graph resolution table).
- **Semantic APK Diff**: Added Smali `.line` normalization, `cosmeticOnly` filtering, native `.so` change tracking, JSON/HTML export, and `Hide Cosmetic (.line) Diffs` UI controls in `ApkDiffDialog`.
- **Security Scorecard & Analysis Rules**: Added `SecurityAnalysisRules` (`InsecureCryptoRule`, `InsecureWebViewRule`, `InsecureRandomRule`, `SensitiveLoggingRule`) and a visual `Security Scorecard` tab (0–100 gauge, severity bars, JSON/SARIF export) in `InspectorDialog`.
- **Project Snapshots**: Added `SnapshotManager` with SHA-256 integrity verification and rollback support.

### Security & Hardening (Phase 2)
- **CodeQL ReDoS Fix**: Eliminated exponential regex backtracking in `PatchManager`.
- **Crash Recovery**: Atomic `.tmp` + `.bak` saves and automatic recovery on corrupted `.apkspy.json` in `SessionState`.
- **Archive & Process Safety**: Added `DEFAULT_MAX_ENTRIES = 256`, drive/root prefix blocking, and partial extraction cleanup in `SplitApkSupport`; bounded `ThreadPoolExecutor` queues in `EmulatorDialog` and `InspectorDialog`; bounded LRU `sslCache` (`128`), `30s` `keytool` timeout, and `pool.shutdownNow()` in `TrafficProxy`.
- **Plugin & Analyzer Hardening**: `AnalysisRuleRegistry` API versioning, duplicate ID rejection, 10s timeout, exception isolation, and `500` findings cap; `ManifestRiskAnalyzer` `Confidence` levels, `targetSdkVersion` check, JSON & SARIF 2.1.0 export.
- **MCP Security**: Added 1 MB JSON-RPC request size cap alongside read-only default (`--allow-write` opt-in) and audit logging.

### Added
- **Inject Frida Gadget (`.so`)**: Bundle `libfrida-gadget.so` (`arm64-v8a` / `armeabi-v7a` / `x86_64` / `x86`), auto-patch `Application` / `MainActivity` `<clinit>()` with `System.loadLibrary("frida-gadget")`, and enable `INTERNET` + `extractNativeLibs="true"` for non-rooted devices.
- **Smali `Ctrl+Click` Go-to-Definition**: Ctrl+Click any Dalvik `Lpkg/Cls;->method(...)` reference in the Smali pane to jump directly to its target class/method.
- **Apktool Framework Manager**: Install OEM/system `framework-res.apk` files from `ApkSpy → Install Apktool Framework...`.

## [v1.0.0] - 2026-12-30

### Added
- **Standalone Dark UI (`ApkSpy`)**: dnSpy-inspired dark theme, custom vector/ICO branding, bottom task progress bar, and **View Build Log** (`javac` / `d8` / `apktool` / `adb` output).
- **Java | Smali Patching Suite**:
  - Instant Smali operations: `Edit Const`, `Invert Branch`, `NOP`, `Force Return (True/False/Void)`, and direct Smali edits.
  - Context-aware **Inject Java...** (`SnippetInjector`) with `.method` parameter detection (`p0`, `p1`, ...) and automatic register relocation.
  - **Replace Method with Java...** to compile clean Java method bodies directly into target Smali methods.
  - **Patch Manager** with Active/Disabled toggles, before/after diffs, bottom-up hunk reapplication, selective Revert, and JSON Export/Import.
- **Multi-DEX & Fast DEX-Only (`-r`) Support**: Deterministic `smali_classesN/` resolution and verified Multi-DEX round-trip patching.
- **1-Click `Patch → Run → Logcat`**: Fast DEX-only rebuild, debug sign, `adb install -r`, launch, and filtered Logcat viewer.
- **Build & Sign Configurator**: Custom keystore selection, 1-click debug keystore generator, V1/V2/V3 signing, zipalign, `Make Debuggable`, `Trust User CA`, and ADB device deployment.
- **Compare APKs (`v1` vs `v2`)**: Diff classes/methods (`ADDED`/`REMOVED`/`MODIFIED`), `AndroidManifest.xml`, permissions, and exported components with side-by-side view.
- **RE Inspector & Real Smali XREFs**: Scan URLs, secrets, crypto/SSL, native `.so` strings, and exported components; resolve DEX XREFs from Smali.
- **Traffic Proxy (MITM) & AVD Manager**: Local HTTP/HTTPS intercept/modify/drop proxy and local Android emulator lifecycle management.
- **Per-APK Session Persistence (`.apkspy.json`)**: Auto-save and restore patches, breakpoints, RE Inspector filters, and open tabs.
- **1-Click `Copy Frida Hook` (`Ctrl+Shift+F`)**: Generate ready-to-paste Frida JS hooks with `.overload(...)` signatures from any Smali method.
- **1-Click SSL Pinning & Root/Emulator Bypass Presets**: Scan DEX for OkHttp `CertificatePinner`, `TrustManager`, `HostnameVerifier`, and root/emulator checks directly from `Patch Manager`.
- **Split APKs (`.apks` / `.xapk`)**: Extract, re-sign all splits, and deploy with `adb install-multiple`.
- **Native `.so` JNI Symbol Bridge**: Pure-Java ELF32/ELF64 `.dynsym` parser in `RE Inspector` mapping `Java_*` exports back to Java classes.
- **Colorized Diffs & Cross-Platform Launcher**: Green/red diff highlighting in `Compare APKs` and `Patch Manager`, plus `Launch.sh` for Linux/macOS and GitHub Release CI workflow.
- **Keyboard Shortcuts**: `Ctrl+Shift+B`, `Ctrl+Shift+R`, `Ctrl+Shift+J`, `Ctrl+Shift+M`, `Ctrl+Shift+E`, `Ctrl+Shift+F`, `Ctrl+Shift+X`.

<p align="center">
  <img src="docs/media/apkspy-logo.png" alt="ApkSpy Logo" width="88" />
</p>

<h1 align="center">ApkSpy — The AI-Native Android Reverse Engineering IDE</h1>

<p align="center">
  <strong>Analyze. Understand. Edit. Debug. Rebuild.</strong>
</p>

<p align="center">
  <a href="https://github.com/andreiminca/ApkSpy/actions/workflows/ci.yml"><img src="https://github.com/andreiminca/ApkSpy/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
  <a href="https://github.com/andreiminca/ApkSpy/actions/workflows/codeql.yml"><img src="https://github.com/andreiminca/ApkSpy/actions/workflows/codeql.yml/badge.svg" alt="CodeQL" /></a>
  <a href="https://github.com/andreiminca/ApkSpy/releases"><img src="https://img.shields.io/badge/release-v1.1.0--rc1-blue" alt="Release v1.1.0-rc1" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-orange" alt="License AGPL-3.0" /></a>
  <img src="https://img.shields.io/badge/platforms-Windows%20%7C%20Linux%20%7C%20macOS%20(exp)-lightgrey" alt="Supported Platforms" />
</p>

---

## 1. Overview
**ApkSpy** is an integrated desktop IDE and CLI/MCP toolkit for **authorized Android Reverse Engineering, APK Analysis, Java/Smali Patching, and Mobile Security Research**. Built on top of the JADX decompiler and Apktool/R8 (`d8` + `apksigner`) toolchain, ApkSpy unifies static analysis, visual graph exploration, isolated Java-to-Smali snippet compilation, APK diffing, JDWP debugging, and an AI-native Model Context Protocol (MCP) server inside a single workspace.

## 2. Authentic Screenshots
<p align="center">
  <img src="docs/media/apkspy-workspace.png" alt="ApkSpy Dark IDE Workspace" width="90%" />
</p>
<p align="center">
  <img src="docs/media/apkspy-workflow.gif" alt="ApkSpy Java to Smali Patching Workflow" width="90%" />
</p>

## 3. Key Capabilities
- **Synchronized Java | Smali Editor:** Side-by-side decompiled Java and editable Smali with cursor synchronization, `Ctrl+Click` Go-to-Definition on Dalvik references, and Multi-DEX class resolution (`smali/`, `smali_classes2/`, ...).
- **Java-to-Smali `SnippetInjector`:** Write clean Java snippets (or replace an entire method body) compiled via `javac` + `d8` + `baksmali`, automatically relocating registers and labels without full-project recompilation.
- **Interactive CFG & Call Graph (`CfgGraphDialog`):** Dark `Graphics2D` Control Flow Graph with zoom/pan, loop/catch edge coloring, click-to-jump Smali sync, DOT/SVG export, and Call Graph resolution (`STATIC_OR_DIRECT`, `VIRTUAL_OR_INTERFACE`, `REFLECTION_DYNAMIC`).
- **Semantic APK Diff (`ApkDiff` / `ApkDiffDialog`):** Compare two APK versions with `.line` cosmetic normalization, native `.so` change tracking, side-by-side highlighted Smali diff, and JSON/HTML export.
- **Security Scorecard (`InspectorDialog`):** `0–100` heuristic scorecard (Grade `A–D/F`), severity distribution bars, OWASP MASVS manifest checks + Smali security indicators, and JSON/SARIF 2.1.0 export.
- **AI-Native MCP Server (`McpServer`):** Stdio JSON-RPC 2.0 server running **read-only by default** (`method_cfg`, `call_graph`, `security_scorecard`, `snapshot_list`), with explicit `--allow-write` gating for `preview`, `apply`, `build`, and `snapshot_create`.
- **Runtime Debugging & Traffic Proxy:** Local ADB/AVD manager, JDWP live debugger, Frida Gadget `.so` injector, and local HTTPS MITM `TrafficProxy` for authorized test devices.

## 4. Quick Start
1. Launch **ApkSpy** (`ApkSpy.exe` on Windows or `./jadx-gui` from `:jadx-gui:installDist`).
2. Open **ApkSpy → Welcome & Diagnostics...** to verify JDK, Android SDK, and ADB detection.
3. Click **Explore Demo Project** to load the bundled `demo/sample.apk` without needing an external APK.
4. Click inside any method, inspect **CFG / Calls**, review **RE Inspector → Security Scorecard**, or run **Inject Java...** → **Patch → Run → Logcat**.

## 5. Download & Installation
- **Windows x64 Portable (`v1.1.0-rc1`):** Download `ApkSpy-v1.1.0-rc1-win-x64.zip` (includes bundled JBR runtime, JADX/Apktool libraries, `demo/sample.apk`, `SHA256SUMS.txt`, and `sbom.cdx.json`), verify `SHA256SUMS.txt`, extract, and run `ApkSpy.exe`.
  - *Note on Android SDK:* Google Android SDK binaries (`adb`, `d8`, `apksigner`, `android.jar`) are **not** bundled in the public archive. Offline decompilation, CFG/Call Graph, Semantic Diff, Security Scorecard, and read-only MCP work without Android SDK; install Android SDK (`ANDROID_HOME`) separately for Java snippet compilation, APK rebuild/signing, and ADB/emulator workflows.
  - *Note on Signing:* `ApkSpy.exe` is currently unsigned (no commercial Authenticode certificate); Windows SmartScreen may warn on first launch. Verify integrity via `SHA256SUMS.txt`.
- **Build from Source (Windows / Linux / macOS):**
  ```bash
  # Core & CLI tests
  ./gradlew :core:test :cli:test

  # Build GUI distribution
  cd upstream/jadx && ./gradlew :jadx-gui:installDist
  ```

## 6. System Requirements
- **Minimum:** 64-bit OS, 4 GB RAM (8 GB+ recommended for large Multi-DEX APKs), JDK 21+ (if building from source or compiling Java snippets without the bundled Windows runtime).
- **Optional (for Rebuild, ADB, Emulator):** Android SDK (`build-tools`, `platforms`, `platform-tools`), local AVD or authorized USB debugging device.

## 7. Feature Matrix & Validation Status
| Feature | Status | Notes |
| --- | --- | --- |
| Java/Smali Sync, `SnippetInjector`, Multi-DEX | **Verified** | Covered by `MultiDexPatchTest`, `JavaSmaliValidationTest`, `RealWorldCorpusTest` |
| Android Emulator E2E (`adb install`, `am start`, `logcat`) | **Verified (Windows)** | `AndroidRuntimeE2ETest` passed on `emulator-5554` (`sdk_gphone64_x86_64`) |
| Interactive CFG & Call Graph | **Verified** | `ControlFlowGraphBuilderTest`, `CallGraphBuilderTest`, `CfgGraphDialog` |
| Semantic APK Diff | **Verified** | `ApkDiffTest`, `ApkDiffDialog` (`.line` filtering, JSON/HTML export) |
| Security Scorecard & Analysis Rules | **Verified (Heuristic)** | `ManifestRiskAnalyzerTest`, `AnalysisRuleTest` — *not* an OWASP MASVS certification |
| MCP Server (`read-only` default) | **Verified** | `McpServerTest` (`method_cfg`, `call_graph`, `security_scorecard`, `snapshot_list`) |
| Project Snapshots (SHA-256) | **Verified** | `SnapshotManagerTest` |
| JDWP Live Debugger & HTTPS `TrafficProxy` | **Partially Verified** | `JdwpLiveTest` & `TrafficProxyTest` pass; requires authorized debuggable app / test CA |
| macOS Interactive GUI | **Experimental** | CI build added (`macos-latest`); interactive GUI tested on Windows 11 only |

## 8. Architecture
- **`core/`** (`dev.apkjadx.core`): `IngestionPipeline`, `SnippetInjector`, `PatchManager`, `ApkDiff`, `ControlFlowGraphBuilder`, `CallGraphBuilder`, `ManifestRiskAnalyzer`, `SecurityAnalysisRules`, `SnapshotManager`, `TrafficProxy`, `EnvironmentDiagnostics`, `UpdateChecker`.
- **`cli/`** (`dev.apkjadx.cli`): `McpServer` (JSON-RPC 2.0 stdio), CLI & desktop bridge checks.
- **`upstream/jadx/jadx-gui/`**: Swing IDE (`MainWindow`, `LinkedSmali`, `CfgGraphDialog`, `ApkDiffDialog`, `InspectorDialog`, `WelcomeDialog`, `PatchesDialog`, `EmulatorDialog`, `TrafficPanel`).

## 9. Supported Platforms
- **Windows 11 x64:** Primary tested desktop & portable `.exe` target.
- **Linux x64:** Verified via CI (`:core:test`, `:cli:test`, `:jadx-gui:installDist`); interactive GUI not tested in headless CI.
- **macOS:** Experimental (`gui-build` in CI); interactive GUI not yet verified on physical macOS hardware.

## 10. Known Limitations
See [KNOWN_LIMITATIONS.md](KNOWN_LIMITATIONS.md) for full details on `.registers` vs `.locals` inline splicing, `v16+` register limits, static reflection/JNI resolution bounds, unsigned Windows launcher status, and in-JVM plugin isolation.

## 11. Security & Responsible Use
- **Authorized Use Only:** ApkSpy is intended exclusively for analyzing applications you own or have explicit authorization to test.
- **Malicious APK Defenses:** Bounded ZIP extraction (ZIP-slip, drive/UNC paths, entry limits, byte limits), process timeouts, read-only MCP default, and 1 MB JSON-RPC request cap.
- **Vulnerability Reporting:** See [SECURITY.md](SECURITY.md) — please report security issues privately before public disclosure.

## 12. Licensing & Contributing
- **License:** ApkSpy additions are licensed under [AGPL-3.0-or-later](LICENSE); upstream JADX (`Apache-2.0`) and bundled tools (`Apktool`, `RSyntaxTextArea`, `Gson`) retain their respective licenses ([THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), [LICENSE_AUDIT.md](LICENSE_AUDIT.md)).
- **Contributing:** See [CONTRIBUTING.md](CONTRIBUTING.md), [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md), and [BETA_TEST_GUIDE.md](BETA_TEST_GUIDE.md).

## 13. Roadmap
- **v1.1.0-rc1 (Current):** Public Release Candidate, First-Run Welcome & Diagnostics, Demo Workspace, Opt-in Update Checker.
- **Next:** Windows Authenticode signing, Kotlin/JNI/Split-APK live emulator E2E expansion, and physical macOS/Linux GUI verification.

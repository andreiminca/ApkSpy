# ApkSpy v1.1.0-rc1 — AI-Native Android Reverse Engineering IDE

> **Pre-Release Notice:** This is a **release candidate (`v1.1.0-rc1`)** intended for evaluation and beta feedback.
> - The Windows executable (`ApkSpy.exe`) is **not Authenticode-signed**; Windows SmartScreen may display a warning. Verify integrity with `SHA256SUMS.txt`.
> - **macOS** and **Linux** interactive GUIs remain experimental / partially validated (verified via CI builds; interactive GUI tested on Windows 11).
> - The **Security Scorecard** is a static heuristic indicator and is **not** a security certification.
> - Some Android application configurations (e.g., Kotlin/JNI/Split-APK live emulator E2E) remain unverified.

## Product Overview
**ApkSpy** (`AGPL-3.0-or-later`) is an integrated desktop IDE and CLI/MCP toolkit built on JADX and Apktool for authorized Android Reverse Engineering, APK Analysis, Java/Smali Patching, and Mobile Security Research.

## Highlights
- **Java & Smali Editing:** Side-by-side synchronized Java | Smali editor, `Ctrl+Click` Go-to-Definition, Multi-DEX (`smali_classesN`), and isolated Java snippet compilation (`SnippetInjector` via `javac` + `d8` + `baksmali`).
- **Interactive Control Flow Graph & Call Graph:** Dark `Graphics2D` canvas with zoom/pan, loop/catch edge coloring, click-to-jump Smali sync, DOT/SVG export, and Call Graph resolution (`STATIC_OR_DIRECT`, `VIRTUAL_OR_INTERFACE`, `REFLECTION_DYNAMIC`).
- **Semantic APK Diff:** `.line` cosmetic normalization, native `.so` tracking, side-by-side highlighted Smali diff, and JSON/HTML export.
- **Security Scorecard:** `0–100` static heuristic score (Grade `A–D/F`), severity bars, OWASP MASVS manifest + Smali checks, and JSON/SARIF 2.1.0 export.
- **Runtime Debugging & Snapshots:** ADB/AVD manager, JDWP live debugger, Frida Gadget `.so` injector, local HTTPS `TrafficProxy`, and SHA-256 verified `SnapshotManager`.
- **AI-Native MCP Integration:** Read-only by default (`method_cfg`, `call_graph`, `security_scorecard`, `snapshot_list`), with `--allow-write` gating for modifications.
- **First-Run Welcome & Demo Workspace:** Built-in `demo/sample.apk` (**Explore Demo Project**), `EnvironmentDiagnostics`, and opt-in HTTPS `UpdateChecker`.

## Installation & System Requirements
- **Windows x64 Portable (`ApkSpy-v1.1.0-rc1-win-x64.zip`):** Extract and launch `ApkSpy.exe`. Includes bundled JetBrains Runtime (`runtime/`), JADX/Apktool libraries (`lib/`), `demo/sample.apk`, `SHA256SUMS.txt`, and CycloneDX `sbom.cdx.json`.
- **External Android SDK:** Google Android SDK binaries (`adb`, `d8`, `apksigner`, `android.jar`) are **not** bundled in the public archive. Offline decompilation, CFG/Call Graph, Semantic Diff, Security Scorecard, and read-only MCP work out of the box; install Android SDK (`ANDROID_HOME`) separately for Java snippet compilation, APK rebuild/signing, and ADB/emulator workflows.

## Download Verification & Beta Feedback
- Verify `ApkSpy-v1.1.0-rc1-win-x64.zip` against `ApkSpy-v1.1.0-rc1-win-x64.zip.sha256` and `SHA256SUMS.txt`.
- Report issues using `BETA_TEST_GUIDE.md` and `FEEDBACK_TEMPLATE.md`.

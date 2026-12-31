# ApkSpy v1.2.0 — AI-Native Android Reverse Engineering IDE

> **Release Notes & Disclosures (`v1.2.0`):**
> - The Windows executable (`ApkSpy.exe`) is **not Authenticode-signed**; Windows SmartScreen may display a warning. Verify integrity with `SHA256SUMS.txt`.
> - **macOS** and **Linux** interactive GUIs remain experimental / partially validated (verified via CI builds; interactive GUI tested on Windows 11).
> - The **Security Scorecard** (including ClamAV signature scanning) is a static heuristic indicator and is **not** a security certification.
> - Some Android application configurations (e.g., Kotlin/JNI/Split-APK live emulator E2E) remain unverified.

## What's New in v1.2.0
- **Phantom Class Generator (`PhantomJarBuilder`):** Automatically synthesizes `.class` skeletons from decoded Smali via ASM 9.8 so **Inject Java...** and **Replace Method...** can reference app-internal and obfuscated classes directly.
- **Register Read/Write Highlighting & Inline `EXPR`:** Click any Dalvik register (`v*` / `p*`) in `LinkedSmali` to highlight writes vs reads, or type `EXPR <java>;` lines directly in Smali and expand with **Expand EXPR**.
- **Bytecode & Constant Pattern Search:** New **Bytecode Search** tab in `InspectorDialog` supporting `OPCODE_REGEX`, `NUMERIC_CONSTANT`, and `CALL_SITE` queries across Multi-DEX Smali.
- **ProGuard / Tiny v2 Mappings, `Simplify` & `Ctrl+G` Quick Jump:** Parse ProGuard/Tiny mappings, strip redundant `nop`/fallthrough `goto` instructions, and jump to any class with `Ctrl+G`.
- **ClamAV Android Signature Sync & Scorecard Integration:** Automatically syncs Android `.ndb`/`.hdb` signatures on startup and surfaces any detections as `CRITICAL` findings in **Security Scorecard**.

## Installation & Download Verification
- **Windows x64 Portable (`ApkSpy-v1.2.0-win-x64.zip`):** Extract and launch `ApkSpy.exe`. Includes bundled JetBrains Runtime, JADX/Apktool libraries, `demo/sample.apk`, `SHA256SUMS.txt`, and CycloneDX `sbom.cdx.json`.
- **External Android SDK:** Google Android SDK binaries (`adb`, `d8`, `apksigner`, `android.jar`) are **not** bundled; install Android SDK (`ANDROID_HOME`) separately for Java snippet compilation, APK rebuild/signing, and ADB/emulator workflows.
- Verify `ApkSpy-v1.2.0-win-x64.zip` against `ApkSpy-v1.2.0-win-x64.zip.sha256` and `SHA256SUMS.txt`.

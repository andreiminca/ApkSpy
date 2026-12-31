# ApkSpy v1.2.1 — AI-Native Android Reverse Engineering IDE

> **Release Notes & Disclosures (`v1.2.1`):**
> - The Windows executable (`ApkSpy.exe`) is **not Authenticode-signed**; Windows SmartScreen may display a warning. Verify integrity with `SHA256SUMS.txt`.
> - **macOS** and **Linux** interactive GUIs remain experimental / partially validated (verified via CI builds; interactive GUI tested on Windows 11).
> - The **Security Scorecard** (including ClamAV signature scanning) is a static heuristic indicator and is **not** a security certification.
> - Some Android application configurations (e.g., Kotlin/JNI/Split-APK live emulator E2E) remain unverified.

## What's New in v1.2.1
- **ClamAV `.cvd` Support & 14,100+ Official Android Signatures:** Syncs Android `.hdb`/`.ndb` signatures extracted from ClamAV `daily.cvd` / `main.cvd` on startup, plus local `.cvd` support, surfacing detections as `CRITICAL` findings in **Security Scorecard**.
- **Immediate `PhantomJar` & `Bytecode Search`:** Works directly from `JadxDecompiler` on any opened APK/DEX without requiring a prior `Build & Sign` step.
- **ProGuard / Tiny v2 Mapping Application:** Applies imported mappings directly to the JADX project (`RenameMappingsGui`) and reopens with renamed classes/methods/fields.
- **Live Method Override (Frida) & `Ctrl+G` Method Jump:** Generate live Frida return overrides from `LinkedSmali` (`Live Override...`) and jump directly to classes or methods with `Ctrl+G`.
- **First-Run `WelcomeDialog`:** Opens automatically on launch with **Explore Demo Project**, **Environment Diagnostics**, and **Opt-in Update Check**.

## Installation & Download Verification
- **Windows x64 Portable (`ApkSpy-v1.2.1-win-x64.zip`):** Extract and launch `ApkSpy.exe`. Includes bundled JetBrains Runtime, JADX/Apktool libraries, `demo/sample.apk`, `SHA256SUMS.txt`, and CycloneDX `sbom.cdx.json`.
- **External Android SDK:** Google Android SDK binaries (`adb`, `d8`, `apksigner`, `android.jar`) are **not** bundled; install Android SDK (`ANDROID_HOME`) separately for Java snippet compilation, APK rebuild/signing, and ADB/emulator workflows.
- Verify `ApkSpy-v1.2.1-win-x64.zip` against `ApkSpy-v1.2.1-win-x64.zip.sha256` and `SHA256SUMS.txt`.

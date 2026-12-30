# Clean Installation Test Report (`CLEAN_INSTALL_TEST_REPORT.md`)

## Automated Clean-Room Packaging & Bundled Checks
- **Package Build:** `standalone/package.ps1 -Destination "release/ApkSpy-rc" -ZipOut "release/ApkSpy-v1.1.0-rc1-win-x64.zip"` succeeded (`exit 0`).
- **Bundled Assets Verified:** `ApkSpy.exe` (`1.1.0.0`), `runtime/bin/javaw.exe`, `lib/*.jar`, `tools/sdk/*`, `demo/sample.apk`, `LICENSE`, `NOTICE`, `Apktool-LICENSE.md`, `SHA256SUMS.txt`, `sbom.cdx.json`.
- **Checksum Verification:** All entries in `SHA256SUMS.txt` and `ApkSpy-v1.1.0-rc1-win-x64.zip.sha256` match `Get-FileHash -Algorithm SHA256`.

## Isolated Clean Sandbox / VM Interactive Walkthrough Status: **BLOCKED (No Windows Sandbox / Clean VM Infrastructure Available in Session)**
The current Windows 11 host has Android Studio and JDK installed. Full 14-step interactive verification on a **fresh Windows Sandbox / VM without developer tooling** (including Unicode/space directory path launch and missing-SDK interactive UX) must be executed manually before final GA:
1. Extract `ApkSpy-v1.1.0-rc1-win-x64.zip` into `C:\Temp\ApkSpy Тest 1\`.
2. Verify `ApkSpy.exe` starts using only `runtime\bin\javaw.exe` (with global `JAVA_HOME` & `ANDROID_HOME` absent).
3. Open **ApkSpy → Welcome & Diagnostics...** and click **Explore Demo Project**.
4. Verify Java/Smali editor, **CFG / Calls**, **RE Inspector → Security Scorecard**, session save/restore, and close/reopen.

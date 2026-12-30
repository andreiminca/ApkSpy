ApkSpy v1.1.0-rc1  |  Windows x64 Portable

1. Extract the entire archive to a folder and run ApkSpy.exe (or drag-and-drop an APK onto ApkSpy.exe).
2. Keep ApkSpy.exe alongside runtime/, lib/, tools/, and demo/. No separate Java installation is required.
3. Open ApkSpy -> Welcome & Diagnostics... -> Explore Demo Project to try demo/sample.apk immediately.

Included in this distribution:
- ApkSpy.exe (unsigned Windows launcher; verify integrity with SHA256SUMS.txt)
- JetBrains Runtime (runtime/, GPL-2.0 with Classpath Exception)
- JADX, Apktool, ApkSpy Core/CLI, and third-party JARs (see LICENSE, NOTICE, THIRD_PARTY_NOTICES.md)
- Built-in demo APK (demo/sample.apk) and CycloneDX SBOM (sbom.cdx.json)

External Android SDK (Not Bundled):
- Google Android SDK binaries (adb, d8, apksigner, android.jar) are NOT redistributed in this archive.
- Offline decompilation, Java/Smali navigation, CFG & Call Graph, Semantic Diff, Security Scorecard, and read-only MCP work without Android SDK.
- For Java snippet compilation, APK rebuilding/signing, and ADB/emulator debugging, install Android SDK / Android Studio and set ANDROID_HOME (detected automatically by Welcome & Diagnostics).

See KNOWN_LIMITATIONS.md before production or security-critical use.

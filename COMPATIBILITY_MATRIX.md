# Compatibility Matrix

| Component / Platform | Status | Notes |
|---|---|---|
| **Windows 10/11 (x64)** | Verified | Full standalone `ApkSpy.exe`, `:core:test`, `:cli:test`, `:jadx-gui:installDist` |
| **Ubuntu Linux (x64)** | CI Verified | `:core:test`, `:cli:test`, `:jadx-gui:installDist` verified on `ubuntu-latest` (JDK 21, SDK 35); `Launch.sh` provided |
| **macOS** | Experimental | Core/CLI/GUI Gradle builds are cross-platform (`Launch.sh`), not interactively tested on macOS hardware |
| **JDK** | 17 – 25 | Tested on JDK 21 (CI) and JDK 25.0.4.1 (Windows JBR) |
| **Android SDK** | Build-Tools 35/36, Platforms 35/37 | Required for `d8.jar`, `apksigner.jar`, `zipalign`, `android.jar`, `adb` |
| **APK Types** | Single-DEX, Multi-DEX (`classes2.dex`+), Split APKs (`.apks`/`.xapk`) | Verified in automated tests |

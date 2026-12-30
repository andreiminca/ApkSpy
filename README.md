<p align="center">
  <img src="docs/media/apkspy-logo.png" alt="ApkSpy Logo" width="90" />
</p>

<h1 align="center">ApkSpy</h1>

<p align="center">
  <strong>Android Reverse Engineering, Live Patching, Debugging &amp; Traffic Interception — Unified.</strong>
</p>

<p align="center">
  <a href="https://github.com/andreiminca/ApkSpy/releases/tag/v1.0.0"><img src="https://img.shields.io/badge/Download-v1.0.0%20(Win%20x64)-38bdf8?style=for-the-badge" alt="Download v1.0.0" /></a>
  <a href="https://github.com/andreiminca/ApkSpy/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/andreiminca/ApkSpy/ci.yml?branch=main&style=for-the-badge&label=CI" alt="CI Status" /></a>
  <a href="https://github.com/andreiminca/ApkSpy/releases"><img src="https://img.shields.io/github/downloads/andreiminca/ApkSpy/total?style=for-the-badge&color=0ea5e9" alt="Downloads" /></a>
  <a href="https://github.com/andreiminca/ApkSpy/stargazers"><img src="https://img.shields.io/github/stars/andreiminca/ApkSpy?style=for-the-badge&color=eab308" alt="Stars" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-AGPLv3%20%2B%20Commercial-22c55e?style=for-the-badge" alt="License" /></a>
</p>

<p align="center">
  <a href="https://github.com/andreiminca/ApkSpy/releases/tag/v1.0.0">Download Windows x64</a> &bull;
  <a href="#key-capabilities">Capabilities</a> &bull;
  <a href="#quickstart">Quickstart</a> &bull;
  <a href="#keyboard-shortcuts">Shortcuts</a> &bull;
  <a href="#building-from-source">Build from Source</a>
</p>

---

<p align="center">
  <img src="docs/media/apkspy-workspace.png" alt="ApkSpy Workspace" width="100%" />
</p>

---

## Overview

**ApkSpy** is a standalone, offline-first desktop suite for Android security researchers and mobile engineers. Built on top of [JADX](https://github.com/skylot/jadx) and [Apktool](https://github.com/iBotPeaches/Apktool), it brings decompilation, live Java-to-Smali patching, Multi-DEX rebuilding, JDWP debugging, HTTPS traffic interception, and binary inspection together in one cohesive dark workspace.

Instead of switching between separate decompilers, Smali editors, build scripts, signing tools, and proxy windows, ApkSpy handles the full cycle—from static analysis to running patched code on a device—in a single workflow.

<p align="center">
  <img src="docs/media/apkspy-workflow.gif" alt="ApkSpy Patching Workflow" width="100%" />
</p>

---

## Key Capabilities

- **Live Java & Smali Patching**
  - Synchronized side-by-side **Java | Smali** view with instant instruction edits (`Edit Const`, `Invert Branch`, `NOP`, `Force Return`).
  - **Inject Java (`Ctrl+Shift+J`)** and **Replace Method (`Ctrl+Shift+M`)**: write clean Java referencing existing method parameters (`p0`, `p1`, `p2`...); ApkSpy compiles via `javac + d8 + baksmali`, relocates registers, and splices cleanly into Dalvik Smali.
  - Real DEX-level **Find XREFs (`Ctrl+Shift+X`)** and **`Ctrl+Click` Go-to-Definition** on Smali class/method references across the entire APK.

- **Multi-DEX, Split APKs & 1-Click Deployment**
  - Deterministic `smali_classesN/` resolution and **Fast DEX-only (`-r`)** rebuilds for large Multi-DEX applications.
  - **`Patch → Run → Logcat` (`Ctrl+Shift+R`)**: rebuilds, signs, installs via `adb install -r`, launches the app, and opens a filtered Logcat viewer in one action.
  - **Split APKs (`.apks` / `.xapk`)**: extract, re-sign all splits with a single keystore, and deploy via `adb install-multiple`.
  - **Apktool Framework Manager**: install system `framework-res.apk` packages for OEM/system APKs.
  - **Patch Manager**: toggle patches Active/Disabled, review colorized diffs, revert individual edits, or import/export patch sets as JSON.

- **Bypass, Hooking & Traffic Control**
  - **SSL Pinning & Root Bypass Presets**: scan DEX classes for `CertificatePinner`, `TrustManager`, `HostnameVerifier`, and root/emulator checks and apply bypasses in one click.
  - **Copy Frida Hook (`Ctrl+Shift+F`)**: generate ready-to-paste Frida JavaScript hooks with exact `.overload(...)` signatures from any method.
  - **Inject Frida Gadget (`.so`)**: bundle `libfrida-gadget.so` for non-rooted devices, patch `<clinit>` with `System.loadLibrary("frida-gadget")`, and configure Manifest permissions automatically.
  - **Local HTTPS MITM Proxy**: intercept, inspect, modify, or drop live requests and responses, paired with 1-click `Make Debuggable` and `Trust User CA` manifest patching.

- **Deep Inspection, Diffing & Debugging**
  - **Compare APKs (`v1` vs `v2`)**: inspect added, removed, and modified classes, methods, `AndroidManifest.xml` changes, permissions, and exported components side-by-side.
  - **RE Inspector, OWASP MASVS & Native `.so` JNI Bridge**: locate hardcoded URLs, keys, crypto APIs, exported attack surface, OWASP MASVS manifest risks, and ELF `.dynsym` `Java_*` exports with jump-to-class navigation.
  - **Command Palette (`Ctrl+Shift+P`)**: instant keyboard-driven access to all ApkSpy tools and workflows.
  - **JDWP Debugger & AVD Manager**: step line-by-line, inspect/edit live Dalvik registers, and manage local Android emulators and snapshots.
  - **Persistent Workspaces**: patches, breakpoints, inspector filters, and open tabs are automatically saved per APK (`.apkspy.json`).

---

## Quickstart

1. Download **`ApkSpy-v1.0.0-win-x64.zip`** from [**Releases**](https://github.com/andreiminca/ApkSpy/releases/tag/v1.0.0), extract it, and run **`ApkSpy.exe`**.
2. Open an `.apk` file and toggle **`Java | Smali`** at the bottom of any class tab.
3. Apply a patch (`Ctrl+Shift+J` / `Ctrl+Shift+M` / `Ctrl+Shift+E` or **Patches → SSL / Root Bypass...**).
4. Press **`Ctrl+Shift+R`** to rebuild, sign, install on your connected device or emulator, and view live Logcat output.

### Keyboard Shortcuts

| Shortcut | Scope | Action |
|---|---|---|
| `Ctrl+Shift+P` | Global | **Command Palette** (quick-launch any ApkSpy tool) |
| `Ctrl+Shift+B` | Global | **Build & Sign** APK (custom keystore / V1–V3 / Debuggable / Trust CA) |
| `Ctrl+Shift+R` | Global | **Patch → Run → Logcat** (Fast DEX-only deploy) |
| `Ctrl+Shift+J` | Smali Editor | **Inject Java Snippet** at current line |
| `Ctrl+Shift+M` | Smali Editor | **Replace Method with Java** |
| `Ctrl+Shift+E` | Smali Editor | **Edit Constant** (String / Number) |
| `Ctrl+Shift+F` | Smali Editor | **Copy Frida Hook** to clipboard |
| `Ctrl+Shift+X` | Smali Editor | **Find XREFs in APK** |

---

## Building from Source

**Requirements:** JDK 17+ (`JAVA_HOME` with `javac` & `keytool`) and Android SDK (`ANDROID_HOME` / `ANDROID_SDK_ROOT` with `build-tools`, `platforms`, `platform-tools`).

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :core:test
.\Launch.cmd   # or ./Launch.sh on Linux/macOS
```

---

## Responsible Use

ApkSpy is intended strictly for **authorized security research, debugging, and educational analysis** of Android applications you own or have explicit permission to test.

## License

Dual-licensed under **GNU AGPLv3** (open-source) and a **Commercial License** (for proprietary or closed-source use). See [LICENSE](LICENSE), [COMMERCIAL_LICENSE.md](COMMERCIAL_LICENSE.md), and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

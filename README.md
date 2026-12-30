<p align="center">
  <img src="docs/media/apkspy-logo.png" alt="ApkSpy Logo" width="92" />
</p>

<h1 align="center">ApkSpy</h1>

<p align="center">
  <strong>Decompile. Patch in Java. Debug Live. Intercept HTTPS. Deploy in 1 Click.</strong><br/>
  The all-in-one offline Android Reverse Engineering &amp; Live Patching IDE built on <a href="https://github.com/skylot/jadx">JADX</a> and <a href="https://github.com/iBotPeaches/Apktool">Apktool</a>.
</p>

<p align="center">
  <a href="https://github.com/andreiminca/ApkSpy/releases"><img src="https://img.shields.io/badge/release-v1.0.0-38bdf8?style=for-the-badge" alt="Release v1.0.0" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPLv3%20%2B%20Commercial-22c55e?style=for-the-badge" alt="License" /></a>
  <img src="https://img.shields.io/badge/platform-Windows%20x64%20%7C%20Linux%20%7C%20macOS-64748b?style=for-the-badge" alt="Platform" />
  <img src="https://img.shields.io/badge/DEX-Multi--DEX%20Ready-a855f7?style=for-the-badge" alt="Multi-DEX" />
</p>

<p align="center">
  <a href="https://github.com/andreiminca/ApkSpy/releases">Download Windows x64 (`ApkSpy.exe`)</a> &bull;
  <a href="#why-apkspy">Why ApkSpy?</a> &bull;
  <a href="#quickstart">Quickstart</a> &bull;
  <a href="#keyboard-shortcuts">Shortcuts</a> &bull;
  <a href="#building-from-source">Build from Source</a>
</p>

---

<p align="center">
  <img src="docs/media/apkspy-workspace.png" alt="ApkSpy — Synchronized Java & Smali Workspace" width="100%" />
</p>

<p align="center">
  <img src="docs/media/apkspy-workflow.gif" alt="ApkSpy 4-Step Patching Workflow" width="100%" />
</p>

---

## Why ApkSpy?

Manual Android patching usually means juggling 5 separate tools (`jadx-gui`, `apktool`, `javac`, `d8`, `zipalign`, `apksigner`, `adb`, `Burp`, `Frida`). **ApkSpy** unifies the entire reverse-engineering loop into one fast, offline desktop suite:

| Capability | Plain JADX | Manual Apktool + Smali | **ApkSpy** |
|---|---|---|---|
| Synchronized Java & Smali side-by-side | Read-only | Manual | **Live linked & editable** |
| Inject clean Java / Replace entire method | No | Write raw Smali by hand | **`javac + d8 + baksmali` in 1 click** |
| Multi-DEX (`classes2.dex`+) Fast `-r` rebuild | No | Manual folder tracking | **Automatic `smali_classesN/`** |
| Patch Manager (Toggle, Diff, Revert, JSON) | No | No | **Built-in with colorized diffs** |
| 1-Click SSL Pinning / Root Bypass & Frida Hook | No | Manual | **Instant presets + `Ctrl+Shift+F`** |
| HTTPS MITM Proxy + `Trust User CA` patching | No | External Burp setup | **Built-in Burp-style proxy** |
| JDWP Debugger (breakpoints, live registers) | Basic | No | **Integrated step/register editor** |
| APK Diff (`v1` vs `v2`) + Native `.so` JNI bridge | No | External tools | **Built-in ELF `.dynsym` & APK Diff** |

---

## Core Features

- **Synchronized `Java | Smali` Patching**: Click any line to sync Java and Smali. Instantly apply `Edit Const`, `Invert Branch`, `NOP`, `Force Return (True/False/Void)`, or edit Smali directly.
- **Context-Aware Java Snippet Injector (`Ctrl+Shift+J`) & Replace Method (`Ctrl+Shift+M`)**: Write clean Java referencing existing `.method` parameters (`p0`, `p1`, `p2`...); ApkSpy compiles with `javac + d8`, relocates registers, and splices cleanly into Dalvik Smali.
- **1-Click `Patch → Run → Logcat` (`Ctrl+Shift+R`)**: Fast DEX-only (`-r`) rebuild, sign, `adb install -r`, launch app, and open a filtered Logcat viewer in one action.
- **1-Click `Copy Frida Hook` (`Ctrl+Shift+F`)**: Right-click any method to copy a ready-to-paste Frida JS hook with exact `.overload(...)` types and return-value logging.
- **1-Click SSL Pinning & Root Bypass Presets**: Scan DEX classes in **Patches → SSL / Root Bypass...** for OkHttp `CertificatePinner`, `TrustManager`, `HostnameVerifier`, and root/emulator checks.
- **Split APKs (`.apks` / `.xapk`) Support**: Extract, re-sign all splits with the same keystore, and deploy via `adb install-multiple`.
- **Local Traffic Proxy (HTTPS MITM)**: Intercept, inspect, modify, or drop live app requests/responses, with one-click `Make Debuggable` + `Trust User CA` manifest patching.
- **RE Inspector & Native `.so` JNI Bridge**: Scan URLs, API keys/secrets, crypto/SSL APIs, native `.so` strings, exported components, and ELF `.dynsym` `Java_*` symbols (double-click to jump to the Java class).
- **Compare APKs (`v1` vs `v2`)**: Diff added/removed/modified classes, methods, `AndroidManifest.xml`, permissions, and exported components with colorized side-by-side views.
- **AVD Manager & Auto-Saved Workspaces**: Start/stop local Android emulators & snapshots, and auto-save patches, breakpoints, inspector filters, and open tabs to `<apk>.apkspy.json`.

---

## Quickstart

1. **Download** `ApkSpy-v1.0.0-win-x64.zip` from [**Releases**](https://github.com/andreiminca/ApkSpy/releases), extract it, and run **`ApkSpy.exe`** (or build from source below).
2. Open any `.apk` and toggle **`Java | Smali`** at the bottom of a class tab.
3. Patch using **`Inject Java...` (`Ctrl+Shift+J`)**, **`Replace Method...` (`Ctrl+Shift+M`)**, **`Edit Const` (`Ctrl+Shift+E`)**, or **`Copy Frida Hook` (`Ctrl+Shift+F`)**.
4. Hit **`Patch → Run → Logcat` (`Ctrl+Shift+R`)** to rebuild, sign, install on ADB, and watch live logs.

### Keyboard Shortcuts

| Shortcut | Scope | Action |
|---|---|---|
| `Ctrl+Shift+B` | Global | **Build & Sign** APK (custom keystore / V1-V3 / debuggable / Trust CA) |
| `Ctrl+Shift+R` | Global | **Patch → Run → Logcat** (1-click Fast DEX-only deploy) |
| `Ctrl+Shift+J` | Smali Editor | **Inject Java Snippet** at current line |
| `Ctrl+Shift+M` | Smali Editor | **Replace Method with Java** |
| `Ctrl+Shift+E` | Smali Editor | **Edit Constant** (String / Number) |
| `Ctrl+Shift+F` | Smali Editor | **Copy Frida Hook** (JS snippet to clipboard) |
| `Ctrl+Shift+X` | Smali Editor | **Find XREFs in APK** |

---

## Requirements & Building from Source

- **JDK 17+** (`JAVA_HOME` pointing to a full JDK with `javac` & `keytool`, e.g. Android Studio JBR or JDK 21)
- **Android SDK** (`ANDROID_HOME` / `ANDROID_SDK_ROOT`) with `build-tools`, `platforms`, and `platform-tools` (`adb`)

```powershell
# 1. Point JAVA_HOME to your JDK
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'

# 2. Run core unit & integration tests (Multi-DEX, ApkDiff, Frida, Bypass, Split APK, ELF JNI)
.\gradlew.bat :core:test

# 3. Launch from source (Windows / Linux / macOS)
.\Launch.cmd   # or ./Launch.sh on Linux/macOS
```

---

## Project Structure

```text
core/                 Patching engine, SnippetInjector, PatchManager, ApkDiff, SessionState, TrafficProxy, EmulatorManager
cli/                  Headless CLI & MCP server entrypoint
standalone/           Windows launcher (Launcher.cs), icons, and package.ps1
sample/               Multi-DEX sample Android fixture for integration tests
tools/                External Apktool JAR
```

---

## Responsible Use

ApkSpy is built strictly for **authorized security research, reverse engineering, debugging, and educational analysis** of Android applications you own or have explicit permission to test.

## License

Dual-licensed under **GNU AGPLv3** (open-source) and a **Commercial License** (for proprietary/closed-source use). See [LICENSE](LICENSE), [COMMERCIAL_LICENSE.md](COMMERCIAL_LICENSE.md), and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

<p align="center">
  If ApkSpy saves you time during Android reverse engineering, consider giving it a <strong>Star</strong>!
</p>

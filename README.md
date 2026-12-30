<p align="center">
  <img src="docs/media/apkspy-logo.png" alt="ApkSpy Logo" width="96" />
</p>

<h1 align="center">ApkSpy</h1>

<p align="center">
  <strong>JADX lets you read Android apps. ApkSpy lets you rewrite, debug, and intercept them — without ever leaving the IDE.</strong>
</p>

<p align="center">
  <a href="https://github.com/andreiminca/ApkSpy/releases/tag/v1.0.0"><img src="https://img.shields.io/badge/release-v1.0.0-38bdf8?style=for-the-badge" alt="Release v1.0.0" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPLv3%20%2B%20Commercial-22c55e?style=for-the-badge" alt="License" /></a>
  <img src="https://img.shields.io/badge/Windows%20x64-Standalone%20EXE-0ea5e9?style=for-the-badge" alt="Windows x64" />
  <img src="https://img.shields.io/badge/Multi--DEX-Fast%20--r%20Rebuild-a855f7?style=for-the-badge" alt="Multi-DEX" />
</p>

<p align="center">
  <a href="https://github.com/andreiminca/ApkSpy/releases/tag/v1.0.0">Download Windows x64 (`ApkSpy.exe`)</a> &bull;
  <a href="#the-problem-we-solved">The Story</a> &bull;
  <a href="#jadx-vs-apkspy">JADX vs. ApkSpy</a> &bull;
  <a href="#what-you-can-do">Features</a> &bull;
  <a href="#quickstart">Quickstart</a>
</p>

---

<p align="center">
  <img src="docs/media/apkspy-workspace.png" alt="ApkSpy Dark UI — Synchronized Java & Smali IDE" width="100%" />
</p>

---

## The Problem We Solved

Every Android reverse engineer knows the **context-switch tax**:

You open **JADX** to understand what a method does. It's read-only. So you drop to a terminal, run `apktool d`, hunt for the right `smali_classesN/` folder, count Dalvik registers (`v0`, `p1`) by hand so you don't corrupt locals, patch raw Smali instructions, rebuild the entire APK, `zipalign`, `apksigner`, `adb install -r`, open `logcat`, and separately configure **Burp** + `network_security_config.xml` just to see one HTTPS request.

**Fifteen minutes of ceremony for a three-line experiment.**

**ApkSpy** ends that loop. Built directly on top of [JADX](https://github.com/skylot/jadx) and [Apktool](https://github.com/iBotPeaches/Apktool) inside a custom **dnSpy-inspired dark workspace**, ApkSpy turns static decompilation into a **live reverse-engineering workstation**: read Java, inject Java or patch Smali, bypass SSL pinning, generate Frida hooks, diff APK versions, intercept HTTPS traffic, debug Dalvik registers, and deploy to your device in a single click.

<p align="center">
  <img src="docs/media/apkspy-workflow.gif" alt="ApkSpy 4-Step Patching Workflow" width="100%" />
</p>

---

## JADX vs. ApkSpy

JADX is the gold standard for **reading** Android bytecode. **ApkSpy** keeps everything you love about JADX — and builds the entire **modify, bypass, intercept, and deploy** pipeline around it:

| Workflow Step | Plain JADX | Manual Apktool + CLI | **ApkSpy** |
|---|---|---|---|
| **Java & Smali Navigation** | Read-only tabs | Text editor grep | **Live synchronized `Java \| Smali` split** |
| **Editing Logic** | Not supported | Hand-written Smali & manual register math | **Write Java (`Inject Java` / `Replace Method`)** — auto-compiled via `javac + d8 + baksmali` |
| **Quick Instruction Edits** | Not supported | Edit `.smali` manually | **Instant `Edit Const`, `Invert Branch`, `NOP`, `Force Return`** |
| **Multi-DEX (`classes2.dex`+)** | View only | Track `smali_classesN/` manually | **Deterministic `smali_classesN/` + Fast DEX-only (`-r`) rebuild** |
| **Undo / Diff / Manage Edits** | None | `git diff` on decoded folder | **Built-in Patch Manager** (Toggle, Colorized Diff, Revert, JSON Import/Export) |
| **SSL Pinning & Root Bypass** | Manual search | Patch methods one by one | **1-Click Bypass Presets** (`CertificatePinner`, `TrustManager`, `su`/root checks) |
| **Dynamic Hooking** | Write Frida script from scratch | Write Frida script from scratch | **1-Click `Copy Frida Hook` (`Ctrl+Shift+F`)** with exact `.overload(...)` |
| **HTTPS Traffic Inspection** | None | External Burp + manual CA manifest edit | **Built-in MITM Proxy + 1-click `Make Debuggable` & `Trust User CA`** |
| **Split APKs (`.apks` / `.xapk`)** | Read only | Manual extract + re-sign each split | **Extract, re-sign all splits, and `adb install-multiple`** |
| **Version Comparison** | None | Manual diffing | **Compare APKs (`v1` vs `v2`)** — classes, methods, Manifest, permissions |
| **Native `.so` Analysis** | None | External `readelf` / Ghidra | **Built-in ELF `.dynsym` JNI bridge** (`Java_*` -> jump to Java class) |
| **Workspace Continuity** | `.jadx` project only | None | **Auto-saved `.apkspy.json`** (patches, breakpoints, filters, open tabs) |

---

## What You Can Do

### 1. Write Java, Patch Dalvik (`Ctrl+Shift+J` / `Ctrl+Shift+M`)
Stop translating Java ideas into Smali registers in your head.
- **Inject Java Snippet (`Ctrl+Shift+J`)**: Click any Smali line, write clean Java referencing the method's real parameters (`p0`/`this`, `p1`, `p2`...), and let ApkSpy compile with `javac + d8`, relocate registers without clobbering locals, and splice cleanly into Smali.
- **Replace Method with Java (`Ctrl+Shift+M`)**: Rewrite an entire method body in Java and replace only that method in `.smali` — even inside `classes2.dex` / `smali_classesN/`.
- **Instant Smali Actions**: `Edit Const` (`Ctrl+Shift+E`), `Invert Branch` (`if-eqz` <-> `if-nez`), `NOP`, `Force Return True / False / Void`, and real DEX-level `Find XREFs in APK` (`Ctrl+Shift+X`).

### 2. Bypass & Hook in Seconds
- **SSL Pinning & Root Bypass Presets**: Open **Patches → SSL / Root Bypass...** to scan all DEX classes for OkHttp `CertificatePinner`, `X509TrustManager`, `HostnameVerifier`, `isRooted`, and `su` checks, and patch them in one click.
- **Copy Frida Hook (`Ctrl+Shift+F`)**: Right-click any method to copy a ready-to-run Frida JavaScript hook with `.overload(...)` types and return-value logging.

### 3. Build, Sign & Deploy in 1 Click (`Ctrl+Shift+R`)
- **`Patch → Run → Logcat` (`Ctrl+Shift+R`)**: Runs a **Fast DEX-only (`-r`)** rebuild, signs with `zipalign` + `apksigner`, installs via `adb install -r`, launches the app, and opens a filtered Logcat viewer.
- **Full Build & Sign Configurator (`Ctrl+Shift+B`)**: Choose custom `.jks`/`.p12` keystores or generate a debug keystore in one click, toggle V1/V2/V3 signatures, `Make Debuggable`, `Trust User CA`, and inspect complete tool output anytime via **View Build Log**.
- **Split APKs (`.apks` / `.xapk`)**: Extract, re-sign every split with the same key, and install via `adb install-multiple`.

### 4. Inspect, Diff & Intercept
- **Traffic Proxy (HTTPS MITM)**: Pause, inspect, edit, or drop HTTP/HTTPS packets live — just like Burp, built right into your RE workspace.
- **Compare APKs (`v1` vs `v2`)**: Instantly see what changed between two app releases — added/removed/modified classes & methods, `AndroidManifest.xml`, permissions, and exported components with red/green side-by-side diffs.
- **RE Inspector & Native `.so` JNI Bridge**: Hunt down hardcoded URLs, API keys/secrets, crypto/SSL calls, exported attack surface, and ELF `.dynsym` `Java_*` exports with double-click navigation.
- **JDWP Debugger & AVD Manager**: Step line-by-line, inspect/edit live Dalvik registers, and manage local Android emulators & snapshots.

---

## Quickstart

1. **Download** [`ApkSpy-v1.0.0-win-x64.zip`](https://github.com/andreiminca/ApkSpy/releases/tag/v1.0.0), extract the `ApkSpy` folder, and launch **`ApkSpy.exe`**.
2. Open any `.apk` and toggle **`Java | Smali`** at the bottom of a class tab.
3. Make an edit (`Inject Java...`, `Replace Method...`, `Edit Const`, or **Patches → SSL / Root Bypass...**).
4. Press **`Ctrl+Shift+R`** (**`Patch → Run → Logcat`**) to rebuild, sign, install on your connected device/emulator, and watch live logs.

### Keyboard Shortcuts

| Shortcut | Scope | Action |
|---|---|---|
| `Ctrl+Shift+B` | Global | **Build & Sign** APK (custom keystore / V1–V3 / Debuggable / Trust CA) |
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

# 2. Run the full core test suite (Multi-DEX, ApkDiff, Frida, Bypass, Split APK, ELF JNI)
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
  <strong>If ApkSpy saved you hours of manual Smali patching, drop a Star to support the project!</strong>
</p>

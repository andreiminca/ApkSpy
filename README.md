<p align="center">
  <img src="docs/media/apkspy-logo.png" alt="ApkSpy Logo" width="84" />
</p>

<h1 align="center">ApkSpy</h1>

<p align="center">
  <strong>Offline Android Reverse Engineering, Live Java/Smali Patching, JDWP Debugging &amp; MITM Proxy Suite</strong><br/>
  Built on <a href="https://github.com/skylot/jadx">JADX</a> and <a href="https://github.com/iBotPeaches/Apktool">Apktool</a> &bull; Dual-Licensed: <strong>AGPLv3 + Commercial</strong>
</p>

<p align="center">
  <img src="docs/media/apkspy-workspace.png" alt="ApkSpy Dark UI — Synchronized Java and Smali Editor" width="100%" />
</p>

<p align="center">
  <img src="docs/media/apkspy-workflow.gif" alt="ApkSpy 4-Step Patching Workflow" width="100%" />
</p>

**ApkSpy** is an offline-first Android reverse-engineering, live patching, and debugging desktop suite built on top of [JADX](https://github.com/skylot/jadx) and [Apktool](https://github.com/iBotPeaches/Apktool). It combines Java/Smali side-by-side inspection, instant Dalvik instruction patching, Java snippet injection (`javac` + `d8` + `baksmali`), Multi-DEX Fast DEX-only rebuilds, JDWP debugging, a local MITM Traffic Proxy, an AVD Manager, APK Diff, and an RE Attack-Surface Inspector in a dark dnSpy-inspired UI.

---

## Key Features

- **Side-by-Side Java | Smali & Instant Patching**: Synchronized Java/Smali view with `Edit Const`, `Invert Branch`, `NOP`, `Force Return (True/False/Void)`, and direct Smali edits.
- **Context-Aware Java Snippet Injector & Replace Method**: Inject clean Java code at any Smali line (auto-detecting `.method` parameters `p0`, `p1`, `p2`... and relocating registers) or replace an entire method body with Java.
- **Patch Manager**: Track all edits per class/method with before/after diffs, toggle Active/Disabled, bottom-up hunk reapplication, Revert, and JSON Export/Import.
- **Multi-DEX & Fast DEX-Only (`-r`) Rebuilds**: Resolves `smali/` vs `smali_classesN/` deterministically and rebuilds/signs with `zipalign` + `apksigner` (V1/V2/V3) + custom or quick-generated keystores.
- **1-Click `Patch → Run → Logcat`**: Fast DEX-only rebuild, debug sign, `adb install -r`, launch, and filtered Logcat viewer.
- **JDWP Debugger**: Line-by-line stepping, breakpoints, stack frames, and live Dalvik register inspection/editing.
- **Local Traffic Proxy (MITM)**: Intercept, inspect, modify, or drop HTTP/HTTPS requests/responses (with optional `Trust User CA` + `Make Debuggable` manifest patching).
- **1-Click `Copy Frida Hook` (`Ctrl+Shift+F`)**: Right-click any Java/Smali method to copy a ready-to-run Frida JS hook with exact `.overload(...)` types and return-value logging.
- **1-Click SSL Pinning & Root Bypass Presets**: Scan DEX classes in **Patch Manager → SSL / Root Bypass...** for OkHttp `CertificatePinner`, `TrustManager`, `HostnameVerifier`, and root/emulator checks and apply instant Smali bypasses.
- **Split APKs (`.apks` / `.xapk`) Support**: Extract, re-sign all splits with the same keystore, and install via `adb install-multiple`.
- **RE Inspector & Native `.so` JNI Bridge**: Scan URLs, secrets/keys, crypto/SSL APIs, native `.so` strings, ELF `.dynsym` `Java_*` JNI exports (with jump-to-Java-class), and exported components.
- **Compare APKs (`v1` vs `v2`)**: Structural diff of added/removed/modified classes and methods, `AndroidManifest.xml`, permissions, and exported components with colorized side-by-side diff view.
- **AVD Manager & Session Workspace**: List/start/stop local Android emulators and snapshots, plus automatic per-APK session saving (`<apk>.apkspy.json`) for patches, breakpoints, inspector filters, and open tabs.

---

## Requirements

- **JDK 17+** (tested with Android Studio JBR / JDK 21–25; `JAVA_HOME` pointing to a full JDK with `javac` and `keytool`)
- **Android SDK** (`ANDROID_HOME` or `ANDROID_SDK_ROOT`) with:
  - `build-tools` (e.g. `36.0.0` — `d8.jar`, `apksigner.jar`, `zipalign`)
  - `platforms` (e.g. `android-35` / `android-37.0` — `android.jar`)
  - `platform-tools` (`adb`)
  - Optional: `emulator` & system images for AVD Manager / live device tests
- **OS**: Windows 10/11 (x64) for `ApkSpy.exe` standalone packaging; core Java modules build cross-platform.

---

## Building from Source

```powershell
# 1. Point JAVA_HOME to your JDK (e.g. Android Studio JBR)
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'

# 2. Build & test core engine
.\gradlew.bat :core:test

# 3. Build desktop GUI distribution
pushd upstream\jadx
.\gradlew.bat :jadx-gui:installDist
popd

# 4. Launch from source (Windows / Linux / macOS)
.\Launch.cmd   # or ./Launch.sh on Linux/macOS

# 5. (Optional) Package standalone Windows distribution (release/ApkSpy/ApkSpy.exe)
.\standalone\package.ps1
```

---

## Quickstart

1. Launch **ApkSpy** (`Launch.cmd` or `release\ApkSpy\ApkSpy.exe`) and open an `.apk` file.
2. Open any class and toggle **Java | Smali** in the bottom bar to view synchronized Java and Smali.
3. Right-click in the Smali pane (or use the toolbar/shortcuts) to **Inject Java...**, **Replace Method...**, **Edit Const**, **Invert Branch**, **NOP**, or **Find XREFs in APK...**.
4. Review/toggle your edits in **Patches** (`Patch Manager`), or click **Patch → Run → Logcat** (`Ctrl+Shift+R`) to rebuild, sign, install, launch, and watch logs on a connected device/emulator.
5. Use **Build & Sign** (`Ctrl+Shift+B`) for custom keystores, `Make Debuggable`, `Trust User CA`, and `Fast DEX-only (-r)` options.

### Keyboard Shortcuts

| Shortcut | Scope | Action |
|---|---|---|
| `Ctrl+Shift+B` | Global | **Build & Sign** APK |
| `Ctrl+Shift+R` | Global | **Patch → Run → Logcat** (1-click deploy) |
| `Ctrl+Shift+J` | Smali Editor | **Inject Java Snippet** at current line |
| `Ctrl+Shift+M` | Smali Editor | **Replace Method with Java** |
| `Ctrl+Shift+E` | Smali Editor | **Edit Constant** (String / Number) |
| `Ctrl+Shift+F` | Smali Editor | **Copy Frida Hook** (JS snippet to clipboard) |
| `Ctrl+Shift+X` | Smali Editor | **Find XREFs in APK** |

---

## Project Structure

```text
core/                 Core patching, SnippetInjector, PatchManager, ApkDiff, SessionState, TrafficProxy, EmulatorManager
cli/                  Headless CLI & MCP server entrypoint
standalone/           Windows launcher (Launcher.cs), icons, and package.ps1
upstream/jadx/        JADX GUI integration (LinkedSmali, InlinePatches, BuildDialog, ApkDiffDialog, etc.)
sample/               Multi-DEX sample Android fixture for integration tests
tools/                External Apktool JAR (not bundled in git history for SDK tools)
```

---

## Responsible Use

ApkSpy is intended strictly for **authorized security research, reverse engineering, debugging, and educational analysis** of Android applications you own or have explicit permission to test. You are solely responsible for complying with applicable laws and software licenses.

---

## License

Dual-licensed under the **GNU Affero General Public License v3.0 (AGPLv3)** and a **Commercial License** (for proprietary/closed-source use). See [LICENSE](LICENSE), [COMMERCIAL_LICENSE.md](COMMERCIAL_LICENSE.md), and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

# Third-Party Notices & Redistribution Policy

ApkSpy is dual-licensed under the **GNU Affero General Public License v3.0 (AGPLv3)** (see [LICENSE](LICENSE)) and a **Commercial License** (see [COMMERCIAL_LICENSE.md](COMMERCIAL_LICENSE.md)).
This document lists the third-party libraries, upstream projects, and external tools used by ApkSpy, along with their permissive licenses (compatible with AGPLv3) and redistribution notes.

---

## 1. Gradle Dependencies (`:core` & `:cli`)

| Component | Version | License | Copyright / Upstream |
|---|---|---|---|
| `io.github.skylot:jadx-core` | 1.5.6 | Apache-2.0 | Copyright (c) Skylot / JADX contributors |
| `io.github.skylot:jadx-dex-input` | 1.5.6 | Apache-2.0 | Copyright (c) Skylot / JADX contributors |
| `com.android.tools.smali:smali-baksmali` | 3.0.9 | BSD-3-Clause | Copyright (c) Google / smali contributors |
| `com.android.tools.smali:smali-dexlib2` | 3.0.9 | BSD-3-Clause | Copyright (c) Google / smali contributors |
| `org.ow2.asm:asm` | 9.8 | BSD-3-Clause | Copyright (c) INRIA, France Telecom |
| `com.google.code.gson:gson` | 2.14.0 | Apache-2.0 | Copyright (c) Google Inc. |
| `com.fifesoft:rsyntaxtextarea` | 3.6.0 | BSD-3-Clause | Copyright (c) Robert Futrell |
| `io.github.java-diff-utils:java-diff-utils` | 4.15 | Apache-2.0 | Copyright (c) java-diff-utils contributors |
| `org.junit.jupiter:junit-jupiter` (test only) | 5.11.4 | EPL-2.0 | Copyright (c) JUnit Team |

### Upstream GUI (`upstream/jadx`)
- **JADX GUI (`jadx-gui`)**: Apache-2.0 (`https://github.com/skylot/jadx`)
- Uses FlatLaf (Apache-2.0), FlatLaf Extras / SVG (Apache-2.0), SLF4J (MIT), Logback (EPL-1.0 / LGPL-2.1 dual-licensed — selected under EPL-1.0).

---

## 2. External Tools & Binaries

| Tool | License | Redistribution / Repository Policy |
|---|---|---|
| **Apktool** (`tools/apktool.jar`, v3.0.3) | Apache-2.0 | Compatible with Apache-2.0. Large binary (~15 MB); prefer hosting as a release asset or downloading in CI rather than keeping binaries in Git history. |
| **Android SDK Build-Tools** (`d8.jar`, `apksigner.jar`, `zipalign.exe`) | Apache-2.0 / Android SDK License | **Do NOT commit to Git.** Resolved from local `ANDROID_HOME` / `ANDROID_SDK_ROOT` or bundled only into local `release/` builds. |
| **Android SDK Platform** (`android.jar`) | Android Software Development Kit License Agreement (Proprietary) | **Do NOT redistribute in Git.** Must be provided by the user's local Android SDK installation. |
| **Android SDK Platform-Tools & Emulator** (`adb.exe`, `AdbWinApi.dll`, `AdbWinUsbApi.dll`, `emulator.exe`) | Android SDK License (Proprietary) | **Do NOT redistribute in Git.** Invoked from the user's local Android SDK. |
| **JetBrains Runtime / OpenJDK (`jbr`)** | GPLv2 with Classpath Exception (`GPL-2.0-with-classpath-exception`) | **Do NOT commit to Git.** Only bundled locally into `release/ApkSpy/runtime/` by `standalone/package.ps1` (excluded via `.gitignore`). |

---

## 3. License Compliance Summary

- **No GPL/AGPL dependencies** are linked in `:core` or `:cli` Gradle configurations.
- **LGPL/EPL dual-licensed** transitive dependencies (e.g., Logback in upstream `jadx-gui`) are used under **EPL-1.0**.
- Proprietary Android SDK binaries (`android.jar`, `adb.exe`, `emulator.exe`, etc.) and the GPLv2+CPE Java runtime (`runtime/`) are **excluded from source control** via `.gitignore` (`release/`, `*.apk`).

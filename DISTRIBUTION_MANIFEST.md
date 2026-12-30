# Distribution Manifest (`DISTRIBUTION_MANIFEST.md`) — `v1.1.0-rc1`

## Portable Windows x64 Package (`release/ApkSpy-rc` / `ApkSpy-v1.1.0-rc1-win-x64.zip`)
| Component | Source / Purpose | License | Notes |
| --- | --- | --- | --- |
| `ApkSpy.exe` (`1.1.0.0`, `35,840 B`) | Windows native launcher (`standalone/Launcher.cs`) | `AGPL-3.0-or-later` | Unsigned (no Authenticode cert); verify via `SHA256SUMS.txt` |
| `lib/*.jar` | JADX (`jadx-gui`, `jadx-core`, plugins), `apktool`, `core`, `cli`, `FlatLaf`, `RSyntaxTextArea`, `Gson` | `Apache-2.0` / `AGPL-3.0` / `BSD-3-Clause` | Integrity recorded in `SHA256SUMS.txt` and `sbom.cdx.json` |
| `runtime/` | Bundled JetBrains Runtime (`JBR` JDK 21/25) | `GPL-2.0-with-Classpath-Exception` | Enables zero-prerequisite launch & `javac` snippet compilation |
| `tools/sdk/` | `android.jar`, `d8.jar`, `apksigner.jar`, `zipalign.exe`, `adb.exe` | Android SDK License | See `LICENSE_AUDIT.md` regarding commercial SDK redistribution |
| `demo/sample.apk` | Built-in demonstration APK | `AGPL-3.0-or-later` | Self-built demo app for **Explore Demo Project** |
| `LICENSE`, `NOTICE`, `Apktool-LICENSE.md`, `ApkSpy.md` | Legal & attribution notices | — | Required upstream notices preserved |
| `SHA256SUMS.txt`, `sbom.cdx.json` | Integrity manifest & CycloneDX 1.5 SBOM | — | `SHA256SUMS.txt` excludes itself |

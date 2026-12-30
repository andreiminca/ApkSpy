# License & Commercial Readiness Audit (`LICENSE_AUDIT.md`)

## Repository Licensing Summary
- **ApkSpy Core / CLI / Additions:** Licensed under `AGPL-3.0-or-later` (`LICENSE`), with commercial dual-licensing inquiries noted in `README.md`.
- **Upstream JADX (`upstream/jadx`):** Licensed under **Apache License 2.0** (`upstream/jadx/LICENSE`, `NOTICE`). All upstream copyright notices and Apache-2.0 attributions must be preserved on redistribution.
- **Bundled Tools & Libraries:**
  - `Apktool` (`Apktool-LICENSE.md`, Apache 2.0)
  - `smali` / `baksmali`, `d8`, `apksigner`, `zipalign` (Apache 2.0 / Android SDK terms — check Android SDK redistribution terms before bundling SDK binaries in commercial installers)
  - `RSyntaxTextArea` (BSD-3-Clause), `Gson` (Apache 2.0), `FlatLaf` (Apache 2.0).

## Commercial Readiness & Legal Review Items
- **No Relicensing of Third-Party Components:** ApkSpy cannot relicense Apache-2.0 upstream JADX/Apktool code as proprietary. Commercial distribution of ApkSpy's own AGPL-3.0 modules requires ensuring all contributors sign a CLA or retaining sole copyright on ApkSpy-authored files, while continuing to comply with Apache-2.0 notice/attribution obligations.
- **Android SDK Binaries (`android.jar`, `adb.exe`, `d8.jar`, `apksigner.jar`):** Redistribution in `standalone/package.ps1` relies on local Android SDK tools. Legal review is recommended before commercial redistribution of pre-packaged Google Android SDK binaries vs. downloading on user setup.
- **Status:** Requires formal legal counsel sign-off prior to commercial sales; open-source `AGPL-3.0` + `Apache-2.0` notices are intact (`LICENSE`, `NOTICE`, `Apktool-LICENSE.md`).

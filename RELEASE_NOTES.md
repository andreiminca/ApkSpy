# ApkSpy v1.1.0-rc1 — Release Notes

**Baseline Commit:** `456bcfd` + Phase 5 hardening  
**Target Version:** `v1.1.0-rc1` (next after `v1.0.0` / `v1.1.0` draft)

## Highlights
- **Java/Smali Engine Hardening:** Dalvik 4-bit register boundary validation (`v16+` guard), CRLF/LF normalization in `SnippetInjector.spliceIntoClass`, `.annotation` block skipping in `extractRunMethod`, wide-register (`J`/`D`) parameter tracking, and atomic failure on `.registers` methods.
- **Interactive CFG & Call Graph Viewer:** `CfgGraphDialog` with dark `Graphics2D` canvas, layered basic-block layout, zoom/pan, click-to-jump Smali sync, DOT/SVG export, and Call Graph resolution (`STATIC_OR_DIRECT`, `VIRTUAL_OR_INTERFACE`, `REFLECTION_DYNAMIC`).
- **Semantic APK Diff:** `ApkDiff` `.line` normalization, `cosmeticOnly` filtering, native `.so` tracking, and JSON/HTML export in `ApkDiffDialog`.
- **Security Scorecard:** `InspectorDialog` `Security Scorecard` tab (`0–100` score, Grade `A–D/F`, severity bars, Manifest OWASP MASVS + Smali indicators, JSON/SARIF export).
- **AI-Native MCP Workspace:** Read-only by default (`method_cfg`, `call_graph`, `security_scorecard`, `snapshot_list`) with `--allow-write` gating for `preview`, `apply`, `build`, `snapshot_create`, 1 MB request cap, and stderr audit logging.
- **Real Android Emulator Validation:** Verified end-to-end `Import -> Decompile -> Patch -> Rebuild -> Sign -> adb install -r -> am start -> logcat/pidof` on `emulator-5554` (`sdk_gphone64_x86_64`).
- **Release Packaging:** `Launcher.cs` updated to `1.1.0.0` with `AssemblyCompany`/`AssemblyProduct` metadata and `SHA256SUMS.txt` generation in `standalone/package.ps1`.

# Commercial Strategy (`COMMERCIAL_STRATEGY.md`)

## Open-Core & Dual-Licensing Model (Subject to Legal Counsel Review)
- **Community Edition (`AGPL-3.0-or-later`):** Full IDE, Java/Smali `SnippetInjector`, Interactive CFG & Call Graph, Semantic APK Diff, Security Scorecard, and read-only-by-default MCP server remain free and open-source under AGPL-3.0 without telemetry, DRM, or artificial feature crippleware.
- **Commercial Licensing:** For organizations unable to comply with AGPL-3.0 network/redistribution copyleft terms, dual-licensing of ApkSpy-authored modules (requires contributor CLA / sole copyright ownership on ApkSpy code).
- **Services & Enterprise Support:**
  - Priority bug fixes, SLA support, custom `AnalysisRule` development, and private MCP/CI integration consulting.
  - Authorized mobile security research & reverse engineering training.

## Legal Constraints & Dependencies
1. **Upstream JADX & Apktool (`Apache-2.0`):** Cannot be relicensed; all `LICENSE` and `NOTICE` files must be preserved in every distribution.
2. **Android SDK Tools (`d8`, `apksigner`, `adb`, `android.jar`):** Redistribution in standalone bundles must be reviewed against Google's Android SDK License Agreement before commercial sale (alternative: user-guided SDK download on first run).
3. **No DRM / Telemetry:** ApkSpy does not include online activation, DRM, or telemetry.

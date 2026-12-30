# Community Launch Materials (`COMMUNITY_LAUNCH.md`) — Tailored Drafts for Owner Approval

> **Policy:** Tailored per community (no identical mass-posting, no exaggerated claims, no unverified certifications). **Not published automatically** — awaiting owner approval.

## 1. Hacker News (`Show HN`)
**Title:** `Show HN: ApkSpy – Open-source Android reverse engineering IDE with Java-to-Smali patching and MCP`
We built **ApkSpy** (`AGPL-3.0-or-later`, built on Apache-2.0 JADX and Apktool) to unify a workflow that normally requires switching across 4–5 tools: reading decompiled Java, inspecting Control Flow & Call Graphs, patching Smali via isolated `javac + d8 + baksmali` snippets (`SnippetInjector`), comparing APKs semantically (`.line` normalization), and exposing read-only analysis tools over stdio MCP (`method_cfg`, `call_graph`, `security_scorecard`).
- **Validated:** Local & Windows/Ubuntu/macOS CI builds, `RealWorldCorpusTest`, and live Android emulator E2E (`adb install` + `am start` + `logcat`).
- **Limitations:** `v1.1.0-rc1` is a release candidate; `ApkSpy.exe` is unsigned (SHA-256 + CycloneDX SBOM provided); macOS/Linux GUIs need physical testing; Android SDK (`ANDROID_HOME`) is user-installed for rebuilds.
- **Download & Website:** https://andreiminca.github.io/ApkSpy/ | https://github.com/andreiminca/ApkSpy/releases/tag/v1.1.0-rc1

## 2. Reddit — `r/ReverseEngineering`
**Title:** `ApkSpy v1.1.0-rc1: Open-source Android RE IDE combining JADX, Java-to-Smali SnippetInjector, CFG/Call Graph, and Semantic APK Diff`
Focuses on the **Java | Smali** engine: `SnippetInjector` compiles isolated Java against `android.jar` (`javac` + `d8` + `baksmali`), relocates registers (`v16+` guard), skips `.annotation` blocks, and bumps `.locals` without full-APK recompilation, alongside a `Graphics2D` CFG/Call Graph viewer and `ApkDiff` (filtering `.line` noise and tracking native `.so` changes). Looking for feedback from Android reversers via `BETA_TEST_GUIDE.md`.

## 3. Reddit — `r/androiddev`
**Title:** `ApkSpy v1.1.0-rc1 (AGPL-3.0): Inspect your own release APKs with Semantic Diff, Security Scorecard, and CFG`
Focuses on **authorized APK auditing & release verification**: compare `v1` vs `v2` APKs (`Hide Cosmetic .line Diffs`), review OWASP MASVS manifest + Smali heuristic indicators (`Security Scorecard`, JSON/SARIF export — heuristic only, not a certification), and inspect Multi-DEX dependencies.

## 4. XDA Developers
**Title:** `[Tool][Windows][Open Source] ApkSpy v1.1.0-rc1 — Java/Smali Patching IDE, Semantic Diff & ADB/AVD Integration`
Highlights the portable Windows x64 package (`ApkSpy.exe` + bundled JetBrains Runtime + `demo/sample.apk`), `Ctrl+Click` Smali navigation, **Explore Demo Project**, and **Patch → Run → Logcat** (using user's local `ANDROID_HOME` / ADB). Clearly notes unsigned `.exe` + SmartScreen warning + `SHA256SUMS.txt`.

## 5. LinkedIn
**Post:** Introducing **ApkSpy `v1.1.0-rc1`** — *The AI-Native Android Reverse Engineering IDE (Analyze. Understand. Edit. Debug. Rebuild.)*
Designed for authorized mobile security research, AppSec teams, and Android engineers. Combines JADX decompilation, Java-to-Smali patching, interactive CFG/Call Graphs, Semantic APK Diff, JSON/SARIF Security Scorecards, and read-only-by-default MCP integration. Open-source (`AGPL-3.0`), zero telemetry. Website: https://andreiminca.github.io/ApkSpy/

## 6. GitHub Discussions
**Title:** `Welcome to ApkSpy v1.1.0-rc1 Beta Testing!`
Links directly to `BETA_TEST_GUIDE.md`, `FEEDBACK_TEMPLATE.md`, `KNOWN_LIMITATIONS.md`, and `ROADMAP.md` (`v1.1.0` GA acceptance criteria).

## 7. Mobile Security Research Communities
Highlights `ManifestRiskAnalyzer` + `SecurityAnalysisRules`, SARIF 2.1.0 export, local HTTPS `TrafficProxy`, Frida Gadget `.so` injection, and explicit separation of static heuristic indicators from formal OWASP MASVS certification.

## 8. MCP & AI-Assisted Development Communities
Highlights `McpServer` (`stdio` JSON-RPC 2.0, **read-only by default**): `method_cfg`, `call_graph`, `security_scorecard`, `snapshot_list`, 1 MB request cap, stderr audit log, and `--allow-write` gating for `preview`/`apply`/`build`/`snapshot_create`.

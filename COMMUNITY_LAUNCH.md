# Community Launch Materials (`COMMUNITY_LAUNCH.md`) — Drafts for Owner Approval

> **Note:** Drafted in English for owner review. Not published automatically.

## 1. GitHub Announcement / Discussion
**Title:** ApkSpy v1.1.0-rc1 — The AI-Native Android Reverse Engineering IDE
We are releasing **ApkSpy `v1.1.0-rc1`** for public beta testing and feedback. Built on JADX and Apktool, ApkSpy integrates synchronized Java | Smali editing, isolated Java snippet compilation (`SnippetInjector`), an interactive `Graphics2D` Control Flow Graph & Call Graph viewer, Semantic APK Diff, a heuristic `0–100` Security Scorecard (JSON/SARIF), and a read-only-by-default MCP server (`method_cfg`, `call_graph`, `security_scorecard`) inside one workspace.
- Windows x64 portable ZIP (`ApkSpy-v1.1.0-rc1-win-x64.zip`) includes JetBrains Runtime + built-in demo APK (`demo/sample.apk`); Android SDK (`ANDROID_HOME`) is optional and detected from your local setup.
- Please review `KNOWN_LIMITATIONS.md` (the Windows `.exe` is unsigned and macOS/Linux GUIs remain experimental/partially validated).

## 2. Hacker News (`Show HN`)
**Title:** Show HN: ApkSpy – Open-source Android reverse engineering IDE with Java-to-Smali patching and MCP
We built ApkSpy (`AGPL-3.0`, on top of Apache-2.0 JADX and Apktool) to unify the loop between reading decompiled Java, inspecting Control Flow / Call Graphs, patching Smali via isolated `javac + d8` snippets, comparing APKs semantically, and exposing read-only analysis tools to AI agents over MCP. Feedback on `v1.1.0-rc1` is welcome via `BETA_TEST_GUIDE.md`.

## 3. Reddit (`r/androiddev`, `r/ReverseEngineering`, `r/netsec`) / XDA / LinkedIn
**ApkSpy v1.1.0-rc1 (Release Candidate)** — *Analyze. Understand. Edit. Debug. Rebuild.*
One desktop workspace combining JADX decompilation, synchronized Smali editing, Java-to-Smali `SnippetInjector`, Semantic APK Diff (filtering `.line` noise), Interactive CFG/Call Graph, OWASP MASVS + Smali Security Scorecard, JDWP debugging, and MCP integration. Built for authorized security research and reverse engineering. Looking for beta testers on Windows, Linux, and macOS!

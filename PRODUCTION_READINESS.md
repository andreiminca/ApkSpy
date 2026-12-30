# Production Readiness & Final Quality Gates (`PRODUCTION_READINESS.md`)

| Gate | Status | Evidence |
| --- | --- | --- |
| Baseline & CI / CodeQL | **PASS** | `456bcfd` clean; `CI 52847949193` & `CodeQL 52847949161` green; 0 open alerts |
| Core & CLI Automated Suites | **PASS** | `:core:test` & `:cli:test` passed (`BUILD SUCCESSFUL`) |
| Android Emulator Runtime E2E | **PASS** | `AndroidRuntimeE2ETest` passed on `emulator-5554` (`RUNTIME_OK`, 0 `VerifyError`/`ClassNotFoundException`) |
| Java/Smali Engine & Corpus | **PASS** | `JavaSmaliValidationTest` + `RealWorldCorpusTest` passed (CRLF fix + `.annotation` skip verified) |
| Graph, Diff, Scorecard, MCP | **PASS** | `CallGraphBuilderTest`, `ControlFlowGraphBuilderTest`, `ApkDiffTest`, `McpServerTest`, `CfgGraphDialog`, `InspectorDialog` |
| Windows Standalone Packaging | **PASS** | `release/ApkSpy-rc/ApkSpy.exe` (`1.1.0.0`, `35,840 B`) + `SHA256SUMS.txt` generated |
| Windows Authenticode Signing | **BLOCKED** | No commercial code-signing certificate present; binary is unsigned with SHA-256 checksums |
| macOS / Linux Interactive GUI | **NOT TESTED** | Built via `:jadx-gui:installDist` on Linux CI; macOS CI matrix added, interactive GUI tested on Windows only |
| Commercial Legal Sign-Off | **PARTIAL** | `LICENSE_AUDIT.md` completed; formal counsel review needed for SDK binary redistribution & CLA |

## Recommendation: **CONDITIONAL GO (Open-Source v1.1.0-rc1) / NO-GO (Commercial Binary Release until Code-Signing Cert & Legal Sign-Off)**
- Ready for **open-source `v1.1.0-rc1` pre-release** with `SHA256SUMS.txt` and `KNOWN_LIMITATIONS.md` disclosed.
- Hold commercial/enterprise distribution until Windows Authenticode signing and Android SDK redistribution legal review are complete.

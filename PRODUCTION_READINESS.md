# Production Readiness & Final Quality Gates (`PRODUCTION_READINESS.md`)

| Criterion | Status | Evidence | Remaining Risk | Release Blocking |
| --- | --- | --- | --- | --- |
| Core & CLI Tests (Local `--rerun-tasks`) | **PASS** | `42 PASSED, 0 FAILED, 1 SKIPPED` (`AndroidRuntimeE2ETest` needs booted emulator) | Low | NO |
| Android Emulator Runtime E2E | **PASS** | `AndroidRuntimeE2ETest` passed on `emulator-5554` (`RUNTIME_OK`, 0 `VerifyError`) | Kotlin/JNI/Split live E2E not yet run | NO |
| Windows CI (`core-test`) Fix | **PASS (Pending CI)** | `EmulatorManagerTest` fixed (`WINDOWS_CI_ROOT_CAUSE.md`); verifying in CI push | Must confirm green in CI matrix | **YES** (until CI green) |
| CodeQL & Open Security Alerts | **PASS** | `CodeQL 52851254968` green, `0` open alerts (`#1` fixed) | Low | NO |
| Packaging, SHA-256 & SBOM | **PASS** | `ApkSpy-v1.1.0-rc1-win-x64.zip` (`213,079,722 B`), `SHA256SUMS.txt`, `sbom.cdx.json` | Unsigned `.exe` | NO (for open-source RC) |
| Windows Authenticode Signing | **BLOCKED** | No commercial EV/OV cert available | SmartScreen warning on Windows | NO (for open-source RC) / **YES** (Commercial) |
| Clean Sandbox / VM Install | **BLOCKED** | No clean Windows Sandbox/VM in session (`CLEAN_INSTALL_TEST_REPORT.md`) | Manual clean-VM test needed | NO (for RC) / **YES** (GA) |
| Commercial Legal / SDK Review | **PARTIAL** | `LICENSE_AUDIT.md`, `COMMERCIAL_STRATEGY.md` | Counsel sign-off on SDK binaries | NO (for AGPL RC) / **YES** (Commercial) |

## Decision: **CONDITIONAL GO — Public Release Candidate (`v1.1.0-rc1`)** once the pushed `windows-latest` CI matrix job confirms green.

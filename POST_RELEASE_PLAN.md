# Post-Release Monitoring Plan (`POST_RELEASE_PLAN.md`)

## Triage & Severity Classification (`v1.1.0-rc` Series)
Feature freeze remains active for the `v1.1.0-rc` series. Only regression, security, packaging, or compatibility fixes are accepted into `v1.1.0-rc2` (if warranted); new features go to `ROADMAP.md`.

| Priority | Scope | Target Action |
| --- | --- | --- |
| **P0** | Security vulnerabilities, data loss, corrupted APK output, critical crash | Immediate triage, private security handling (`SECURITY.md`), hotfix in `v1.1.0-rc2` |
| **P1** | Core workflow failure (`SnippetInjector`, `ApkDiff`, `CfgGraphDialog`, install/launch failure) | Reproduce via `FEEDBACK_TEMPLATE.md`, add regression test, fix before `v1.1.0` GA |
| **P2** | Compatibility issues (OEM APKs, specific Android API levels, HiDPI edge cases) | Document in `KNOWN_LIMITATIONS.md` or schedule targeted fix |
| **P3** | UX polish and feature requests | Label `enhancement` / `good first issue` and defer to post-`v1.1.0` roadmap |

## Intake Channels
- **Bug / Crash / Install / Compatibility:** GitHub Issues using `.github/ISSUE_TEMPLATE/bug_report.md` & `BETA_TEST_GUIDE.md`.
- **Security Vulnerabilities:** Private reporting per `SECURITY.md` (do not disclose exploits publicly before a patch is available).

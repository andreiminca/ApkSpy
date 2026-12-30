# Stable Release Acceptance Checklist (`v1.1.0` GA)

The stable `v1.1.0` release may be recommended **only** after every item below is satisfied:

- [x] Full CI matrix (`core-test` Ubuntu/Windows, `gui-build` Ubuntu/Windows/macOS) + `CodeQL` green on final commit.
- [x] Zero open critical/high security alerts in GitHub Code Scanning.
- [x] Public archive excludes non-redistributable Google Android SDK binaries (`tools/sdk/` removed).
- [x] Known limitations documented transparently (`KNOWN_LIMITATIONS.md`).
- [ ] Independent clean Windows Sandbox / VM interactive installation & launch test completed (**BLOCKED** in current environment).
- [ ] Sufficient independent beta feedback collected via `BETA_TEST_GUIDE.md` & `FEEDBACK_TEMPLATE.md` (`0` reports yet).
- [ ] Regression tests added for any P0/P1 issues discovered during `v1.1.0-rc` beta testing.
- [ ] Optional: Windows Authenticode code-signing certificate & legal counsel sign-off for commercial distribution.

# Public Launch Plan (`PUBLIC_LAUNCH_PLAN.md`)

## 1. Release Target
- **Version:** `v1.1.0-rc1` (Public Pre-Release / Release Candidate)
- **Repository:** `https://github.com/andreiminca/ApkSpy`
- **Artifacts:** `ApkSpy-v1.1.0-rc1-win-x64.zip` + `SHA256SUMS.txt` (generated from `release/ApkSpy-rc`, total portable package includes bundled JBR runtime + Android SDK build-tools + `demo/sample.apk`).

## 2. Launch Channels (Drafts — Do Not Auto-Publish Without Owner Approval)
1. **GitHub Release (`v1.1.0-rc1`):** Pre-release tag with `RELEASE_NOTES.md`, `SHA256SUMS.txt`, and `KNOWN_LIMITATIONS.md`.
2. **Show HN / Reddit (`r/androiddev`, `r/netsec`, `r/ReverseEngineering`):** Honest technical post highlighting the integrated Java→Smali `SnippetInjector`, Semantic APK Diff, Interactive CFG, Security Scorecard, and read-only-by-default MCP server, clearly stating pre-release status and unsigned Windows binary.
3. **XDA Developers / LinkedIn / Blog:** Short walkthrough following `DEMO_SCRIPT.md` and linking to `BETA_TEST_GUIDE.md`.

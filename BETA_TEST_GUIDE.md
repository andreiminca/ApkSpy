# Beta Testing Guide (`BETA_TEST_GUIDE.md`)

Thank you for testing **ApkSpy `v1.1.0-rc1`**. Please test only on applications you own or are authorized to analyze.

## Test Scenarios
1. **Installation & First Run:** Extract the portable ZIP to a clean folder, launch `ApkSpy.exe`, and open **ApkSpy → Welcome & Diagnostics...**.
2. **Demo Workspace:** Click **Explore Demo Project** to load `demo/sample.apk` without needing an external APK.
3. **Java/Smali Editing:** Open `MainActivity`, use **Inject Java...** or **Replace Method with Java...**, and verify **Patch Manager**.
4. **CFG & Call Graph:** Click **CFG / Calls** on a Smali method, test zoom/pan, block click sync, and **Export SVG...**.
5. **Semantic Diff:** Open **ApkSpy → Compare APKs...** on two APK versions and verify **Hide Cosmetic (.line) Diffs** + **Export HTML...**.
6. **Security Scorecard:** Open **ApkSpy → RE Inspector...**, review the `0–100` Scorecard, and test **Export SARIF...**.
7. **Rebuild & Runtime (Optional, requires ADB/AVD):** Run **Patch → Run → Logcat** against an emulator or authorized test device.
8. **MCP Read-Only Mode:** Run `MCP.cmd <workspace>` and verify `method_cfg`, `call_graph`, and `security_scorecard` work while write tools are blocked by default.

Please submit findings using `FEEDBACK_TEMPLATE.md` (redact any local usernames, paths, or private APKs).

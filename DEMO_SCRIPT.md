# Demo Video Script (90–120 Seconds) — `DEMO_SCRIPT.md`

> **Note:** This is the reproducible recording script for the launch demo video. Capture using `release/ApkSpy-rc/ApkSpy.exe` and `demo/sample.apk` with an active `emulator-5554` (`Medium_Phone`).

1. **0:00–0:10 — Launch & First-Run Welcome:** Launch `ApkSpy.exe`, open **ApkSpy → Welcome & Diagnostics...**, show Environment Diagnostics (`Java`, `javac`, `Android SDK`, `ADB`, `AVD`), click **Explore Demo Project** (`demo/sample.apk`).
2. **0:10–0:25 — Java | Smali Sync & Navigation:** Open `dev.apkjadx.sample.MainActivity`, click `message()` in Java, show synchronized Smali on the right, and `Ctrl+Click` a `L...;->...` reference.
3. **0:25–0:40 — Interactive CFG & Call Graph:** Click **CFG / Calls** in the Smali toolbar, zoom/pan the dark `Graphics2D` Control Flow Graph, click a block to sync the editor line, and switch to the **Call Graph** tab.
4. **0:40–0:55 — Security Scorecard:** Open **ApkSpy → RE Inspector...**, show the **Security Scorecard** (`0–100` gauge + severity bars + OWASP MASVS / code findings), and highlight **Export SARIF...**.
5. **0:55–1:10 — Semantic APK Diff:** Open **ApkSpy → Compare APKs...**, load `v1` and `v2`, toggle **Hide Cosmetic (.line) Diffs**, and open a side-by-side highlighted Smali diff.
6. **1:10–1:30 — Inject Java → Rebuild → Run → Logcat:** Click **Inject Java...**, log `"Demo patched"`, run **Patch → Run → Logcat**, show `MainActivity` launching on the Android emulator with live `Logcat` output.
7. **1:30–1:45 — MCP Integration & Snapshots:** Show `MCP.cmd` read-only tools (`method_cfg`, `call_graph`, `security_scorecard`) and **Patch Manager / Snapshots**.

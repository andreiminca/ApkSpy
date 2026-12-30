# Known Limitations (v1.1.0-rc1)

1. **Java/Smali Engine (`SnippetInjector`):**
   - Inline splicing requires `.locals N` methods and fails atomically if the method uses `.registers` or if relocated registers reach `v16+` (Dalvik 4-bit opcode limit); use **Replace Method with Java...** in those cases.
   - Snippets compile against `android.jar` only (no direct references to obfuscated app classes without reflection).
2. **Code Signing (Windows `ApkSpy.exe`):**
   - `ApkSpy.exe` is compiled with `csc.exe` (`1.1.0.0` metadata) and verified via `SHA256SUMS.txt`, **not** signed with a commercial EV/OV Authenticode certificate. Windows SmartScreen warnings may appear on first launch.
3. **Graph & Static Security Analysis:**
   - `CallGraphBuilder` resolves static/direct/virtual Smali `invoke-*` targets and flags `Method.invoke`/`Class.forName` as `REFLECTION_DYNAMIC`; full dynamic/JNI/reflection call targets cannot be proven statically.
   - `Security Scorecard` (`0–100`, Grade `A–D/F`) reflects static manifest + Smali heuristic indicators only and is **not** an OWASP MASVS certification. Zero findings does not prove absence of vulnerabilities.
4. **Plugin Isolation:**
   - `AnalysisRule` plugins run in-process on the JVM with scoped `AnalysisRule.Context` and a 10s `Future` timeout; untrusted third-party JARs are not OS-sandboxed.
5. **Cross-Platform Packaging:**
   - `standalone/package.ps1` targets Windows x64 (`ApkSpy.exe`). Linux and macOS users run via `:jadx-gui:installDist` (`jadx-gui` shell launcher) and have not been interactively GUI-tested on macOS in this phase.

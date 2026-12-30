# ApkSpy Roadmap

## Completed (v1.0.0 – v1.1.0)
- Synchronized `Java | Smali` editor with `Inject Java`, `Replace Method with Java`, `Edit Const`, `Invert Branch`, `NOP`, and `Force Return`.
- Multi-DEX (`smali_classesN/`) Fast DEX-only (`-r`) rebuilds, custom keystore & quick-generate signing, `Make Debuggable`, `Trust User CA`.
- 1-Click `Patch → Run → Logcat`, `Compare APKs`, `Patch Manager` (JSON Import/Export, colorized diff, bottom-up hunks).
- `Copy Frida Hook` (`Ctrl+Shift+F`), `Inject Frida Gadget (.so)`, SSL/Root Bypass Presets, `Split APKs (.apks/.xapk)`, `Apktool Framework Manager`.
- `Traffic Proxy` (HTTPS MITM), `JDWP Debugger`, `AVD Manager`, `RE Inspector` + `ELF .dynsym` JNI bridge + `OWASP MASVS` Manifest Risk Analyzer, `Command Palette` (`Ctrl+Shift+P`), `.apkspy.json` workspace persistence.
- Hardened security: ZIP bomb bounds, process timeouts, MITM hostname validation, and read-only default MCP server with audit logging.

## Next
- Interactive Call Graph & Control Flow Graph viewer.
- Modular Plugin SDK with manifest permission sandboxing.
- Headless batch security report exporter (JSON / SARIF).
- Windows MSI / macOS DMG / Linux AppImage native packaging in CI.

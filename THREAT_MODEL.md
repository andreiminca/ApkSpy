# ApkSpy Threat Model

## Assets
1. **User's Local Filesystem & Keystores**: `.jks`/`.keystore` signing keys, passwords, and host OS files.
2. **Connected Android Devices / Emulators**: ADB targets and installed packages.
3. **Host Runtime Stability**: CPU, RAM, disk space, and JVM process integrity.

## Trust Boundaries & Mitigations
- **Untrusted APK / Split APK Archives**:
  - *Threats*: ZIP Slip (`../`, `C:\`, `/etc/`), ZIP Bombs, excessive entry counts, duplicate entries, malicious XML/strings.
  - *Mitigations*: `SplitApkSupport.extractBundle` enforces canonical `startsWith(baseDir)` checks, `DEFAULT_MAX_ENTRY_BYTES` (512 MB), `DEFAULT_MAX_TOTAL_BYTES` (2 GB), `DEFAULT_MAX_ENTRIES` (256), and cleans up partial extractions on failure.
- **External Tool Execution (`apktool`, `d8`, `apksigner`, `adb`, `keytool`, `emulator`)**:
  - *Threats*: Process hangs, argument injection via hostnames/paths.
  - *Mitigations*: `ProcessBuilder` argument arrays (no shell concatenation), explicit `waitFor` timeouts + `destroyForcibly()`, `TrafficProxy.validateHost` strict regex (`[A-Za-z0-9._:-]+`).
- **AI / MCP Clients**:
  - *Threats*: Unauthorized APK modification, path traversal outside workspace, prompt injection from decompiled code, oversized JSON-RPC requests.
  - *Mitigations*: Read-only default (`--allow-write` opt-in), canonical `toRealPath()` boundary checks, 1 MB request cap, stderr audit logging (`[MCP-AUDIT]`).
- **MITM Traffic Proxy**:
  - *Threats*: Unbounded TLS context cache, hung sockets, unvalidated hostnames.
  - *Mitigations*: `MAX_SSL_CACHE = 128` LRU eviction, 30s socket `setSoTimeout`, strict hostname validation. **Note**: Installing `apkspy-ca.cer` on a device trusts the local proxy CA; use only on authorized test devices/emulators.

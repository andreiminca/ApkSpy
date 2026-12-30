# Security Policy

## Reporting a Vulnerability

If you discover a security vulnerability in **ApkSpy** (for example: path traversal during APK/Smali/ZIP handling, command injection in ADB/Apktool wrappers, arbitrary code execution via crafted `.apkspy.json` or `.apk` inputs, or proxy MITM key handling issues), please report it responsibly:

1. **Do not** open a public GitHub issue with exploit details before a fix is available.
2. Open a **GitHub Security Advisory** (Private Vulnerability Reporting) in the repository's **Security** tab, or contact the maintainer directly.
3. Include:
   - Affected component/file and version (`v1.0.0` or commit hash)
   - Steps to reproduce or minimal proof-of-concept
   - Expected vs. actual behavior and potential impact

We will acknowledge reports promptly and work on a fix and advisory before public disclosure.

## Scope Note

ApkSpy is a local desktop reverse-engineering tool. Analyzing untrusted APKs or running a local MITM proxy inherently involves handling untrusted inputs; always run analysis on isolated test devices/emulators when inspecting unknown binaries.

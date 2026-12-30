# Post-Release Verification (`POST_RELEASE_VERIFICATION.md`) — `v1.1.0-rc1`

## Verified Release & Repository State
- **GitHub Release URL:** https://github.com/andreiminca/ApkSpy/releases/tag/v1.1.0-rc1 (`isPrerelease: true`)
- **Annotated Tag `v1.1.0-rc1` Commit:** `6beaf94cf9dd53ef2762f85028eee63c3b659f59`
- **Current `main` HEAD:** `ec205d77cef947d4322488c17a1bbc5c46ab1490`
- **GitHub Actions Verification:**
  - Tag `v1.1.0-rc1` (`6beaf94`): `Release · 52856197510` (**PASS**, `1m27s`), `CodeQL · 52856189908` (**PASS**, `1m55s`)
  - `main` (`ec205d7`): `CI · 52856504617` (**PASS**, `1m31s`), `CodeQL · 52856504595` (**PASS**, `1m55s`), `pages-build-deployment · 52856503632` (**PASS**, `47s`)
- **GitHub Pages Website:** https://andreiminca.github.io/ApkSpy/ — `"status": "built"`, **HTTP 200** (`5,823` bytes).

## Independent Download & Integrity Verification
Downloaded `ApkSpy-v1.1.0-rc1-win-x64.zip` directly from GitHub Release `v1.1.0-rc1` into `%TEMP%\apkspy-postrel-verify`:
- **Downloaded SHA-256:** `0cb0fd4e383fc8e53a2e14cabdbccd8d72cfff55a4e1b76e2476151947c41b56` (**exact match** with `ApkSpy-v1.1.0-rc1-win-x64.zip.sha256`).
- **Excluded Binaries Check:** `tools/sdk/` absent (`False`).
- **Included Files Check:** `ApkSpy.exe`, `runtime/bin/javaw.exe`, `demo/sample.apk`, `LICENSE`, `NOTICE`, `THIRD_PARTY_NOTICES.md`, `KNOWN_LIMITATIONS.md`, `sbom.cdx.json`, `SHA256SUMS.txt` all verified present.

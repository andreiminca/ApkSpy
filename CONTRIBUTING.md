# Contributing to ApkSpy

Thank you for your interest in contributing to **ApkSpy**!

## Development Setup

1. **JDK 17+** (Android Studio JBR or OpenJDK 17–25) with `JAVA_HOME` configured.
2. **Android SDK** (`ANDROID_HOME` or `ANDROID_SDK_ROOT`) with `build-tools`, `platforms`, and `platform-tools`.
3. Clone the repository and build the sample fixture if you plan to run integration tests:
   ```powershell
   .\sample\build.ps1
   ```

## Running Tests

### Core Unit & Integration Tests (`:core:test`)
```powershell
.\gradlew.bat :core:test
```
Includes tests for `PatchManager`, `SnippetInjector`, `SmaliPatcher`, `MultiDexPatchTest`, `ApkDiffTest`, `SessionStateTest`, `TrafficProxyTest`, and `EmulatorManagerTest`.

### GUI & Debugger Tests (`:jadx-gui`)
```powershell
pushd upstream\jadx
.\gradlew.bat :jadx-gui:test --tests jadx.gui.device.debugger.JdwpLiveTest
.\gradlew.bat :jadx-gui:installDist
popd
```

## Pull Request Guidelines

- Keep PRs focused and well-scoped; avoid bundling unrelated formatting changes.
- Add or update unit/integration tests in `:core:test` for any new patching, diffing, or session logic.
- Do **not** commit APKs, keystores (`.jks`, `.keystore`), `.apkspy.json`, local SDK binaries (`android.jar`, `adb.exe`, `emulator.exe`), or `release/` builds.
- Do **not** hardcode local filesystem paths (e.g. `C:\Users\...`) or credentials.
- Ensure `.\gradlew.bat :core:test` passes before opening a PR.

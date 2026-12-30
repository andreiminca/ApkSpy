# ApkSpy Desktop & MCP Guide

Use `Launch.cmd` (Windows) or `Launch.sh` (Linux/macOS) with JDK 17+ and Android SDK installed, or run the packaged `ApkSpy.exe`. Open an APK, open any class, and toggle **Java | Smali** to edit Smali directly or inject Java snippets.

On failure, use **Diagnostics** or **View Build Log** to inspect `javac` / `d8` / `apktool` / `adb` output. **Build & Sign** (`Ctrl+Shift+B`) writes a verified signed APK and supports custom keystores, `Make Debuggable`, `Trust User CA`, and `Fast DEX-only (-r)`. Use **ApkSpy → Show signed APK** to open the output folder, or **`Patch → Run → Logcat`** (`Ctrl+Shift+R`) for 1-click deploy.

Toggle **Java | Smali** at the bottom right of **Code** to open the synchronized Smali pane. Click a method in either pane to highlight its counterpart, or `Ctrl+Click` a Dalvik reference in Smali to jump to its definition.

The patch compiler supports Java method bodies via `javac + d8 + baksmali` with automatic register relocation (`SnippetInjector` / `Replace Method with Java`). Output uses a debug key unless a custom keystore is selected. Always test on a disposable device or emulator.

## AI Client (MCP)

`MCP.cmd` takes one argument, the root folder for APK inputs. The server communicates over standard input/output and opens a separate workspace for each `open_apk`. It has no network listener. Use a dedicated input directory and replace both absolute paths below:

```json
{
  "mcpServers": {
    "apkspy": {
      "command": "C:/Program Files/Android/Android Studio/jbr/bin/java.exe",
      "args": ["-cp", "C:/ApkSpy/lib/*", "dev.apkjadx.cli.Main", "--mcp", "C:/TestAPKs"]
    }
  }
}
```

Call `open_apk` with a relative path, then `classes`, `find_methods`, `source`, `method`, `resources`, or `read_xml`. Offsets start at zero and lines at one. Use the raw owner and DEX short ID. `preview` takes a complete braced method body; `apply` applies a reviewed edit, and `build` produces a verified debug APK.

Build the desktop distribution from the repository with:
```powershell
cd upstream\jadx
.\gradlew.bat :jadx-gui:installDist
```

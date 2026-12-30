# ApkStudio on JADX

Use Launch.cmd with Android Studio's JDK and Android SDK installed. Open one APK, open a class and type directly inside one method body in Code. After 850 ms of idle time the compiler starts automatically. Wait for “Smali updated” before editing another method. Smali now shows the patched Apktool class and scrolls to the updated method. Bytecode, Simple, Fallback and JADX navigation metadata still refer to the original input.

On failure, use Diagnostics and correct the Java or choose Discard draft. The last valid Smali stays intact. Build & Sign on the toolbar is disabled while edits are pending or invalid. It writes a new verified debug APK under %USERPROFILE%\ApkStudio. Use ApkStudio → Show signed APK to find it. Build before switching projects or closing JADX. Reopen the signed APK to refresh the decompiler and all metadata.

Toggle **Java | Smali** at the bottom right of Code to open a resizable read-only Smali pane. Click a method in either pane to highlight its counterpart. Matching uses the DEX method descriptor. Original code can use unique debug lines to narrow the highlight. After rewriting, the editor uses the method block because D8 assigns new line numbers. Mapping pauses while the Java draft is invalid or compiling.

The compiler removes unused explicit imports after pruning other method bodies. If a Java class lacks an explicit constructor and its APK superclass requires arguments, a private forwarding constructor is added only to the temporary compilation source. Only the chosen method enters the rebuilt APK. Real unresolved resource references may still require additional resource symbols.

The patch compiler supports a subset of Java 8 method bodies. Generated helpers, obfuscated identifiers and noncompilable declarations can prevent edits. Output uses a debug key. Always test on a disposable device.

## AI client

MCP.cmd takes one argument, the root folder for APK inputs. The server communicates over standard input/output and opens a separate workspace for each open_apk. It has no network listener. Use a dedicated input directory. A client can launch the server directly with the following configuration after replacing both absolute paths.

```json
{
  "mcpServers": {
    "apkstudio": {
      "command": "C:/Program Files/Android/Android Studio/jbr/bin/java.exe",
      "args": ["-cp", "C:/ApkStudio/lib/*", "dev.apkjadx.cli.Main", "--mcp", "C:/TestAPKs"]
    }
  }
}
```

Call open_apk with a relative path, then classes, find_methods, source, method, resources or read_xml. Offsets start at zero and lines at one. Use the raw owner and DEX short ID. Preview takes a complete braced method body. Review before and after, then call apply with the token or discard. Reading another class invalidates the preview. Status reports pending edits. Build produces a verified debug APK. This API does not control the GUI or install apps.

Build the desktop distribution from the repository with gradlew.bat -p upstream/jadx :jadx-gui:installDist :jadx-gui:distZip. The desktop combines the cloned JADX GUI and engine with the local core and cli sources. Apktool runs as a bundled JAR.

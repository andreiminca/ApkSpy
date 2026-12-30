# Competitive Analysis (`COMPETITIVE_ANALYSIS.md`)

This comparison reflects observable capabilities of ApkSpy (`v1.1.0-rc1`) against established Android Reverse Engineering and security tools, without claiming universal superiority.

| Capability | **ApkSpy (`v1.1.0-rc1`)** | **JADX** | **Apktool** | **JEB** | **Ghidra** | **MobSF** | **Frida** |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Java Decompilation | Yes (JADX engine) | Yes | No | Yes | Partial (DEX plugin) | Yes (via JADX) | No |
| Smali Editing & Patching | Yes (Java\|Smali + `SnippetInjector`) | No | Manual text | Yes | No | No | No |
| Java Snippet Compilation | Yes (`javac` + `d8` + register relocation) | No | No | No | No | No | No |
| APK Rebuild & Signing | Yes (`apktool` + `apksigner` v2/v3) | No | Yes | Limited | No | No | No |
| Runtime Debugging (JDWP) | Yes (`JdwpLiveTest` + UI) | Basic | No | Yes | No | Dynamic sandbox | Hook-based |
| Semantic APK Diff | Yes (`.line` normalization, JSON/HTML) | No | No | Partial | Version Tracking | No | No |
| Interactive CFG & Call Graph | Yes (Swing `Graphics2D`, DOT/SVG) | Partial | No | Yes | Yes | No | No |
| Security Scorecard | Static Manifest + Smali (`0–100`, JSON/SARIF) | No | No | Partial | No | Comprehensive | No |
| AI / MCP Integration | Built-in stdio MCP (`read-only` default) | No | No | No | Community plugins | REST API | No |
| License | `AGPL-3.0` (+ Apache-2.0 upstream) | `Apache-2.0` | `Apache-2.0` | Commercial | `Apache-2.0` | `GPL-3.0` | `wxWindows` |

## Integration Advantages & Current Gaps
- **Where ApkSpy stands out:** Unified single-IDE loop (**Decompile → Inspect CFG/Scorecard → Compile Java Snippet into Smali → Rebuild/Sign → Install/Logcat**) plus a built-in read-only-by-default MCP server.
- **Where established tools are stronger:** JEB has mature commercial decompiler/debugger polish; MobSF has deeper dynamic/binary analysis; Ghidra dominates native `.so` ARM64/x86_64 decompilation; Frida dominates runtime hooking.

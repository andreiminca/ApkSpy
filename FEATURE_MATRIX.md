# ApkSpy Feature Matrix

| Category | Feature | Status | Verification |
|---|---|---|---|
| **Java/Smali** | Synchronized `Java \| Smali`, `Inject Java`, `Replace Method`, `Edit Const`, `Invert Branch`, `NOP`, `Force Return` | Implemented | `SnippetInjectorTest`, `SmaliPatcherTest`, `JavaSmaliValidationTest` |
| **Multi-DEX & Build** | `smali_classesN/` resolution, Fast DEX-only (`-r`), Custom Keystore, `Patch → Run → Logcat` | Implemented | `MultiDexPatchTest`, `BridgeTest` |
| **Diff & Graphs** | Semantic APK Diff (JSON/HTML), `CallGraphBuilder`, `ControlFlowGraphBuilder` (DOT/SVG) | Implemented | `ApkDiffTest`, `CallGraphBuilderTest`, `ControlFlowGraphBuilderTest` |
| **Security & Plugins** | `ManifestRiskAnalyzer` (MASVS/JSON/SARIF), `AnalysisRuleRegistry`, `SecurityAnalysisRules`, `BypassPresets` | Implemented | `ManifestRiskAnalyzerTest`, `AnalysisRuleTest`, `BypassPresetsTest` |
| **Dynamic & Frida** | `Copy Frida Hook`, `Inject Frida Gadget (.so)`, `TrafficProxy` (HTTPS MITM), `JdwpLiveTest`, `EmulatorManager` | Implemented | `FridaHookGeneratorTest`, `FridaGadgetInjectorTest`, `TrafficProxyTest`, `JdwpLiveTest` |
| **Workspace & Snapshots** | Atomic `.apkspy.json` + `.bak` recovery, `SnapshotManager` (SHA-256), `SplitApkSupport`, `McpServer` (read-only default) | Implemented | `SessionStateTest`, `SnapshotManagerTest`, `SplitApkSupportTest`, `McpServerTest` |

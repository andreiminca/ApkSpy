# ApkStudio architecture

Java 17 and Swing keep the desktop editor and JADX metadata in one JVM. SwingWorker handles decoding, compilation and packaging. Apktool runs in a separate JVM to isolate its dependencies. The CLI and desktop use the same core.

```mermaid
flowchart TD
    APK[Input APK] --> Copy[Workspace copy]
    Copy --> AT[Apktool decode]
    Copy --> JD[JADX DEX loader]
    Copy --> Stub[dexlib2 and ASM signature stubs]
    AT --> Files[Manifest, resources and multidex Smali]
    JD --> Code[Java source and MethodNode definitions]
    Code --> Map[Javac syntax ranges and raw DEX descriptors]
    Files --> Map
    Map --> UI[Java and Smali editor]
    UI --> Shell[Selected body and class shell]
    Shell --> Javac[javac with android.jar]
    Stub --> Javac
    Javac --> D8[D8]
    D8 --> Bak[baksmali]
    Bak --> Match[Match same owner and descriptor]
    Map --> Match
    Match --> Preview[Review proposed method]
    Preview -->|Apply| Patch[Check old block and back up file]
    Patch --> Files
    Files --> Build[Apktool build]
    Build --> Align[zipalign]
    Align --> Sign[apksigner and local debug key]
    Sign --> Verify[Verify signature and alignment]
    Verify --> Out[signed.apk]
```

## Source layout

- core contains IngestionPipeline, JadxFacade, ApktoolFacade, MethodSignatureMapper, SourceView and CompilerBridge.
- cli contains the Main entry point and Studio desktop window.
- sample contains the test application and example Java bodies.
- upstream contains independent source checkouts. Releases use pinned dependencies.

## Mapping and patching

JADX definition offsets identify Java methods inside javac syntax trees. The raw declaring class and short method ID identify Smali blocks in smali and smali_classesN. Java source line metadata highlights a matching .line when available. Ambiguous descriptors fail closed.

The class shell replaces other mapped nonconstructor bodies with throwing stubs. The APK signature JAR is compiler input only. After D8 and baksmali, the editor transplants one matched method with its original declaration. Applying verifies the old block and atomically replaces the Smali file. The editor saves adjusted Java positions alongside the source. It retains a backup in the workspace. Resource tables without a package use raw resource preservation.

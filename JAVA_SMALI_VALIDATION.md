# Java / Smali Engine Validation & Limitations

## Architecture
ApkSpy provides two complementary Java-to-Dalvik patching pipelines:
1. **Isolated Snippet Injector (`SnippetInjector.compileContextSnippet` + `spliceIntoClass`)**:
   - Compiles Java snippets against `android.jar` using `javac -source 8 -target 8`, `D8`, and `baksmali`.
   - Reads `.method` descriptors (`p0`..`pN`), bumps `.locals`, shifts `v0..vN`, scopes labels (`:apkspy_<id>_...`), and preserves `.catch`/`.catchall` handlers.
   - **Validation Gate**: Rejects inline splices when shifted registers reach `v16+` (Dalvik 4-bit opcode limit) and directs the user to **Replace Method with Java...**.
2. **Method Replacement (`SnippetInjector.replaceMethodWithJava`)**:
   - Compiles a standalone replacement method body and swaps the entire `.method` body while preserving the original `.method` declaration.
3. **Full Method Editor (`SourceView` + `CompilationShell`)**:
   - Compiles within a stubbed class shell for existing class fields and signatures.

## Known Unsupported Constructs
- **Inline `SnippetInjector` / `CompilationShell`**: Lambdas (`->`) and method references (`::`) inside `SourceView` are rejected (`UnsupportedOperationException`) because synthetic lambda classes require full-class DEX generation.
- **Kotlin-specific bytecode** (`suspend` state machines, inline functions, `$default` bridges): Can be patched at the Smali level or via `Replace Method with Java`, but cannot be recompiled as Kotlin source.
- **`.registers` directive**: `spliceIntoClass` rejects methods using `.registers` instead of `.locals` to prevent parameter register corruption.

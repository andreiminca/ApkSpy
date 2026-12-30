# Benchmark Report (Measured)

## Environment
- **OS**: Windows 11
- **JVM**: Java 25.0.4.1 (Android Studio JBR)
- **Fixture**: `sample/build/sample.apk` (Multi-DEX: `classes.dex` + `classes2.dex`)
- **Test Class**: `core/src/test/java/dev/apkjadx/core/BenchmarkRunnerTest.java`

## Measured Results (`BENCHMARK_SAMPLE_APK`)

| Operation | Measured Time (ms) | Notes |
|---|---:|---|
| APK Ingestion (`IngestionPipeline.ingest`) | 2,898 ms | Apktool decode + JADX DEX load |
| Class Decompilation (`JavaClass.getCode()`) | 244 ms | `MainActivity` |
| Java Snippet Compile (`SnippetInjector.compileContextSnippet`) | 3,221 ms | `javac` + `d8` + `baksmali` |
| Rebuild & Sign (`ApktoolFacade.sign`) | 4,685 ms | `apktool b` + `zipalign` + `apksigner` + verify |
| APK Diff (`ApkDiff.compare`) | 1,320 ms | Full DEX + Manifest structural diff |
| JVM Heap Used at End of Run | 187 MB | `(totalMemory - freeMemory)` |

*All timings above were directly observed in `BenchmarkRunnerTest` during this session.*

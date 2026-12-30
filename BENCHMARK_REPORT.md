# Benchmark Report (`BENCHMARK_REPORT.md`)

## Test Environment (Measured)
- **OS / Arch / CPUs:** Windows 11 (`amd64`), 16 logical CPUs
- **JVM:** Java `25.0.4.1`
- **Target:** `sample/build/sample.apk` (Multi-DEX, `MainActivity`)
- **Methodology:** Warm-up (2 passes) + 10 measured iterations for micro-benchmarks (`ControlFlowGraphBuilder`, `CallGraphBuilder`, `ManifestRiskAnalyzer` + `SecurityAnalysisRules`), plus end-to-end `IngestionPipeline`, `SnippetInjector`, `ApktoolFacade.sign`, and `ApkDiff.compare`.

## Measured Results (`BENCHMARK_PHASE5`)
| Metric | Result |
| --- | --- |
| `IngestionPipeline.ingest` | `2711 ms` |
| `SnippetInjector.compileContextSnippet` | `2477 ms` |
| `ApktoolFacade.sign` (rebuild + sign + verify) | `4596 ms` |
| `ApkDiff.compare` | `1160 ms` |
| `ControlFlowGraphBuilder.build` (10 iters) | `med=0.11 ms`, `p95=0.21 ms`, `min=0.06 ms`, `max=0.21 ms` |
| `CallGraphBuilder.indexClass` (10 iters) | `med=0.17 ms`, `p95=0.54 ms`, `min=0.13 ms`, `max=0.54 ms` |
| `ManifestRiskAnalyzer + SecurityAnalysisRules` (10 iters) | `med=0.98 ms`, `p95=4.42 ms`, `min=0.82 ms`, `max=4.42 ms` |
| Heap Used / Peak Heap | `195 MB` / `295 MB` |

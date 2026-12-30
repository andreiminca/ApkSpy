# Phase 3 Implementation Plan & Status

1. **P0 — Java/Smali Engine Stabilization**: Register-budget validation (`v16+` guard), `.locals` insertion when missing, `.catch` handler preservation (`JavaSmaliValidationTest`, `JAVA_SMALI_VALIDATION.md`).
2. **P1 — Semantic APK Diff Engine**: Debug-metadata normalization (`normalizeSmali`), cosmetic-only vs functional classification, resource & `.so` CRC diff, JSON & HTML export (`ApkDiff`, `ApkDiffTest`, `SEMANTIC_DIFF_DESIGN.md`).
3. **P1 — Interactive Call Graph & Control Flow Graph**: `CallGraphBuilder` (incoming/outgoing, recursion, resolution kinds, DOT), `ControlFlowGraphBuilder` (basic blocks, branches, loops, `.catch`, unreachable blocks, DOT/SVG), wired into `LinkedSmali` (`CFG / Calls`) (`GRAPH_ENGINE_DESIGN.md`).
4. **P2 — Security Analysis Rules & Project Snapshots**: `SecurityAnalysisRules` (`ANALYSIS_RULES_CATALOG.md`) and `SnapshotManager` with SHA-256 integrity verification (`SnapshotManagerTest`).

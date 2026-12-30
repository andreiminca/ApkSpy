# Graph Engine Design (`CallGraphBuilder` & `ControlFlowGraphBuilder`)

## 1. Interactive Call Graph (`CallGraphBuilder`)
- Indexes Smali `invoke-*` instructions across classes and DEX files.
- Classifies edges into `STATIC_OR_DIRECT`, `VIRTUAL_OR_INTERFACE`, and `REFLECTION_DYNAMIC` (explicitly avoiding false claims of full reflection resolution).
- Supports incoming/outgoing queries, cycle/recursion detection (`detectRecursiveMethods`), bounded BFS traversal (`maxDepth` + package prefix filter), and Graphviz DOT export.

## 2. Control Flow Graph (`ControlFlowGraphBuilder`)
- Partitions any `.method` Smali block into **Basic Blocks** at branch targets (`:label`) and branch/return/throw boundaries (`if-*`, `goto*`, `switch`, `return*`, `throw`, `.catch`).
- Computes reachability from entry block `BB0` (flagging unreachable blocks), detects loops via back-edges (`toBlock <= fromBlock`), and renders both **DOT** and standalone **SVG** (`toSvg()`).

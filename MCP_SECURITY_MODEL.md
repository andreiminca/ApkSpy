# MCP Production Security Model (`McpServer`)

## Authorization & Operation Tiers
- **Default Mode (`--mcp <root>`)**: **Read-Only**.
  - Allowed: `open_apk`, `classes`, `find_methods`, `resources`, `read_xml`, `source`, `method`, `status`, `discard`.
  - Blocked (`SecurityException`): `preview`, `apply`, `build`.
- **Write Mode (`--mcp <root> --allow-write`)**: Explicit opt-in required at launch.

## Controls
- **Workspace & Path Boundary**: `open_apk` resolves `root.resolve(path).toRealPath()` and verifies `startsWith(root)` and `.apk` extension. `read_xml` restricts access to `AndroidManifest.xml` and `res/**/*.xml` inside `apktoolDir.toRealPath()`.
- **Input & Request Limits**: Enforces `offset >= 0`, `line >= 1`, and rejects JSON-RPC lines exceeding `1_048_576` bytes (`-32600`).
- **Stdio Transport Hygiene**: `System.setOut(System.err)` ensures `stdout` carries exclusively JSON-RPC protocol messages.
- **Audit Logging**: Every tool invocation logs `[MCP-AUDIT] tool=<name> allowWrite=<bool>` to `stderr` and records timestamps in `auditLog`.
- **Prompt Injection Defense**: Decompiled code and XML returned to AI clients are untrusted data; read-only mode prevents any unapproved modification or build.

# Semantic APK Diff Engine Design (`ApkDiff`)

## Normalization & Semantic Classification
`ApkDiff.normalizeSmali` strips non-functional debug metadata (`.line`, `.local`, `.end local`, `.restart local`, `.prologue`, comments, blank lines) before comparing method blocks:
- **Cosmetic-Only (`cosmeticOnly = true`)**: Only debug line numbers or local variable debug directives changed.
- **Functional (`cosmeticOnly = false`)**: Dalvik instructions, control flow, constants, or signatures changed.

## Multi-Layer Diff Coverage
1. **DEX Classes & Methods**: `ADDED`, `REMOVED`, `MODIFIED` with per-method diff and cosmetic vs. functional classification.
2. **AndroidManifest.xml**: XML diff, added/removed permissions, and exported component changes.
3. **Resources & Native Libraries (`.so`)**: Zip CRC32/size comparison across all non-DEX/non-`META-INF` entries, flagging native `.so` changes (`nativeLibChangeCount()`).
4. **Exports**: `ApkDiff.toJson(Result)` and `ApkDiff.toHtml(Result)`.

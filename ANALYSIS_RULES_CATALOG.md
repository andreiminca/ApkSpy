# Analysis Rules Catalog

| Rule ID | Name | Permissions | Focus & Contextual Filtering |
|---|---|---|---|
| `apkspy.owasp.manifest` | OWASP MASVS Manifest Risk Analyzer | `READ_MANIFEST` | `debuggable`, `allowBackup`, `usesCleartextTraffic`, legacy `targetSdkVersion < 28`, unprotected exported components, sensitive permissions (`MANUAL_VERIFICATION`) |
| `apkspy.crypto.weak` | Weak Cryptographic Algorithm Indicator | `READ_SMALI` | Flags `AES/ECB`, `DES`, `RC4`, `MD5`, `SHA-1` literals for manual review |
| `apkspy.webview.js` | WebView JavaScript / Bridge Indicator | `READ_SMALI` | Flags classes combining `setJavaScriptEnabled` with `addJavascriptInterface` |
| `apkspy.random.util` | Non-Cryptographic PRNG Indicator | `READ_SMALI` | Flags `java.util.Random` co-located with `javax.crypto.*` |
| `apkspy.logging.sensitive` | Potential Sensitive Logging Indicator | `READ_SMALI` | Flags `android.util.Log` calls co-located with token/password/secret literals |

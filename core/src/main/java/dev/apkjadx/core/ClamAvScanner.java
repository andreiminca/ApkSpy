package dev.apkjadx.core;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Native Java ClamAV signature sync & Android APK/DEX/.so scanner.
 * Supports ClamAV .hdb/.hsb (MD5/SHA-256 hash:size:name) and .ndb (name:target:offset:hex with ?? wildcards).
 * Syncs Android signatures asynchronously on startup from configured HTTPS signature feeds.
 */
public final class ClamAvScanner {
    public static final String DEFAULT_NDB_URL = "https://raw.githubusercontent.com/andreiminca/ApkSpy/main/signatures/android.ndb";
    public static final String DEFAULT_HDB_URL = "https://raw.githubusercontent.com/andreiminca/ApkSpy/main/signatures/android.hdb";
    private static final int MAX_SIG_BYTES = 4 * 1024 * 1024; // 4 MB cap per signature file
    private static final int MAX_ENTRY_SCAN_BYTES = 16 * 1024 * 1024; // 16 MB cap per ZIP entry

    public record HashSig(String hexHash, long size, String name) {}
    public record NdbSig(String name, int[] pattern) {} // -1 represents ?? wildcard
    public record SignatureDb(Map<String, HashSig> hashes, List<NdbSig> ndbSigs, String source, String updatedAt) {
        public int totalCount() { return hashes.size() + ndbSigs.size(); }
    }
    public record Detection(String signatureName, String entryPath, String matchType) {}
    public record ScanReport(List<Detection> detections, int signaturesLoaded, String dbSource) {
        public boolean infected() { return !detections.isEmpty(); }
    }

    private static volatile SignatureDb cachedDb = loadBuiltIn();

    private ClamAvScanner() {}

    public static SignatureDb currentDb() {
        return cachedDb;
    }

    public static Path cacheDir() {
        String local = System.getenv("LOCALAPPDATA");
        Path base = (local != null && !local.isBlank())
                ? Path.of(local, "ApkSpy", "clamav")
                : Path.of(System.getProperty("user.home"), ".apkspy", "clamav");
        return base;
    }

    /** Synchronizes Android ClamAV signatures asynchronously on IDE startup (remote + local ClamAV .cvd if installed). */
    public static CompletableFuture<SignatureDb> syncOnStartupAsync() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                SignatureDb remote = syncFromRemote(DEFAULT_NDB_URL, DEFAULT_HDB_URL, cacheDir());
                SignatureDb localCvd = tryLoadSystemClamAvCvds();
                if (localCvd != null && localCvd.totalCount() > remote.totalCount()) {
                    cachedDb = merge(remote, localCvd, "clamav-system-cvd+remote");
                }
                return cachedDb;
            } catch (Exception e) {
                SignatureDb local = loadFromDir(cacheDir(), "local-cache");
                if (local.totalCount() > 0) cachedDb = local;
                SignatureDb localCvd = tryLoadSystemClamAvCvds();
                if (localCvd != null) cachedDb = merge(cachedDb, localCvd, "clamav-system-cvd");
                return cachedDb;
            }
        });
    }

    /** Loads Android-specific signatures from a ClamAV .cvd/.cld archive (512-byte header + tar.gz). */
    public static SignatureDb loadFromCvd(Path cvdFile) throws IOException {
        Map<String, HashSig> hashes = new LinkedHashMap<>();
        List<NdbSig> ndbs = new ArrayList<>();
        try (InputStream raw = new BufferedInputStream(Files.newInputStream(cvdFile))) {
            byte[] hdr = raw.readNBytes(512);
            if (hdr.length < 512 || !new String(hdr, 0, 10, StandardCharsets.US_ASCII).startsWith("ClamAV-VDB")) {
                throw new IOException("Not a valid ClamAV CVD/CLD file: " + cvdFile);
            }
            try (GZIPInputStream gz = new GZIPInputStream(raw)) {
                byte[] tarHdr = new byte[512];
                while (readFully(gz, tarHdr) == 512) {
                    if (tarHdr[0] == 0) break;
                    String name = new String(tarHdr, 0, 100, StandardCharsets.US_ASCII).split("\0", 2)[0].trim();
                    String sizeOct = new String(tarHdr, 124, 12, StandardCharsets.US_ASCII).split("\0", 2)[0].trim();
                    long size = sizeOct.isEmpty() ? 0 : Long.parseLong(sizeOct, 8);
                    long pad = (512 - (size % 512)) % 512;
                    if ((name.endsWith(".hdb") || name.endsWith(".hsb") || name.endsWith(".ndb")) && size > 0 && size <= 64L * 1024 * 1024) {
                        byte[] entryBytes = readExact(gz, (int) size);
                        String text = new String(entryBytes, StandardCharsets.UTF_8);
                        if (name.endsWith(".ndb")) parseNdbFiltered(text, ndbs);
                        else parseHdbFiltered(text, hashes);
                    } else {
                        skipExact(gz, size);
                    }
                    skipExact(gz, pad);
                }
            }
        }
        return new SignatureDb(Collections.unmodifiableMap(hashes), Collections.unmodifiableList(ndbs),
                "cvd:" + cvdFile.getFileName(), java.time.Instant.now().toString());
    }

    private static SignatureDb tryLoadSystemClamAvCvds() {
        for (Path dir : List.of(
                Path.of("C:\\ProgramData\\ClamAV"),
                Path.of("C:\\Program Files\\ClamAV\\database"),
                Path.of("/var/lib/clamav"),
                Path.of("/opt/homebrew/var/lib/clamav"))) {
            if (!Files.isDirectory(dir)) continue;
            SignatureDb combined = null;
            for (String fn : List.of("daily.cvd", "daily.cld", "main.cvd", "main.cld")) {
                Path p = dir.resolve(fn);
                if (Files.isRegularFile(p)) {
                    try {
                        SignatureDb part = loadFromCvd(p);
                        combined = combined == null ? part : merge(combined, part, "system-clamav-cvd");
                    } catch (IOException ignored) {}
                }
            }
            if (combined != null && combined.totalCount() > 0) return combined;
        }
        return null;
    }

    private static SignatureDb merge(SignatureDb a, SignatureDb b, String source) {
        Map<String, HashSig> hashes = new LinkedHashMap<>(a.hashes());
        hashes.putAll(b.hashes());
        List<NdbSig> ndbs = new ArrayList<>(a.ndbSigs());
        ndbs.addAll(b.ndbSigs());
        return new SignatureDb(Collections.unmodifiableMap(hashes), Collections.unmodifiableList(ndbs),
                source, java.time.Instant.now().toString());
    }

    private static void parseHdbFiltered(String content, Map<String, HashSig> out) {
        for (String line : content.split("\\R")) {
            if (line.contains("Andr.") || line.contains("Android") || line.contains("Eicar")) {
                parseHdb(line, out);
            }
        }
    }

    private static void parseNdbFiltered(String content, List<NdbSig> out) {
        for (String line : content.split("\\R")) {
            if (line.contains("Andr.") || line.contains("Android") || line.contains("Eicar")) {
                parseNdb(line, out);
            }
        }
    }

    private static int readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int n = in.read(buf, off, buf.length - off);
            if (n < 0) return off;
            off += n;
        }
        return off;
    }

    private static byte[] readExact(InputStream in, int len) throws IOException {
        byte[] buf = new byte[len];
        int off = readFully(in, buf);
        return off == len ? buf : Arrays.copyOf(buf, off);
    }

    private static void skipExact(InputStream in, long len) throws IOException {
        long rem = len;
        while (rem > 0) {
            long s = in.skip(rem);
            if (s <= 0) {
                if (in.read() < 0) break;
                rem--;
            } else {
                rem -= s;
            }
        }
    }

    public static SignatureDb syncFromRemote(String ndbUrl, String hdbUrl, Path targetDir) throws Exception {
        Files.createDirectories(targetDir);
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        String ndbText = fetchIfAvailable(client, ndbUrl);
        String hdbText = fetchIfAvailable(client, hdbUrl);
        if (ndbText != null && !ndbText.isBlank()) {
            Files.writeString(targetDir.resolve("android.ndb"), ndbText, StandardCharsets.UTF_8);
        }
        if (hdbText != null && !hdbText.isBlank()) {
            Files.writeString(targetDir.resolve("android.hdb"), hdbText, StandardCharsets.UTF_8);
        }
        SignatureDb db = loadFromDir(targetDir, "clamav-remote-sync");
        if (db.totalCount() > 0) {
            cachedDb = db;
        }
        return cachedDb;
    }

    private static String fetchIfAvailable(HttpClient client, String url) throws IOException, InterruptedException {
        if (url == null || !url.startsWith("https://")) return null;
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "ApkSpy-ClamAV-Sync/1.1")
                .GET()
                .build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 200 && resp.statusCode() < 300 && resp.body() != null) {
            String body = resp.body();
            return body.length() > MAX_SIG_BYTES ? body.substring(0, MAX_SIG_BYTES) : body;
        }
        return null;
    }

    public static SignatureDb loadFromDir(Path dir, String sourceLabel) {
        Map<String, HashSig> hashes = new LinkedHashMap<>();
        List<NdbSig> ndbs = new ArrayList<>();
        try {
            Path hdb = dir.resolve("android.hdb");
            if (Files.isRegularFile(hdb)) parseHdb(Files.readString(hdb, StandardCharsets.UTF_8), hashes);
            Path ndb = dir.resolve("android.ndb");
            if (Files.isRegularFile(ndb)) parseNdb(Files.readString(ndb, StandardCharsets.UTF_8), ndbs);
        } catch (IOException ignored) {}
        if (hashes.isEmpty() && ndbs.isEmpty()) {
            return loadBuiltIn();
        }
        return new SignatureDb(Collections.unmodifiableMap(hashes), Collections.unmodifiableList(ndbs),
                sourceLabel, java.time.Instant.now().toString());
    }

    public static SignatureDb loadBuiltIn() {
        Map<String, HashSig> hashes = new LinkedHashMap<>();
        List<NdbSig> ndbs = new ArrayList<>();
        parseHdb("""
                44d88612fea8a8f36de82e1278abb02f:68:Eicar-Test-Signature
                275a021bbfb6489e54d471899f7db9d1663fc695ec2fe2a2c4538aabf651fd0f:68:Eicar-Test-Signature
                """, hashes);
        parseNdb("""
                Eicar-Test-Signature:0:*:58354f2150254041505b345c505a58353428505e2937434329377d2445494341522d5354414e444152442d414e544956495255532d544553542d46494c452124482b482a
                """, ndbs);
        return new SignatureDb(Collections.unmodifiableMap(hashes), Collections.unmodifiableList(ndbs), "built-in", "default");
    }

    static void parseHdb(String content, Map<String, HashSig> out) {
        if (content == null) return;
        for (String line : content.split("\\R")) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#")) continue;
            String[] parts = t.split(":", 3);
            if (parts.length == 3) {
                try {
                    String hash = parts[0].trim().toLowerCase(Locale.ROOT);
                    long sz = Long.parseLong(parts[1].trim());
                    out.put(hash, new HashSig(hash, sz, parts[2].trim()));
                } catch (NumberFormatException ignored) {}
            }
        }
    }

    static void parseNdb(String content, List<NdbSig> out) {
        if (content == null) return;
        for (String line : content.split("\\R")) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#")) continue;
            String[] parts = t.split(":", 4);
            if (parts.length == 4) {
                int[] pat = parseHexPattern(parts[3].trim());
                if (pat.length >= 4) {
                    out.add(new NdbSig(parts[0].trim(), pat));
                }
            }
        }
    }

    private static int[] parseHexPattern(String hex) {
        String clean = hex.replaceAll("\\s+", "");
        if (clean.length() % 2 != 0) return new int[0];
        int[] pat = new int[clean.length() / 2];
        for (int i = 0; i < pat.length; i++) {
            String pair = clean.substring(i * 2, i * 2 + 2);
            if ("??".equals(pair)) {
                pat[i] = -1;
            } else {
                try {
                    pat[i] = Integer.parseInt(pair, 16);
                } catch (NumberFormatException e) {
                    return new int[0];
                }
            }
        }
        return pat;
    }

    public static ScanReport scanApk(Path apkPath) throws IOException {
        return scanApk(apkPath, cachedDb);
    }

    public static ScanReport scanApk(Path apkPath, SignatureDb db) throws IOException {
        if (apkPath == null || !Files.isRegularFile(apkPath)) {
            return new ScanReport(List.of(), db.totalCount(), db.source());
        }
        List<Detection> detections = new ArrayList<>();
        byte[] apkBytes = Files.readAllBytes(apkPath);
        scanBuffer(apkPath.getFileName().toString(), apkBytes, db, detections);

        try (ZipInputStream zin = new ZipInputStream(Files.newInputStream(apkPath))) {
            ZipEntry entry;
            int entries = 0;
            while ((entry = zin.getNextEntry()) != null && entries++ < 4096) {
                if (entry.isDirectory()) continue;
                byte[] data = readBounded(zin, MAX_ENTRY_SCAN_BYTES);
                scanBuffer(entry.getName(), data, db, detections);
            }
        } catch (IOException ignored) {}
        return new ScanReport(Collections.unmodifiableList(detections), db.totalCount(), db.source());
    }

    private static byte[] readBounded(InputStream in, int maxBytes) throws IOException {
        var out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0, n;
        while ((n = in.read(buf, 0, Math.min(buf.length, maxBytes - total))) > 0) {
            out.write(buf, 0, n);
            total += n;
            if (total >= maxBytes) break;
        }
        return out.toByteArray();
    }

    private static void scanBuffer(String entryName, byte[] data, SignatureDb db, List<Detection> out) {
        if (data == null || data.length == 0) return;
        if (!db.hashes().isEmpty()) {
            for (String alg : List.of("MD5", "SHA-256")) {
                String hex = digestHex(alg, data);
                HashSig sig = db.hashes().get(hex);
                if (sig != null && (sig.size() <= 0 || sig.size() == data.length)) {
                    out.add(new Detection(sig.name(), entryName, alg + "_HASH"));
                }
            }
        }
        for (NdbSig ndb : db.ndbSigs()) {
            if (matchesPattern(data, ndb.pattern())) {
                out.add(new Detection(ndb.name(), entryName, "NDB_HEX"));
            }
        }
    }

    private static boolean matchesPattern(byte[] data, int[] pat) {
        if (pat.length == 0 || data.length < pat.length) return false;
        int limit = data.length - pat.length;
        outer:
        for (int i = 0; i <= limit; i++) {
            for (int j = 0; j < pat.length; j++) {
                if (pat[j] != -1 && (data[i + j] & 0xFF) != pat[j]) continue outer;
            }
            return true;
        }
        return false;
    }

    private static String digestHex(String alg, byte[] data) {
        try {
            byte[] d = MessageDigest.getInstance(alg).digest(data);
            var sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}

package dev.apkjadx.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Extracts, re-signs, and prepares Split APK bundles (.apks / .xapk) for adb install-multiple. */
public final class SplitApkSupport {
    public static final long DEFAULT_MAX_ENTRY_BYTES = 512L * 1024 * 1024;   // 512 MB per split
    public static final long DEFAULT_MAX_TOTAL_BYTES = 2048L * 1024 * 1024;  // 2 GB total
    public static final int DEFAULT_MAX_ENTRIES = 256;

    public record Bundle(Path baseApk, List<Path> allApks) {}

    private SplitApkSupport() {}

    public static Bundle extractBundle(Path bundleFile, Path outDir) throws IOException {
        return extractBundle(bundleFile, outDir, DEFAULT_MAX_ENTRY_BYTES, DEFAULT_MAX_TOTAL_BYTES, DEFAULT_MAX_ENTRIES);
    }

    public static Bundle extractBundle(Path bundleFile, Path outDir, long maxEntryBytes, long maxTotalBytes) throws IOException {
        return extractBundle(bundleFile, outDir, maxEntryBytes, maxTotalBytes, DEFAULT_MAX_ENTRIES);
    }

    public static Bundle extractBundle(Path bundleFile, Path outDir, long maxEntryBytes, long maxTotalBytes, int maxEntries) throws IOException {
        Files.createDirectories(outDir);
        Path baseDir = outDir.toRealPath();
        List<Path> apks = new ArrayList<>();
        Set<String> seenNames = new HashSet<>();
        long totalRead = 0L;

        try (ZipFile zip = new ZipFile(bundleFile.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String rawName = e.getName();
                if (e.isDirectory() || !rawName.toLowerCase(Locale.ROOT).endsWith(".apk")) {
                    continue;
                }
                if (apks.size() >= maxEntries) {
                    throw new IOException("Split APK bundle exceeds max entry count (" + maxEntries + ")");
                }
                if (rawName.contains("..") || rawName.indexOf('\0') >= 0 || rawName.startsWith("/") || rawName.startsWith("\\") || rawName.matches("^[A-Za-z]:.*")) {
                    throw new IOException("Blocked suspicious zip entry: " + rawName);
                }
                String fileName = Path.of(rawName.replace('\\', '/')).getFileName().toString();
                if (!seenNames.add(fileName.toLowerCase(Locale.ROOT))) {
                    throw new IOException("Duplicate split APK entry: " + fileName);
                }
                Path target = baseDir.resolve(fileName).normalize();
                if (!target.startsWith(baseDir)) {
                    throw new IOException("Blocked zip slip entry: " + rawName);
                }
                try (InputStream in = zip.getInputStream(e);
                     OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                    long entryBytes = copyBounded(in, out, maxEntryBytes, maxTotalBytes - totalRead);
                    totalRead += entryBytes;
                }
                apks.add(target);
            }
        } catch (IOException ex) {
            for (Path p : apks) {
                try { Files.deleteIfExists(p); } catch (IOException ignored) {}
            }
            throw ex;
        }
        if (apks.isEmpty()) {
            throw new IOException("No .apk files found inside bundle: " + bundleFile.getFileName());
        }
        apks.sort(Comparator.comparing((Path p) -> !p.getFileName().toString().equalsIgnoreCase("base.apk"))
                .thenComparing(p -> p.getFileName().toString()));
        return new Bundle(apks.get(0), List.copyOf(apks));
    }

    private static long copyBounded(InputStream in, OutputStream out, long maxEntry, long remainingTotal) throws IOException {
        byte[] buf = new byte[16384];
        long written = 0;
        int n;
        while ((n = in.read(buf)) >= 0) {
            written += n;
            if (written > maxEntry) {
                throw new IOException("Split APK entry exceeds size limit (" + maxEntry + " bytes)");
            }
            if (written > remainingTotal) {
                throw new IOException("Split APK bundle exceeds total extraction limit");
            }
            out.write(buf, 0, n);
        }
        return written;
    }

    public static List<Path> signSplits(List<Path> apks, Path outDir, SigningConfig config) throws Exception {
        Files.createDirectories(outDir);
        List<Path> signed = new ArrayList<>(apks.size());
        for (Path apk : apks) {
            Path out = outDir.resolve(apk.getFileName().toString());
            signed.add(ApktoolFacade.signApkFile(apk, out, config));
        }
        return List.copyOf(signed);
    }
}

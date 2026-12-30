package dev.apkjadx.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Extracts, re-signs, and prepares Split APK bundles (.apks / .xapk) for adb install-multiple. */
public final class SplitApkSupport {
    public record Bundle(Path baseApk, List<Path> allApks) {}

    private SplitApkSupport() {}

    public static Bundle extractBundle(Path bundleFile, Path outDir) throws IOException {
        Files.createDirectories(outDir);
        Path baseDir = outDir.toRealPath();
        List<Path> apks = new ArrayList<>();
        try (ZipFile zip = new ZipFile(bundleFile.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e.isDirectory() || !e.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                    continue;
                }
                String fileName = Path.of(e.getName()).getFileName().toString();
                Path target = baseDir.resolve(fileName).normalize();
                if (!target.startsWith(baseDir)) {
                    throw new IOException("Blocked zip slip entry: " + e.getName());
                }
                try (InputStream in = zip.getInputStream(e)) {
                    Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                }
                apks.add(target);
            }
        }
        if (apks.isEmpty()) {
            throw new IOException("No .apk files found inside bundle: " + bundleFile.getFileName());
        }
        apks.sort(Comparator.comparing((Path p) -> !p.getFileName().toString().equalsIgnoreCase("base.apk"))
                .thenComparing(p -> p.getFileName().toString()));
        return new Bundle(apks.get(0), List.copyOf(apks));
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

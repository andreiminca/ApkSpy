package dev.apkjadx.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class SplitApkSupportTest {
    @TempDir Path temp;

    @Test
    void extractsAndResignsSplitApkBundle() throws Exception {
        Path sample = Path.of("sample/build/sample.apk");
        if (!Files.exists(sample)) sample = Path.of("../sample/build/sample.apk");
        Assumptions.assumeTrue(Files.isRegularFile(sample), "Run sample/build.ps1 first");

        Path bundle = temp.resolve("app.apks");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(bundle))) {
            zos.putNextEntry(new ZipEntry("splits/split_config.arm64_v8a.apk"));
            Files.copy(sample, zos);
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("splits/base.apk"));
            Files.copy(sample, zos);
            zos.closeEntry();
        }

        SplitApkSupport.Bundle extracted = SplitApkSupport.extractBundle(bundle, temp.resolve("extracted"));
        assertEquals("base.apk", extracted.baseApk().getFileName().toString());
        assertEquals(2, extracted.allApks().size());

        var signed = SplitApkSupport.signSplits(extracted.allApks(), temp.resolve("signed"), SigningConfig.defaultDebug());
        assertEquals(2, signed.size());
        for (Path p : signed) {
            assertTrue(Files.isRegularFile(p));
        }
    }

    @Test
    void blocksZipBombAndPathTraversalInSplitBundle() throws Exception {
        Path zipBomb = temp.resolve("bomb.apks");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipBomb))) {
            zos.putNextEntry(new ZipEntry("base.apk"));
            zos.write(new byte[2048]);
            zos.closeEntry();
        }
        assertThrows(java.io.IOException.class, () ->
                SplitApkSupport.extractBundle(zipBomb, temp.resolve("out-bomb"), 512, 1024));

        Path traversal = temp.resolve("evil.apks");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(traversal))) {
            zos.putNextEntry(new ZipEntry("../evil.apk"));
            zos.write(new byte[]{1, 2, 3});
            zos.closeEntry();
        }
        assertThrows(java.io.IOException.class, () ->
                SplitApkSupport.extractBundle(traversal, temp.resolve("out-evil")));

        Path drivePath = temp.resolve("drive.apks");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(drivePath))) {
            zos.putNextEntry(new ZipEntry("C:\\temp\\evil.apk"));
            zos.write(new byte[]{1, 2, 3});
            zos.closeEntry();
        }
        assertThrows(java.io.IOException.class, () ->
                SplitApkSupport.extractBundle(drivePath, temp.resolve("out-drive")));

        Path tooMany = temp.resolve("many.apks");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tooMany))) {
            for (int i = 0; i < 4; i++) {
                zos.putNextEntry(new ZipEntry("split" + i + ".apk"));
                zos.write(new byte[]{1, 2});
                zos.closeEntry();
            }
        }
        Path outMany = temp.resolve("out-many");
        assertThrows(java.io.IOException.class, () ->
                SplitApkSupport.extractBundle(tooMany, outMany, 1024, 4096, 2));
        assertFalse(Files.exists(outMany.resolve("split0.apk")), "Partial extraction must be cleaned up on error");
    }
}

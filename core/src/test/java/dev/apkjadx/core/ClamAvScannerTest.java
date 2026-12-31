package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ClamAvScannerTest {
    @TempDir Path temp;

    @Test
    void detectsHdbHashAndNdbWildcardSignaturesInsideApk() throws Exception {
        String eicar = "X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*";
        Path apk = temp.resolve("suspect.apk");
        try (var zout = new ZipOutputStream(Files.newOutputStream(apk))) {
            zout.putNextEntry(new ZipEntry("classes.dex"));
            zout.write(new byte[]{0x64, 0x65, 0x78, 0x0A, 0x30, 0x33, 0x35, 0x00, 0x77});
            zout.closeEntry();

            zout.putNextEntry(new ZipEntry("assets/payload.bin"));
            zout.write(eicar.getBytes(StandardCharsets.US_ASCII));
            zout.closeEntry();
        }

        Path sigDir = Files.createDirectories(temp.resolve("sigs"));
        Files.writeString(sigDir.resolve("android.hdb"), Files.readString(Path.of("signatures/android.hdb")));
        Files.writeString(sigDir.resolve("android.ndb"), Files.readString(Path.of("signatures/android.ndb")));

        var db = ClamAvScanner.loadFromDir(sigDir, "repo-test");
        assertTrue(db.totalCount() >= 4);

        var report = ClamAvScanner.scanApk(apk, db);
        assertTrue(report.infected(), "Expected ClamAV detections in suspect.apk");
        assertTrue(report.detections().stream().anyMatch(d -> d.signatureName().equals("Eicar-Test-Signature")));
        assertTrue(report.detections().stream().anyMatch(d -> d.entryPath().equals("assets/payload.bin")));
    }
}

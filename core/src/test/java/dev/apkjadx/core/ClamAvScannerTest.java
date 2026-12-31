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

    @Test
    void parsesClamAvCvdArchiveAndFiltersAndroidSignatures() throws Exception {
        Path cvd = temp.resolve("daily.cvd");
        byte[] hdr = new byte[512];
        byte[] tag = "ClamAV-VDB:31 Dec 2026:1:2:90:md5:dsig:builder:1".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(tag, 0, hdr, 0, tag.length);

        var tarOut = new java.io.ByteArrayOutputStream();
        byte[] ndbBytes = "Andr.Trojan.Test:0:*:6465780a30333500\nWin.Trojan.Ignore:0:*:4d5a9000\n".getBytes(StandardCharsets.UTF_8);
        byte[] tarHdr = new byte[512];
        byte[] fn = "daily.ndb".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(fn, 0, tarHdr, 0, fn.length);
        byte[] sz = String.format("%011o\0", ndbBytes.length).getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(sz, 0, tarHdr, 124, sz.length);
        tarOut.write(tarHdr);
        tarOut.write(ndbBytes);
        int pad = (512 - (ndbBytes.length % 512)) % 512;
        tarOut.write(new byte[pad]);
        tarOut.write(new byte[1024]);

        var bodyOut = new java.io.ByteArrayOutputStream();
        bodyOut.write(hdr);
        try (var gz = new java.util.zip.GZIPOutputStream(bodyOut)) {
            gz.write(tarOut.toByteArray());
        }
        Files.write(cvd, bodyOut.toByteArray());

        var db = ClamAvScanner.loadFromCvd(cvd);
        assertEquals(1, db.ndbSigs().size());
        assertEquals("Andr.Trojan.Test", db.ndbSigs().get(0).name());
    }
}

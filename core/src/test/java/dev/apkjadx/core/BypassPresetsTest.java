package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BypassPresetsTest {
    @Test
    void detectsAndPatchesSslPinningAndRootChecks() {
        String smali = """
                .class public Lokhttp3/CertificatePinner;
                .super Ljava/lang/Object;

                .method public final check(Ljava/lang/String;Ljava/util/List;)V
                    .locals 1
                    new-instance v0, Ljavax/net/ssl/SSLPeerUnverifiedException;
                    throw v0
                .end method

                .method public isDeviceRooted()Z
                    .locals 1
                    const-string v0, "/system/xbin/su"
                    const/4 v0, 0x1
                    return v0
                .end method
                """;
        var candidates = BypassPresets.scanClass("okhttp3.CertificatePinner", smali);
        assertEquals(2, candidates.size());
        assertEquals("SSL Pinning", candidates.get(0).category());
        assertTrue(candidates.get(0).patchedSmali().contains("return-void"));
        assertEquals("Root Detection", candidates.get(1).category());
        assertTrue(candidates.get(1).patchedSmali().contains("const/4 v0, 0x0"));
    }
}

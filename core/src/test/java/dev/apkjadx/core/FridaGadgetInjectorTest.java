package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class FridaGadgetInjectorTest {
    @TempDir Path temp;

    @Test
    void injectsGadgetSoConfigClinitAndManifestPermissions() throws Exception {
        Path ws = temp.resolve("apktool");
        Files.createDirectories(ws.resolve("smali/com/example"));
        Files.writeString(ws.resolve("AndroidManifest.xml"), """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example">
                    <application android:label="Demo" android:extractNativeLibs="false">
                        <activity android:name=".MainActivity">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN"/>
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
                """);
        Files.writeString(ws.resolve("smali/com/example/MainActivity.smali"), """
                .class public Lcom/example/MainActivity;
                .super Landroid/app/Activity;
                .method public constructor <init>()V
                    .locals 0
                    invoke-direct {p0}, Landroid/app/Activity;-><init>()V
                    return-void
                .end method
                """);

        Path fakeSo = temp.resolve("frida-gadget.so");
        Files.write(fakeSo, new byte[]{0x7F, 'E', 'L', 'F'});

        FridaGadgetInjector.inject(ws, fakeSo, "arm64-v8a", null, "{\"interaction\":{\"type\":\"listen\"}}");

        assertTrue(Files.isRegularFile(ws.resolve("lib/arm64-v8a/libfrida-gadget.so")));
        assertTrue(Files.isRegularFile(ws.resolve("lib/arm64-v8a/libfrida-gadget.config.so")));

        String patchedSmali = Files.readString(ws.resolve("smali/com/example/MainActivity.smali"));
        assertTrue(patchedSmali.contains(".method static constructor <clinit>()V"));
        assertTrue(patchedSmali.contains("const-string v0, \"frida-gadget\""));
        assertTrue(patchedSmali.contains("Ljava/lang/System;->loadLibrary(Ljava/lang/String;)V"));

        String manifest = Files.readString(ws.resolve("AndroidManifest.xml"));
        assertTrue(manifest.contains("android.permission.INTERNET"));
        assertTrue(manifest.contains("android:extractNativeLibs=\"true\""));
    }

    @Test
    void injectsIntoExistingClinitAndBumpsLocals() {
        String existing = """
                .class public Lcom/example/App;
                .super Landroid/app/Application;
                .method static constructor <clinit>()V
                    .locals 0
                    return-void
                .end method
                """;
        String patched = FridaGadgetInjector.injectLoadLibraryInSmali(existing, "frida-gadget");
        assertTrue(patched.contains(".locals 1"));
        assertTrue(patched.contains("const-string v0, \"frida-gadget\""));
        assertEquals(1, patched.split("<clinit>\\(\\)V", -1).length - 1);
    }
}

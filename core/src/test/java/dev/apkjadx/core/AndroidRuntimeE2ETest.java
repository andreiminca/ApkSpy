package dev.apkjadx.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real Android Emulator / Device runtime validation:
 * Import -> Decompile -> Patch -> Rebuild -> Sign -> adb install -> am start -> logcat/pidof assertions.
 * Skipped via Assumptions when no booted ADB device is attached (e.g. headless GitHub Actions).
 */
class AndroidRuntimeE2ETest {
    @TempDir Path temp;

    private static Path findAdb() {
        String env = System.getenv("ANDROID_HOME");
        Path sdk = (env != null && !env.isBlank())
                ? Path.of(env)
                : Path.of(System.getProperty("user.home"), "AppData", "Local", "Android", "Sdk");
        return sdk.resolve("platform-tools").resolve(
                System.getProperty("os.name").toLowerCase().contains("win") ? "adb.exe" : "adb");
    }

    private static String run(List<String> cmd, int timeoutSec) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        var reader = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                return new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                return "";
            }
        });
        if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IllegalStateException("Command timed out: " + cmd);
        }
        return reader.get(5, TimeUnit.SECONDS);
    }

    @Test
    void installsLaunchesAndVerifiesPatchedSampleApkOnBootedEmulator() throws Exception {
        Path adb = findAdb();
        Assumptions.assumeTrue(Files.isRegularFile(adb), "adb not found");
        String devices = run(List.of(adb.toString(), "devices"), 10);
        boolean hasOnline = devices.lines().anyMatch(l -> l.trim().endsWith("\tdevice"));
        Assumptions.assumeTrue(hasOnline, "No booted Android device/emulator attached");

        Path sample = Path.of("sample/build/sample.apk");
        if (!Files.isRegularFile(sample)) sample = Path.of("../sample/build/sample.apk");
        Assumptions.assumeTrue(Files.isRegularFile(sample), "sample/build/sample.apk required");

        try (var res = new IngestionPipeline().ingest(sample, temp.resolve("rt-ws"))) {
            Path smaliFile = SmaliPatcher.resolveClassSmali(res.workspace().apktoolDir(), "dev.apkjadx.sample.MainActivity");
            String smali = Files.readString(smaliFile, StandardCharsets.UTF_8).replace("\r\n", "\n");
            String[] lines = smali.split("\n", -1);
            int targetLine = -1;
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].trim().startsWith(".method ") && lines[i].contains("onCreate(")) {
                    for (int j = i + 1; j < lines.length; j++) {
                        if (lines[j].trim().startsWith(".locals ")) {
                            targetLine = j;
                            break;
                        }
                    }
                    break;
                }
            }
            assertTrue(targetLine > 0, "Expected onCreate() .locals in MainActivity.smali");
            var snippet = SnippetInjector.compileSnippet("android.util.Log.i(\"ApkSpyRuntime\", \"RUNTIME_OK\");");
            String patched = SnippetInjector.spliceIntoClass(smali, targetLine, snippet);
            Files.writeString(smaliFile, patched, StandardCharsets.UTF_8);

            Path signed = new ApktoolFacade().sign(res.workspace());
            assertTrue(Files.isRegularFile(signed));

            String installOut = run(List.of(adb.toString(), "install", "-r", signed.toString()), 60);
            assertTrue(installOut.contains("Success"), "adb install failed: " + installOut);

            run(List.of(adb.toString(), "logcat", "-c"), 10);
            String launchOut = run(List.of(adb.toString(), "shell", "am", "start", "-W", "-n", "dev.apkjadx.sample/.MainActivity"), 30);
            assertTrue(launchOut.contains("Complete") || launchOut.contains("Status: ok"), "Launch failed: " + launchOut);
            Thread.sleep(2000);

            String pid = run(List.of(adb.toString(), "shell", "pidof", "dev.apkjadx.sample"), 10).trim();
            assertFalse(pid.isEmpty(), "Expected dev.apkjadx.sample process to be alive after launch");

            String logs = run(List.of(adb.toString(), "logcat", "-d", "-v", "brief", "-t", "500"), 15);
            assertTrue(logs.contains("RUNTIME_OK"), "Expected injected RUNTIME_OK log in logcat");
            assertFalse(logs.contains("VerifyError"), "Unexpected VerifyError in logcat");
            assertFalse(logs.contains("ClassNotFoundException"), "Unexpected ClassNotFoundException in logcat");
            assertFalse(logs.contains("FATAL EXCEPTION: main"), "Unexpected FATAL EXCEPTION in logcat");
        }
    }
}

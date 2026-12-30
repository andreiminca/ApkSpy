package dev.apkjadx.core;

import javax.tools.ToolProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Non-destructive environment diagnostics for Java, javac, Android SDK, ADB, and Demo Workspace.
 * Never installs or downloads external tools automatically.
 */
public final class EnvironmentDiagnostics {
    public record Report(
            String javaVersion,
            boolean javacAvailable,
            Path sdkRoot,
            boolean d8Found,
            boolean apksignerFound,
            boolean adbFound,
            List<String> avds,
            Path demoApk,
            List<String> guidance
    ) {
        public boolean canDecompileAndInspect() { return true; }
        public boolean canCompileAndRebuild() { return javacAvailable && d8Found && apksignerFound; }
        public boolean canDebugOnEmulator() { return adbFound && !avds.isEmpty(); }
    }

    private EnvironmentDiagnostics() {}

    public static Report inspect() {
        String javaVer = System.getProperty("java.version", "unknown");
        boolean javacOk = ToolProvider.getSystemJavaCompiler() != null;

        Path sdk = locateSdk();
        boolean d8 = sdk != null && latestIn(sdk.resolve("build-tools"), "lib/d8.jar") != null;
        boolean signer = sdk != null && latestIn(sdk.resolve("build-tools"), "lib/apksigner.jar") != null;
        String adbName = System.getProperty("os.name", "").toLowerCase().contains("win") ? "adb.exe" : "adb";
        boolean adb = sdk != null && Files.isRegularFile(sdk.resolve("platform-tools").resolve(adbName));

        List<String> avds = List.of();
        try {
            avds = EmulatorManager.listAvds().stream().map(EmulatorManager.AvdInfo::name).toList();
        } catch (Exception ignored) {}

        Path demo = locateDemoApk();

        List<String> guidance = new ArrayList<>();
        if (!javacOk) {
            guidance.add("JDK compiler (javac) not detected — Java/Smali snippet injection & rebuild require a full JDK 21+ (read-only decompilation & CFG/Security inspection still work).");
        }
        if (sdk == null || !d8 || !signer) {
            guidance.add("Android SDK build-tools (d8.jar / apksigner.jar) not found — set ANDROID_HOME or use the bundled Windows package for APK rebuilding & signing.");
        }
        if (!adb) {
            guidance.add("ADB (platform-tools) not found — live device install, Logcat, Traffic Proxy setup, and JDWP debugging require Android platform-tools.");
        } else if (avds.isEmpty()) {
            guidance.add("No local AVDs found — create an emulator in Android Studio Device Manager or connect a physical device with USB Debugging.");
        }
        if (guidance.isEmpty()) {
            guidance.add("All components detected: offline analysis, Java/Smali compilation, APK rebuild/signing, and ADB/emulator runtime workflows are ready.");
        }

        return new Report(javaVer, javacOk, sdk, d8, signer, adb, avds, demo, List.copyOf(guidance));
    }

    public static Path locateDemoApk() {
        for (String rel : List.of("demo/sample.apk", "tools/demo/sample.apk", "sample/build/sample.apk", "../sample/build/sample.apk")) {
            Path p = Path.of(rel).toAbsolutePath().normalize();
            if (Files.isRegularFile(p)) return p;
        }
        return null;
    }

    private static Path locateSdk() {
        for (String env : List.of("ANDROID_HOME", "ANDROID_SDK_ROOT")) {
            String v = System.getenv(env);
            if (v != null && !v.isBlank() && Files.isDirectory(Path.of(v))) return Path.of(v);
        }
        for (Path candidate : List.of(
                Path.of("tools/sdk"),
                Path.of(System.getProperty("user.home"), "AppData", "Local", "Android", "Sdk"),
                Path.of(System.getProperty("user.home"), "Android", "Sdk"),
                Path.of(System.getProperty("user.home"), "Library", "Android", "sdk"))) {
            if (Files.isDirectory(candidate)) return candidate.toAbsolutePath().normalize();
        }
        return null;
    }

    private static Path latestIn(Path parent, String sub) {
        if (!Files.isDirectory(parent)) return null;
        try (var s = Files.list(parent)) {
            return s.sorted().map(p -> p.resolve(sub)).filter(Files::isRegularFile).reduce((a, b) -> b).orElse(null);
        } catch (Exception e) {
            return null;
        }
    }
}

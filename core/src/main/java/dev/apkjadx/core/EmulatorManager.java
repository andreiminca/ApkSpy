package dev.apkjadx.core;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Discovers and controls local Android Virtual Devices (AVDs) and running emulators. */
public final class EmulatorManager {
    public record AvdInfo(String name, String target, String abi, String ramMb, String runningSerial) {
        public boolean isRunning() { return runningSerial != null && !runningSerial.isBlank(); }
    }

    public static Path emulatorExe() {
        String exe = java.io.File.separatorChar == '\\' ? "emulator.exe" : "emulator";
        List<Path> candidates = new ArrayList<>();
        candidates.add(ApktoolFacade.sdk().resolve("emulator").resolve(exe));
        String ah = System.getenv("ANDROID_HOME");
        if (ah != null && !ah.isBlank()) candidates.add(Path.of(ah, "emulator", exe));
        String asr = System.getenv("ANDROID_SDK_ROOT");
        if (asr != null && !asr.isBlank()) candidates.add(Path.of(asr, "emulator", exe));
        String local = System.getenv("LOCALAPPDATA");
        if (local != null && !local.isBlank()) candidates.add(Path.of(local, "Android", "Sdk", "emulator", exe));
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) return p;
        }
        return Path.of(exe);
    }

    public static List<AvdInfo> listAvds() throws IOException, InterruptedException {
        Path emu = emulatorExe();
        Process p = new ProcessBuilder(emu.toString(), "-list-avds").redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        if (p.waitFor() != 0) throw new IOException("emulator -list-avds failed:\n" + out);

        Map<String, String> runningByAvd = runningEmulators();
        Path avdHome = Path.of(System.getProperty("user.home"), ".android", "avd");
        List<AvdInfo> result = new ArrayList<>();
        for (String line : out.split("\\R")) {
            String name = line.trim();
            if (name.isEmpty() || name.startsWith("INFO") || name.startsWith("WARNING")) continue;
            Map<String, String> cfg = readConfig(avdHome.resolve(name + ".avd").resolve("config.ini"));
            String target = cfg.getOrDefault("tag.display", cfg.getOrDefault("image.sysdir.1", ""));
            if (target.contains("android-")) {
                int idx = target.indexOf("android-");
                int slash = target.indexOf('/', idx);
                target = slash > idx ? target.substring(idx, slash) : target.substring(idx);
            }
            String abi = cfg.getOrDefault("abi.type", "");
            String ram = cfg.getOrDefault("hw.ramSize", "");
            result.add(new AvdInfo(name, target, abi, ram, runningByAvd.get(name)));
        }
        return result;
    }

    private static Map<String, String> runningEmulators() {
        Map<String, String> map = new HashMap<>();
        try {
            for (var dev : ApktoolFacade.listDevices()) {
                if (dev.serial().startsWith("emulator-") && "device".equals(dev.state())) {
                    String avdName = queryAvdName(dev.serial());
                    if (!avdName.isEmpty()) map.put(avdName, dev.serial());
                }
            }
        } catch (Exception ignored) {}
        return map;
    }

    private static String queryAvdName(String serial) {
        try {
            Process p = new ProcessBuilder(ApktoolFacade.adb().toString(), "-s", serial, "emu", "avd", "name")
                    .redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes());
            if (p.waitFor() == 0) {
                for (String line : out.split("\\R")) {
                    String t = line.trim();
                    if (!t.isEmpty() && !t.equals("OK") && !t.startsWith("error:")) return t;
                }
            }
        } catch (Exception ignored) {}
        try {
            Process p = new ProcessBuilder(ApktoolFacade.adb().toString(), "-s", serial, "shell", "getprop", "ro.boot.qemu.avd_name")
                    .redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes()).trim();
            if (p.waitFor() == 0 && !out.isEmpty()) return out;
        } catch (Exception ignored) {}
        return "";
    }

    private static Map<String, String> readConfig(Path ini) {
        Map<String, String> map = new HashMap<>();
        if (!Files.isRegularFile(ini)) return map;
        try {
            for (String line : Files.readAllLines(ini)) {
                int eq = line.indexOf('=');
                if (eq > 0) map.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
            }
        } catch (IOException ignored) {}
        return map;
    }

    public static Process startAvd(String name, boolean coldBoot, boolean writableSystem, boolean headless, boolean wipeData) throws IOException {
        List<String> cmd = new ArrayList<>();
        cmd.add(emulatorExe().toString());
        cmd.add("-avd");
        cmd.add(name);
        if (coldBoot) cmd.add("-no-snapshot-load");
        if (writableSystem) cmd.add("-writable-system");
        if (headless) cmd.add("-no-window");
        if (wipeData) cmd.add("-wipe-data");
        return new ProcessBuilder(cmd).redirectErrorStream(true).start();
    }

    public static void stopAvd(String serial) throws IOException, InterruptedException {
        Process p = new ProcessBuilder(ApktoolFacade.adb().toString(), "-s", serial, "emu", "kill")
                .redirectErrorStream(true).start();
        p.waitFor();
    }

    public static List<String> listSnapshots(String serial) throws IOException, InterruptedException {
        String out = runEmuCmd(serial, "avd", "snapshot", "list");
        return parseSnapshots(out);
    }

    static List<String> parseSnapshots(String out) {
        List<String> snaps = new ArrayList<>();
        boolean inTable = false;
        for (String line : out.split("\\R")) {
            String t = line.trim();
            if (t.isEmpty() || t.equals("OK") || t.startsWith("List of")) continue;
            if (t.startsWith("ID") && t.contains("TAG")) { inTable = true; continue; }
            if (t.startsWith("---")) continue;
            if (inTable) {
                String[] parts = t.split("\\s+");
                if (parts.length >= 2) snaps.add(parts[1]);
            } else {
                snaps.add(t.split("\\s+")[0]);
            }
        }
        return snaps;
    }

    public static String saveSnapshot(String serial, String name) throws IOException, InterruptedException {
        return runEmuCmd(serial, "avd", "snapshot", "save", name);
    }

    public static String loadSnapshot(String serial, String name) throws IOException, InterruptedException {
        return runEmuCmd(serial, "avd", "snapshot", "load", name);
    }

    public static String deleteSnapshot(String serial, String name) throws IOException, InterruptedException {
        return runEmuCmd(serial, "avd", "snapshot", "delete", name);
    }

    private static String runEmuCmd(String serial, String... args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>();
        cmd.add(ApktoolFacade.adb().toString());
        cmd.add("-s");
        cmd.add(serial);
        cmd.add("emu");
        cmd.addAll(Arrays.asList(args));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        if (p.waitFor() != 0) throw new IOException("adb emu failed:\n" + out);
        return out.trim();
    }
}

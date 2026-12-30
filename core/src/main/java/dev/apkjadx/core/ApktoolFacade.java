package dev.apkjadx.core;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class ApktoolFacade {
    static final Path BIN = Path.of(System.getProperty("java.home"), "bin");
    static final String JAVA = BIN.resolve("java").toString();
    static Path jar() {
        var local = Path.of("tools/apktool.jar").toAbsolutePath();
        try {
            var installed = Path.of(ApktoolFacade.class.getProtectionDomain().getCodeSource()
                    .getLocation().toURI()).getParent().getParent().resolve("tools/apktool.jar");
            if (Files.isRegularFile(installed)) return installed;
        } catch (Exception e) { throw new IllegalStateException("Cannot locate Apktool",e); }
        return local;
    }
    public static final ThreadLocal<java.util.function.Consumer<String>> events =
            ThreadLocal.withInitial(() -> message -> {});
    static void run(Object... args) throws IOException, InterruptedException {
        var argv=Arrays.stream(args).map(Object::toString).toList();
        String stage=argv.get(0).equals(JAVA) ?
                (argv.contains("com.android.tools.r8.D8") ? "D8" : Path.of(argv.get(2)).getFileName()+" "+argv.get(3))
                : Path.of(argv.get(0)).getFileName().toString();
        var listener = events.get();
        listener.accept(stage+" started");
        Process p;
        try { p=new ProcessBuilder(argv).redirectErrorStream(true).start(); }
        catch(IOException ex){throw new IOException(stage+" could not start",ex);}
        var log = new StringBuilder();
        try (var reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println(line);
                log.append(line).append('\n');
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("WARNING:")) {
                    listener.accept(stage + ": " + trimmed.replaceFirst("^I:\\s*", ""));
                }
            }
        }
        int code;
        if (!p.waitFor(300, java.util.concurrent.TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IOException(stage + " timed out after 300s\n" + log);
        }
        code = p.exitValue();
        String report=stage+" exit "+code+"\n"+log;
        listener.accept(report);
        if(code!=0) throw new IOException(report);
    }
    public void decode(Path apk, Path output) throws IOException, InterruptedException {
        decode(apk, output, false);
    }
    public void decode(Path apk, Path output, boolean skipResources) throws IOException, InterruptedException {
        if (skipResources) {
            run(JAVA,"-jar",jar(),"d","-r","-o",output,apk);
            return;
        }
        run(JAVA,"-jar",jar(),"d","-o",output,apk);
        var metadata = Files.readAllLines(output.resolve("apktool.yml"));
        if (metadata.stream().anyMatch(l -> l.trim().equals("packageId: 0"))
                && metadata.stream().anyMatch(l -> l.trim().equals("packageName:"))) {
            Files.move(output,output.resolveSibling("empty-resource-decode"));
            run(JAVA,"-jar",jar(),"d","-r","-o",output,apk);
        }
    }
    public void build(Path decoded, Path output) throws IOException, InterruptedException {
        run(JAVA,"-jar",jar(),"b","-f",decoded,"-o",output);
    }
    public void installFramework(Path frameworkApk) throws IOException, InterruptedException {
        run(JAVA, "-jar", jar(), "if", frameworkApk);
    }
    static Path sdk() {
        Path bundled=jar().resolveSibling("sdk");
        if(Files.isDirectory(bundled)) return bundled;
        return Path.of(System.getenv().getOrDefault("ANDROID_HOME",
                System.getenv().getOrDefault("ANDROID_SDK_ROOT",System.getenv("LOCALAPPDATA")+"/Android/Sdk")));
    }
    static Path tool(String dir, String file) throws IOException {
        try(var paths = Files.list(sdk().resolve(dir))) {
            return paths.map(p -> p.resolve(file)).filter(Files::isRegularFile)
                    .max(Comparator.naturalOrder()).orElseThrow(() -> new IOException("Missing SDK "+file));
        }
    }
    public record AdbDevice(String serial, String state, String model) {
        @Override public String toString() {
            String name = (model != null && !model.isBlank()) ? model + " (" + serial + ")" : serial;
            return "device".equals(state) ? name : name + " [" + state + "]";
        }
    }
    public static Path adb() {
        String exe = File.separatorChar == '\\' ? "adb.exe" : "adb";
        Path bundled = sdk().resolve("platform-tools").resolve(exe);
        return Files.isRegularFile(bundled) ? bundled : Path.of(exe);
    }
    public static List<AdbDevice> listDevices() throws IOException, InterruptedException {
        Process p = new ProcessBuilder(adb().toString(), "devices", "-l").redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        if (p.waitFor() != 0) throw new IOException("adb devices failed:\n" + out);
        List<AdbDevice> list = new ArrayList<>();
        for (String line : out.split("\\R")) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("List of devices") || line.startsWith("*")) continue;
            String[] parts = line.split("\\s+");
            if (parts.length < 2) continue;
            String serial = parts[0], state = parts[1], model = "";
            for (int i = 2; i < parts.length; i++) {
                if (parts[i].startsWith("model:")) { model = parts[i].substring(6).replace('_', ' '); break; }
            }
            list.add(new AdbDevice(serial, state, model));
        }
        return list;
    }
    public static String install(String serial, Path apk) throws IOException, InterruptedException {
        return installMultiple(serial, List.of(apk));
    }

    public static String installMultiple(String serial, List<Path> apks) throws IOException, InterruptedException {
        if (apks == null || apks.isEmpty()) throw new IllegalArgumentException("No APK files provided");
        List<String> cmd = new ArrayList<>();
        cmd.add(adb().toString());
        if (serial != null && !serial.isBlank()) { cmd.add("-s"); cmd.add(serial); }
        if (apks.size() == 1) {
            cmd.addAll(List.of("install", "-r", "-d", apks.get(0).toString()));
        } else {
            cmd.addAll(List.of("install-multiple", "-r", "-d"));
            for (Path apk : apks) cmd.add(apk.toString());
        }
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes()).trim();
        if (!p.waitFor(120, java.util.concurrent.TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IOException("adb install timed out after 120s:\n" + out);
        }
        int code = p.exitValue();
        if (code != 0) throw new IOException("adb install failed (exit " + code + "):\n" + out);
        return out;
    }
    public static void generateKeystore(Path keystore, String storePass, String alias, String keyPass,
                                        int validityDays, String dname) throws IOException, InterruptedException {
        if (keystore.getParent() != null) Files.createDirectories(keystore.getParent());
        run(BIN.resolve("keytool"), "-genkeypair", "-keystore", keystore, "-storepass", storePass,
                "-keypass", keyPass, "-alias", alias, "-keyalg", "RSA", "-keysize", "2048",
                "-validity", String.valueOf(validityDays), "-dname", dname);
    }
    public static List<String> listAliases(Path keystore, String storePass) throws Exception {
        var ks = java.security.KeyStore.getInstance(keystore.toFile(), storePass.toCharArray());
        return Collections.list(ks.aliases());
    }
    public Path sign(Workspace ws) throws Exception {
        return sign(ws, SigningConfig.defaultDebug());
    }
    public Path sign(Workspace ws, SigningConfig config) throws Exception {
        if (config.makeDebuggable() || config.trustUserCa()) {
            patchManifestForDebug(ws.apktoolDir(), config.makeDebuggable(), config.trustUserCa());
        }
        Path dir = Files.createTempDirectory(ws.root(),"build-");
        Path raw = dir.resolve("unsigned.apk");
        Path out = config.output() != null ? config.output() : dir.resolve("signed.apk");
        build(ws.apktoolDir(), raw);
        return signApkFile(raw, out, config);
    }

    public static Path signApkFile(Path unsignedApk, Path out, SigningConfig config) throws Exception {
        Path dir = out.getParent() != null ? out.getParent() : unsignedApk.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path align = tool("build-tools", File.separatorChar == '\\' ? "zipalign.exe" : "zipalign");
        Path toSign = unsignedApk;
        if (config.align()) {
            Path aligned = Files.createTempFile(dir, "aligned-", ".apk");
            run(align, "-f", "-P", "16", "4", unsignedApk, aligned);
            toSign = aligned;
        }
        Path key = config.keystore() != null ? config.keystore() : SigningConfig.defaultDebugKeystore();
        String storePass = config.storePassword() != null ? config.storePassword() : "android";
        String alias = config.alias();
        String keyPass = config.keyPassword();
        if (Files.notExists(key)) {
            if (key.equals(SigningConfig.defaultDebugKeystore())) {
                generateKeystore(key, "android", "debug", "android", 10000, "CN=ApkStudio Debug");
            } else {
                throw new NoSuchFileException("Keystore not found: " + key);
            }
        }
        Path signer = tool("build-tools", "lib/apksigner.jar");
        List<Object> cmd = new ArrayList<>(List.of(JAVA, "-jar", signer, "sign",
                "--ks", key, "--ks-pass", "pass:" + storePass));
        if (alias != null && !alias.isBlank()) {
            cmd.add("--ks-key-alias");
            cmd.add(alias);
        }
        if (keyPass != null && !keyPass.isEmpty()) {
            cmd.add("--key-pass");
            cmd.add("pass:" + keyPass);
        }
        cmd.add("--v1-signing-enabled");
        cmd.add(String.valueOf(config.v1()));
        cmd.add("--v2-signing-enabled");
        cmd.add(String.valueOf(config.v2()));
        cmd.add("--v3-signing-enabled");
        cmd.add(String.valueOf(config.v3()));
        cmd.add("--out");
        cmd.add(out);
        cmd.add(toSign);
        run(cmd.toArray());
        if (toSign != unsignedApk) Files.deleteIfExists(toSign);
        run(JAVA, "-jar", signer, "verify", "--verbose", out);
        if (config.align()) run(align, "-c", "-P", "16", "4", out);
        return out;
    }

    private static void patchManifestForDebug(Path decodedDir, boolean debuggable, boolean trustUserCa) throws IOException {
        Path manifest = decodedDir.resolve("AndroidManifest.xml");
        if (!Files.isRegularFile(manifest)) return;
        String xml = Files.readString(manifest);
        if (debuggable) {
            if (xml.contains("android:debuggable=")) {
                xml = xml.replaceAll("android:debuggable=\"[^\"]*\"", "android:debuggable=\"true\"");
            } else {
                xml = xml.replaceFirst("<application\\b", "<application android:debuggable=\"true\"");
            }
        }
        if (trustUserCa) {
            Path xmlDir = Files.createDirectories(decodedDir.resolve("res/xml"));
            Path nsc = xmlDir.resolve("apkspy_network_security.xml");
            Files.writeString(nsc,
                    "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                    + "<network-security-config>\n"
                    + "    <base-config cleartextTrafficPermitted=\"true\">\n"
                    + "        <trust-anchors>\n"
                    + "            <certificates src=\"system\" />\n"
                    + "            <certificates src=\"user\" />\n"
                    + "        </trust-anchors>\n"
                    + "    </base-config>\n"
                    + "</network-security-config>\n");
            if (xml.contains("android:networkSecurityConfig=")) {
                xml = xml.replaceAll("android:networkSecurityConfig=\"[^\"]*\"", "android:networkSecurityConfig=\"@xml/apkspy_network_security\"");
            } else {
                xml = xml.replaceFirst("<application\\b", "<application android:networkSecurityConfig=\"@xml/apkspy_network_security\"");
            }
        }
        Files.writeString(manifest, xml);
    }
}

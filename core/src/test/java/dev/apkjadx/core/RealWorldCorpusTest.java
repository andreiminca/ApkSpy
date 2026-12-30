package dev.apkjadx.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Reproducible E2E validation corpus exercising inner classes, lambdas, try/catch,
 * Multi-DEX, SnippetInjector, SnapshotManager, CFG/CallGraph, and SecurityAnalysisRules.
 */
class RealWorldCorpusTest {
    @TempDir Path temp;

    private static Path findSdk() {
        String env = System.getenv("ANDROID_HOME");
        if (env != null && Files.isDirectory(Path.of(env))) return Path.of(env);
        return Path.of(System.getProperty("user.home"), "AppData", "Local", "Android", "Sdk");
    }

    private static Path latestMatch(Path dir, String fileName) throws Exception {
        if (!Files.isDirectory(dir)) return null;
        try (var s = Files.list(dir)) {
            return s.sorted().map(p -> p.resolve(fileName)).filter(Files::isRegularFile)
                    .reduce((a, b) -> b).orElse(null);
        }
    }

    @Test
    void validatesJavaLambdaInnerClassTryCatchMultiDexCorpusEndToEnd() throws Exception {
        Path sample = Path.of("sample/build/sample.apk");
        if (!Files.isRegularFile(sample)) sample = Path.of("../sample/build/sample.apk");
        Assumptions.assumeTrue(Files.isRegularFile(sample), "Run sample/build.ps1 first");

        Path sdk = findSdk();
        Path androidJar = latestMatch(sdk.resolve("platforms"), "android.jar");
        Path d8Bat = latestMatch(sdk.resolve("build-tools"), System.getProperty("os.name").toLowerCase().contains("win") ? "d8.bat" : "d8");
        Assumptions.assumeTrue(androidJar != null && d8Bat != null, "Android SDK platforms/build-tools required");

        // 1. Build a secondary DEX with inner class, lambda, try/catch, and security indicators
        Path srcDir = Files.createDirectories(temp.resolve("corpus-src/dev/apkjadx/corpus"));
        Files.writeString(srcDir.resolve("CorpusTarget.java"), """
                package dev.apkjadx.corpus;
                import java.util.Random;
                public class CorpusTarget {
                    public static class Helper {
                        public String tag() { return "AES/ECB/PKCS5Padding"; }
                    }
                    public String run(String input) {
                        Runnable r = () -> System.out.println(input);
                        r.run();
                        try {
                            Random rnd = new Random();
                            return new Helper().tag() + ":" + rnd.nextInt(10);
                        } catch (RuntimeException ex) {
                            return "err";
                        }
                    }
                }
                """, StandardCharsets.UTF_8);

        Path clsOut = Files.createDirectories(temp.resolve("corpus-classes"));
        var javac = javax.tools.ToolProvider.getSystemJavaCompiler();
        assertNotNull(javac);
        int rc = javac.run(null, null, null,
                "-source", "8", "-target", "8",
                "-cp", androidJar.toString(),
                "-d", clsOut.toString(),
                srcDir.resolve("CorpusTarget.java").toString());
        assertEquals(0, rc, "CorpusTarget.java must compile");

        Path dexOut = Files.createDirectories(temp.resolve("corpus-dex"));
        List<String> d8Cmd = new ArrayList<>();
        d8Cmd.add(d8Bat.toString());
        d8Cmd.add("--min-api");
        d8Cmd.add("24");
        d8Cmd.add("--lib");
        d8Cmd.add(androidJar.toString());
        d8Cmd.add("--output");
        d8Cmd.add(dexOut.toString());
        try (var walk = Files.walk(clsOut)) {
            walk.filter(p -> p.toString().endsWith(".class")).map(Path::toString).forEach(d8Cmd::add);
        }
        Process d8 = new ProcessBuilder(d8Cmd).redirectErrorStream(true).start();
        String d8Log = new String(d8.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, d8.waitFor(), "d8 failed: " + d8Log);
        byte[] classes2Dex = Files.readAllBytes(dexOut.resolve("classes.dex"));

        // 2. Package into Multi-DEX corpus.apk
        Path corpusApk = temp.resolve("corpus.apk");
        try (var zin = new ZipInputStream(Files.newInputStream(sample));
             var zout = new ZipOutputStream(Files.newOutputStream(corpusApk))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                if (e.getName().equals("classes2.dex")) continue;
                zout.putNextEntry(new ZipEntry(e.getName()));
                zin.transferTo(zout);
                zout.closeEntry();
            }
            zout.putNextEntry(new ZipEntry("classes2.dex"));
            zout.write(classes2Dex);
            zout.closeEntry();
        }

        // 3. Ingest -> Snapshot -> CFG & CallGraph -> Security Rules -> Patch -> Rebuild & Sign
        try (var res = new IngestionPipeline().ingest(corpusApk, temp.resolve("ws"))) {
            var snapMgr = new SnapshotManager(corpusApk);
            var snap = snapMgr.createSnapshot("corpus-baseline", new SessionState());
            assertNotNull(snapMgr.restoreSnapshot(snap.name()));

            Path targetSmali = res.workspace().apktoolDir().resolve("smali_classes2/dev/apkjadx/corpus/CorpusTarget.smali");
            assertTrue(Files.isRegularFile(targetSmali), "CorpusTarget.smali must be in smali_classes2");
            String smali = Files.readString(targetSmali, StandardCharsets.UTF_8);

            // CFG + CallGraph checks
            var cg = new CallGraphBuilder();
            cg.indexClass("dev.apkjadx.corpus.CorpusTarget", smali);
            assertFalse(cg.outgoingCalls("dev.apkjadx.corpus.CorpusTarget->run(Ljava/lang/String;)Ljava/lang/String;").isEmpty());
            var cfg = ControlFlowGraphBuilder.build(smali);
            assertTrue(cfg.blocks().size() >= 2);

            // Security rules on inner class Helper
            Path helperSmali = res.workspace().apktoolDir().resolve("smali_classes2/dev/apkjadx/corpus/CorpusTarget$Helper.smali");
            String helperText = Files.readString(helperSmali, StandardCharsets.UTF_8);
            var reg = new AnalysisRuleRegistry();
            SecurityAnalysisRules.registerAll(reg);
            var findings = reg.runAll(new AnalysisRule.Context(
                    "", List.of(new AnalysisRule.Context.ClassSource("dev.apkjadx.corpus.CorpusTarget$Helper", helperText)), List.of()));
            assertTrue(findings.stream().anyMatch(f -> f.ruleId().equals("apkspy.crypto.weak")));

            // Patch CorpusTarget.run(...) with SnippetInjector and rebuild + sign
            String[] lines = smali.replace("\r\n", "\n").split("\n", -1);
            int targetLine = -1;
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].contains("const/16") && lines[i].contains("0xa")) {
                    targetLine = i;
                    break;
                }
            }
            assertTrue(targetLine > 0, "Expected const/16 0xa in CorpusTarget.run");
            String snippet = "android.util.Log.i(\"ApkSpy\", \"corpus-patched\");";
            var compiled = SnippetInjector.compileSnippet(snippet);
            String patched = SnippetInjector.spliceIntoClass(smali, targetLine, compiled);
            Files.writeString(targetSmali, patched, StandardCharsets.UTF_8);
            try {
                Path signed = new ApktoolFacade().sign(res.workspace());
                assertTrue(Files.isRegularFile(signed));
            } catch (Exception ex) {
                String[] pl = patched.split("\n", -1);
                var dbg = new StringBuilder();
                for (int k = Math.max(0, targetLine - 15); k < Math.min(pl.length, targetLine + 15); k++) {
                    dbg.append(k + 1).append(": ").append(pl[k]).append('\n');
                }
                fail("sign failed: " + ex.getMessage() + "\nPatched snippet:\n" + dbg, ex);
            }
        }
    }
}

package dev.apkjadx.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class BenchmarkRunnerTest {
    @TempDir Path temp;

    @Test
    void measuresRealIngestionSnippetCompileDiffAndRebuildTimings() throws Exception {
        Path apk = Path.of("sample/build/sample.apk");
        if (!Files.exists(apk)) apk = Path.of("../sample/build/sample.apk");
        Assumptions.assumeTrue(Files.isRegularFile(apk), "Run sample/build.ps1 first");

        Runtime rt = Runtime.getRuntime();
        long t0 = System.nanoTime();
        try (var session = new IngestionPipeline().ingest(apk, temp.resolve("bench-ws"))) {
            long tIngest = (System.nanoTime() - t0) / 1_000_000;

            var cls = session.jadx().getClasses().stream()
                    .filter(c -> c.getRawName().equals("dev.apkjadx.sample.MainActivity"))
                    .findFirst().orElseThrow();
            long tDecomp0 = System.nanoTime();
            String javaCode = cls.getCode();
            long tDecomp = (System.nanoTime() - tDecomp0) / 1_000_000;
            assertTrue(javaCode.contains("MainActivity"));

            long tSnip0 = System.nanoTime();
            var ctx = SnippetInjector.parseMethodHeader(".method public message()Ljava/lang/String;");
            var compiled = SnippetInjector.compileContextSnippet("android.util.Log.i(\"Bench\", \"ok\");", ctx);
            long tSnip = (System.nanoTime() - tSnip0) / 1_000_000;
            assertTrue(compiled.instructions().stream().anyMatch(l -> l.contains("Log;->i")));

            long tBuild0 = System.nanoTime();
            Path signed = new ApktoolFacade().sign(session.workspace());
            long tBuild = (System.nanoTime() - tBuild0) / 1_000_000;
            assertTrue(Files.isRegularFile(signed));

            long tDiff0 = System.nanoTime();
            var diff = ApkDiff.compare(apk, signed);
            long tDiff = (System.nanoTime() - tDiff0) / 1_000_000;
            assertTrue(diff != null);

            long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
            System.out.printf("BENCHMARK_SAMPLE_APK: os=%s java=%s ingestMs=%d decompMs=%d snippetMs=%d rebuildSignMs=%d apkDiffMs=%d heapMb=%d%n",
                    System.getProperty("os.name"), System.getProperty("java.version"),
                    tIngest, tDecomp, tSnip, tBuild, tDiff, usedMb);
        }
    }
}

package dev.apkjadx.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class BenchmarkRunnerTest {
    @TempDir Path temp;

    private static String stats(long[] samplesNs) {
        long[] s = samplesNs.clone();
        Arrays.sort(s);
        double med = (s[s.length / 2] + s[(s.length - 1) / 2]) / 2.0 / 1_000_000.0;
        double p95 = s[Math.min(s.length - 1, (int) Math.ceil(s.length * 0.95) - 1)] / 1_000_000.0;
        double min = s[0] / 1_000_000.0;
        double max = s[s.length - 1] / 1_000_000.0;
        return String.format("med=%.2fms p95=%.2fms min=%.2fms max=%.2fms", med, p95, min, max);
    }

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
            String javaCode = cls.getCode();
            assertTrue(javaCode.contains("MainActivity"));

            Path smaliPath = SmaliPatcher.resolveClassSmali(session.workspace().apktoolDir(), "dev.apkjadx.sample.MainActivity");
            String smali = Files.readString(smaliPath);
            String manifest = Files.readString(session.workspace().apktoolDir().resolve("AndroidManifest.xml"));

            // Warm-up + 10 iterations for Graph & Security micro-benchmarks
            int iters = 10;
            long[] cfgNs = new long[iters];
            long[] cgNs = new long[iters];
            long[] secNs = new long[iters];
            var reg = new AnalysisRuleRegistry();
            SecurityAnalysisRules.registerAll(reg);
            var ctxRule = new AnalysisRule.Context(manifest, List.of(new AnalysisRule.Context.ClassSource("dev.apkjadx.sample.MainActivity", smali)), List.of());

            for (int w = 0; w < 2; w++) {
                ControlFlowGraphBuilder.build(smali);
                var cg = new CallGraphBuilder();
                cg.indexClass("dev.apkjadx.sample.MainActivity", smali);
                ManifestRiskAnalyzer.analyze(manifest);
                reg.runAll(ctxRule);
            }
            for (int i = 0; i < iters; i++) {
                long a = System.nanoTime();
                ControlFlowGraphBuilder.build(smali);
                cfgNs[i] = System.nanoTime() - a;

                long b = System.nanoTime();
                var cg = new CallGraphBuilder();
                cg.indexClass("dev.apkjadx.sample.MainActivity", smali);
                cgNs[i] = System.nanoTime() - b;

                long c = System.nanoTime();
                ManifestRiskAnalyzer.analyze(manifest);
                reg.runAll(ctxRule);
                secNs[i] = System.nanoTime() - c;
            }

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
            long peakHeapMb = ManagementFactory.getMemoryPoolMXBeans().stream()
                    .filter(p -> p.getType() == MemoryType.HEAP)
                    .mapToLong(p -> p.getPeakUsage().getUsed())
                    .sum() / (1024 * 1024);

            System.out.printf("BENCHMARK_PHASE5: os=%s arch=%s cpus=%d java=%s ingestMs=%d snippetMs=%d rebuildSignMs=%d apkDiffMs=%d heapUsedMb=%d peakHeapMb=%d cfg=[%s] callGraph=[%s] security=[%s]%n",
                    System.getProperty("os.name"), System.getProperty("os.arch"), rt.availableProcessors(),
                    System.getProperty("java.version"), tIngest, tSnip, tBuild, tDiff, usedMb, peakHeapMb,
                    stats(cfgNs), stats(cgNs), stats(secNs));
        }
    }
}

package jadx.gui.device.debugger;

import jadx.gui.device.debugger.SmaliDebugger.RuntimeBreakpoint;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.net.ServerSocket;
import java.nio.file.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

public class JdwpLiveTest {
    @Test
    void realJdwpBreakpointStepAndRegisterModify(@TempDir Path tmp) throws Exception {
        Path src = tmp.resolve("TargetApp.java");
        Files.writeString(src, """
                public class TargetApp {
                    public static class Helper {
                        public static int compute(int x) {
                            int val = x + 5;
                            return val;
                        }
                    }
                    public static void main(String[] args) {
                        int r = Helper.compute(10);
                        System.out.println("RESULT=" + r);
                    }
                }
                """);
        Path javaHome = Path.of(System.getProperty("java.home"));
        Process compile = new ProcessBuilder(javaHome.resolve("bin/javac").toString(), "-g", "-d", tmp.toString(), src.toString())
                .redirectErrorStream(true).start();
        String compOut = new String(compile.getInputStream().readAllBytes());
        assertEquals(0, compile.waitFor(), "javac failed: " + compOut);

        int jdwpPort;
        try (var ss = new ServerSocket(0)) { jdwpPort = ss.getLocalPort(); }

        Process target = new ProcessBuilder(
                javaHome.resolve("bin/java").toString(),
                "-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=127.0.0.1:" + jdwpPort,
                "-cp", tmp.toString(), "TargetApp")
                .redirectErrorStream(true).start();

        try {
            var reader = new BufferedReader(new InputStreamReader(target.getInputStream()));
            String firstLine = reader.readLine();
            assertNotNull(firstLine);
            assertTrue(firstLine.contains("Listening for transport dt_socket"), "Unexpected JDWP output: " + firstLine);

            BlockingQueue<SuspendInfo> hits = new LinkedBlockingQueue<>();
            SmaliDebugger dbg = SmaliDebugger.attach("127.0.0.1", jdwpPort, hits::offer);

            CompletableFuture<Long> bpReady = new CompletableFuture<>();
            dbg.regClassPrepareEventForBreakpoint("TargetApp$Helper", classID -> {
                try {
                    long mid = dbg.getMethodID(classID, "compute(I)I");
                    var bp = dbg.makeBreakpoint(classID, mid, 0);
                    dbg.setBreakpoint(bp);
                    bpReady.complete(mid);
                } catch (Exception e) {
                    bpReady.completeExceptionally(e);
                }
            });
            dbg.resume();
            dbg.resume();
            assertTrue(bpReady.get(5, TimeUnit.SECONDS) > 0, "compute(I)I breakpoint failed");

            SuspendInfo suspended = hits.poll(5, TimeUnit.SECONDS);
            assertNotNull(suspended, "Breakpoint was not hit");

            // Modify parameter `x` (slot 0) from 10 to 990 at entry, then stepOver!
            var frame = dbg.getCurrentFrame(suspended.getThreadID());
            assertNotNull(frame, "Expected active stack frame");
            boolean modified = dbg.setValueSync(0, RuntimeType.INT, 990, suspended.getThreadID(), frame.getID());
            assertTrue(modified, "Failed to modify register/slot via JDWP");

            dbg.stepOver();
            SuspendInfo afterStep = hits.poll(5, TimeUnit.SECONDS);
            assertNotNull(afterStep, "StepOver did not suspend");

            dbg.resume();
            StringBuilder out = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) out.append(line).append('\n');
            assertEquals(0, target.waitFor());
            assertTrue(out.toString().contains("RESULT=995"), "Expected 990 + 5 = 995 after register edit, got: " + out);
        } finally {
            target.destroyForcibly();
        }
    }
}

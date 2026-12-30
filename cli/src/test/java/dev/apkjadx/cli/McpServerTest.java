package dev.apkjadx.cli;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class McpServerTest {
    @TempDir Path temp;

    @Test
    void enforcesReadOnlyByDefaultAndBlocksPathTraversalAndNegativeOffsets() throws Exception {
        Path apk = Path.of("sample/build/sample.apk");
        Assumptions.assumeTrue(Files.isRegularFile(apk), "Run sample/build.ps1 first");
        Files.copy(apk, temp.resolve("sample.apk"));

        McpServer ro = new McpServer(temp);
        JsonObject openArgs = new JsonObject();
        openArgs.addProperty("path", "sample.apk");
        var opened = (java.util.Map<?, ?>) ro.call("open_apk", openArgs);
        assertEquals(true, opened.get("readOnly"));

        // Path traversal blocked
        JsonObject evil = new JsonObject();
        evil.addProperty("path", "../sample.apk");
        assertThrows(Exception.class, () -> ro.call("open_apk", evil));

        // Negative offset rejected
        JsonObject neg = new JsonObject();
        neg.addProperty("query", "");
        neg.addProperty("offset", -1);
        assertThrows(IllegalArgumentException.class, () -> ro.call("classes", neg));

        // Write operations blocked in read-only mode
        JsonObject prev = new JsonObject();
        prev.addProperty("owner", "dev.apkjadx.sample.MainActivity");
        prev.addProperty("method", "message()Ljava/lang/String;");
        prev.addProperty("body", "{ return \"x\"; }");
        assertThrows(SecurityException.class, () -> ro.call("preview", prev));
        assertThrows(SecurityException.class, () -> ro.call("build", new JsonObject()));
        assertThrows(SecurityException.class, () -> ro.call("snapshot_create", new JsonObject()));

        // Read-only AI/RE tools work in default read-only mode
        JsonObject cfgArgs = new JsonObject();
        cfgArgs.addProperty("owner", "dev.apkjadx.sample.MainActivity");
        cfgArgs.addProperty("method", "message()Ljava/lang/String;");
        var cfgRes = (java.util.Map<?, ?>) ro.call("method_cfg", cfgArgs);
        assertNotNull(cfgRes.get("blocks"));
        assertTrue(cfgRes.get("dot").toString().contains("digraph CFG"));

        var cgRes = (java.util.Map<?, ?>) ro.call("call_graph", cfgArgs);
        assertEquals("dev.apkjadx.sample.MainActivity->message()Ljava/lang/String;", cgRes.get("method"));

        var secRes = (java.util.Map<?, ?>) ro.call("security_scorecard", new JsonObject());
        assertTrue(((Number) secRes.get("score")).intValue() <= 100);

        var snaps = (java.util.List<?>) ro.call("snapshot_list", new JsonObject());
        assertNotNull(snaps);
    }
}

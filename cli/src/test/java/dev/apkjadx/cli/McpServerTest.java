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
    }
}

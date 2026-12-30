package dev.apkjadx.core;

import jadx.api.JadxDecompiler;
import java.io.IOException;
import java.nio.file.*;

public final class IngestionPipeline {
    public record Result(Workspace workspace, JadxDecompiler jadx) implements AutoCloseable {
        public void close() throws IOException { jadx.close(); }
    }
    public Result ingest(Path apk, Path workspaceRoot) throws IOException, InterruptedException {
        Workspace ws = new Workspace(workspaceRoot, workspaceRoot.resolve("apktool"), workspaceRoot.resolve("jadx"));
        Files.createDirectories(workspaceRoot);
        Files.copy(apk, workspaceRoot.resolve("input.apk"));
        apk = workspaceRoot.resolve("input.apk");
        new ApktoolFacade().decode(apk, ws.apktoolDir());
        JadxDecompiler d = new JadxFacade().decompile(apk, ws.jadxDir());
        return new Result(ws, d);
    }
}

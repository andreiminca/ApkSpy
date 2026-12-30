package dev.apkjadx.core;

import java.nio.file.Path;

/** Stable locations shared by both engines. */
public record Workspace(Path root, Path apktoolDir, Path jadxDir) {
    public Path smaliRoot() { return apktoolDir.resolve("smali"); }
    public Path javaRoot() { return jadxDir.resolve("sources"); }
}

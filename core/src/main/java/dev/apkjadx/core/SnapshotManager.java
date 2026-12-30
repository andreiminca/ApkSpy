package dev.apkjadx.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

/** Manages named workspace snapshots & recovery checkpoints with SHA-256 integrity verification. */
public final class SnapshotManager {
    public record SnapshotMeta(String name, String createdAt, String sha256, Path file) {}

    private final Path snapshotDir;

    public SnapshotManager(Path apkPath) {
        this.snapshotDir = apkPath.toAbsolutePath().resolveSibling(apkPath.getFileName() + ".snapshots");
    }

    public SnapshotMeta createSnapshot(String name, SessionState state) throws Exception {
        String safeName = sanitizeName(name);
        Files.createDirectories(snapshotDir);
        String json = state.toJson();
        String hash = sha256(json);
        Path target = snapshotDir.resolve(safeName + ".snapshot.json");
        Path shaFile = snapshotDir.resolve(safeName + ".snapshot.sha256");

        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.writeString(tmp, json, StandardCharsets.UTF_8);
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(shaFile, hash, StandardCharsets.UTF_8);
        return new SnapshotMeta(safeName, Instant.now().toString(), hash, target);
    }

    public SessionState restoreSnapshot(String name) throws Exception {
        String safeName = sanitizeName(name);
        Path target = snapshotDir.resolve(safeName + ".snapshot.json");
        Path shaFile = snapshotDir.resolve(safeName + ".snapshot.sha256");
        if (!Files.isRegularFile(target)) throw new NoSuchFileException("Snapshot not found: " + safeName);
        String json = Files.readString(target, StandardCharsets.UTF_8);
        if (Files.isRegularFile(shaFile)) {
            String expected = Files.readString(shaFile, StandardCharsets.UTF_8).trim();
            String actual = sha256(json);
            if (!expected.equals(actual)) {
                throw new IOException("Snapshot integrity check failed (SHA-256 mismatch) for " + safeName);
            }
        }
        return SessionState.fromJson(json);
    }

    public List<String> listSnapshots() throws IOException {
        if (!Files.isDirectory(snapshotDir)) return List.of();
        try (var s = Files.list(snapshotDir)) {
            return s.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".snapshot.json"))
                    .map(n -> n.substring(0, n.length() - ".snapshot.json".length()))
                    .sorted()
                    .toList();
        }
    }

    private static String sanitizeName(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Snapshot name required");
        String safe = name.trim().replaceAll("[^A-Za-z0-9._-]", "_");
        if (safe.isEmpty() || safe.contains("..")) throw new IllegalArgumentException("Invalid snapshot name");
        return safe;
    }

    private static String sha256(String text) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        var sb = new StringBuilder();
        for (byte b : digest) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}

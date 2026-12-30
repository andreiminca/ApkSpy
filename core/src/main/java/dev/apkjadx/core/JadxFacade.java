package dev.apkjadx.core;

import jadx.api.JadxArgs;
import jadx.api.JadxDecompiler;
import java.io.IOException;
import java.nio.file.*;

public final class JadxFacade {
    public JadxDecompiler decompile(Path apk, Path output) throws IOException {
        Files.createDirectories(output);
        JadxArgs args = new JadxArgs();
        args.setInputFile(apk.toFile());
        args.setMoveInnerClasses(false);
        args.setInlineAnonymousClasses(false);
        args.setInlineMethods(false);
        args.setShowInconsistentCode(true);
        args.setOutDir(output.toFile());
        args.setSkipResources(true);
        JadxDecompiler decompiler = new JadxDecompiler(args);
        try {
            decompiler.load();
            if (decompiler.getClasses().isEmpty()) throw new IOException("No DEX classes found");
            return decompiler;
        } catch (Exception e) {
            decompiler.close();
            throw e;
        }
    }
}

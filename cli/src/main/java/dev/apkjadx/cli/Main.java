package dev.apkjadx.cli;

import dev.apkjadx.core.*;
import java.nio.file.*;

public final class Main {
    public static void main(String[] args) throws Exception {
        if(args.length>=2 && args[0].equals("--mcp")) {
            boolean allowWrite = args.length >= 3 && args[2].equals("--allow-write");
            new McpServer(Path.of(args[1]).toRealPath(), allowWrite).run();
            return;
        }
        if(args.length>=2 && args[0].equals("--edit")) {
            javax.swing.SwingUtilities.invokeLater(()->new Studio().load(Path.of(args[1]),args.length==3?args[2]:""));
            return;
        }
        if(args.length==0) {
            javax.swing.SwingUtilities.invokeLater(Studio::new);
            return;
        }
        if(args.length!=2 && args.length!=5) throw new IllegalArgumentException(
                "Usage: ApkStudio input.apk workspace [binaryClass methodDescriptor body.txt]");
        try(var session=new IngestionPipeline().ingest(Path.of(args[0]),Path.of(args[1]))) {
            if(args.length==2) { session.jadx().saveSources(); return; }
            var cls=session.jadx().getClasses().stream().filter(c->c.getRawName().equals(args[2])).findFirst().orElseThrow();
            var view=new SourceView(session.workspace(),cls);
            var method=view.regions().stream().filter(m->m.id().equals(args[3])).findFirst()
                    .orElseThrow(()->new IllegalArgumentException("Available methods "+view.regions()+"\n"+view.source()));
            String edited=view.source().substring(0,method.start())+Files.readString(Path.of(args[4])).strip()
                    +view.source().substring(method.end());
            view.apply(view.preview(method,edited));
            System.out.println(new ApktoolFacade().sign(session.workspace()));
        }
    }
}

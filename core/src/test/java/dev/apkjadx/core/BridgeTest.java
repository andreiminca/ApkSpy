package dev.apkjadx.core;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.io.IOException;
import static org.junit.jupiter.api.Assertions.*;

class BridgeTest {
    @TempDir Path temp;
    @Test void multidex() throws Exception {
        Path dir=Files.createDirectories(temp.resolve("smali_classes2/pkg"));
        String text=".class public Lpkg/Foo;\n.method public <init>()V\n.end method\n.method public a(I)V\n.end method\n";
        Files.writeString(dir.resolve("Foo.smali"),text);
        var mapper=new MethodSignatureMapper();
        assertEquals(2,mapper.locate(temp,"pkg.Foo","<init>()V").firstLine());
        assertEquals(5,mapper.locate(temp,"pkg.Foo","a(I)V").lastLine());
        assertThrows(IOException.class,()->mapper.locate(temp,"pkg.Foo","a()V"));
        Files.writeString(Files.createDirectories(temp.resolve("smali/pkg")).resolve("Foo.smali"),text);
        assertThrows(IOException.class,()->mapper.locate(temp,"pkg.Foo","a(I)V"));
    }
    private SourceView view(IngestionPipeline.Result s) throws Exception {
        return new SourceView(s.workspace(),s.jadx().getClasses().stream()
                .filter(c->c.getRawName().equals("dev.apkjadx.sample.MainActivity")).findFirst().orElseThrow());
    }
    @Test void roundTrip() throws Exception {
        Path apk=Path.of("sample/build/sample.apk");
        Assumptions.assumeTrue(Files.exists(apk),"Run sample/build.ps1 first");
        Path signed;
        try(var session=new IngestionPipeline().ingest(apk,temp.resolve("source"))) {
            var v=view(session);
            var r=v.regions().stream().filter(m->m.id().equals("message()Ljava/lang/String;")).findFirst().orElseThrow();
            var original=v.block(r);
            var failure=assertThrows(IOException.class,()->v.preview(r,v.source().replace("\"Before edit\"","missingSymbol")));
            assertTrue(failure.getMessage().contains("javac exit") && failure.getMessage().contains("missingSymbol"));
            assertEquals(original,v.block(r));
            var edit=v.preview(r,v.source().replace("\"Before edit\"","Helper.label(\"After edit\")"));
            assertEquals(original,v.block(r));
            v.apply(edit);
            assertThrows(IOException.class,()->v.apply(edit));
            assertEquals(v.source(),view(session).source());
            signed=new ApktoolFacade().sign(session.workspace());
        }
        try(var result=new IngestionPipeline().ingest(signed,temp.resolve("check"))) {
            var v=view(result);
            assertTrue(v.source().contains("After edit"));
            var mapper=new MethodSignatureMapper();
            var root=result.workspace().apktoolDir();
            String owner="dev.apkjadx.sample.MainActivity";
            assertTrue(mapper.locate(root,owner,"message()Ljava/lang/String;").text().contains("Helper;->label"));
            assertTrue(mapper.locate(root,owner,"message(I)Ljava/lang/String;").text().contains("Other overload"));
        }
    }
}

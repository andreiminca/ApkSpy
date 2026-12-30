package dev.apkjadx.core;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class IntegrationTest {
    @TempDir Path temp;
    private SourceView open(IngestionPipeline.Result session,String name) throws Exception {
        var cls=session.jadx().getClasses().stream().filter(c->c.getRawName().equals(name)).findFirst().orElseThrow();
        return new SourceView(session.workspace(),cls);
    }
    private SourceView.Region find(SourceView v,String id) {
        return v.regions().stream().filter(m->m.id().equals(id)).findFirst().orElseThrow();
    }
    private SourceView.Change edit(SourceView v,String id,String body) throws Exception {
        var r=find(v,id);
        return v.preview(r,v.source().substring(0,r.start())+body+v.source().substring(r.end()));
    }
    private String metadata(String method) {
        return method.substring(method.indexOf(".param"),method.indexOf(".line")).strip();
    }
    @Test void multidexAnnotationsAnonymousAndThirdParty() throws Exception {
        Path apk = Path.of("sample/build/sample.apk");
        Assumptions.assumeTrue(Files.isRegularFile(apk), "Run sample/build.ps1 first");
        String owner="dev.apkjadx.sample.Edges", id="format(Ljava/lang/String;J)Ljava/lang/String;";
        Path out;
        String original;
        var pipeline=new IngestionPipeline();
        try(var session=pipeline.ingest(apk,temp.resolve("first"))) {
            var v=open(session,owner);
            var old=v.block(find(v,id));
            original=metadata(old.text());
            assertTrue(original.contains("\"input\"") && original.contains("\"method\""));
            assertThrows(UnsupportedOperationException.class,()->edit(v,id,"{ Runnable job=()->{}; return value; }"));
            assertThrows(UnsupportedOperationException.class,()->edit(v,id,"{ Runnable job=value::trim; return value; }"));
            assertThrows(IOException.class,()->edit(v,id,"{return value;} void extra(){}"));
            assertEquals(old,v.block(find(v,id)));
            var change=edit(v,id,"""
                    {
                        StringBuilder b = new StringBuilder("->");
                        for (int i=0; i<value.length(); i++) {
                            char ch=value.charAt(i);
                            if (Character.isLetter(ch)) b.append(Character.toUpperCase(ch));
                        }
                        this.count += (int)offset;
                        return new com.google.gson.Gson().toJson(b.toString()+this.count);
                    }""");
            assertEquals(original,metadata(change.replacement()));
            v.apply(change);
            var nested=open(session,owner+"$1");
            nested.apply(edit(nested,"run()V","{ android.util.Log.i(\"fixture\", \"updated\"); }"));
            out=new ApktoolFacade().sign(session.workspace());
        }
        try(var session=pipeline.ingest(out,temp.resolve("second"))) {
            var m=new MethodSignatureMapper();
            Path root=session.workspace().apktoolDir();
            String code=m.locate(root,owner,id).text();
            assertEquals(original,metadata(code));
            for(String token:new String[]{"iput","if-","goto","Gson;->toJson","Character;->toUpperCase","long-to-int"})
                assertTrue(code.contains(token),token);
            assertTrue(m.locate(root,owner+"$1","run()V").text().contains("\"updated\""));
            assertTrue(m.locate(root,"com.google.gson.Gson","toJson(Ljava/lang/Object;)Ljava/lang/String;")
                    .file().toString().contains("smali_classes2"));
        }
    }

    @Test void diagnosticStages() throws Exception {
        var d8=assertThrows(IOException.class,()->ApktoolFacade.run(ApktoolFacade.JAVA,"-cp",
                ApktoolFacade.tool("build-tools","lib/d8.jar"),"com.android.tools.r8.D8",temp.resolve("absent.class")));
        assertTrue(d8.getMessage().contains("D8 exit") && d8.getMessage().contains("absent.class"));
        Files.writeString(temp.resolve("classes.dex"),"invalid dex");
        var bak=assertThrows(IOException.class,()->CompilerBridge.disassemble(temp));
        assertTrue(bak.getMessage().contains("baksmali failed"));
        assertNotNull(bak.getCause());
        System.err.println(bak);
    }

    @Test void releasedBarcodeScanner() throws Exception {
        Path apk=Path.of("audit/BarcodeScanner.apk");
        Assumptions.assumeTrue(Files.isRegularFile(apk),"Download BS-4.7.8 first");
        String owner="com.google.zxing.client.android.book.SearchBookContentsListItem";
        String id="set(Lcom/google/zxing/client/android/book/SearchBookContentsResult;)V";
        var pipeline=new IngestionPipeline();
        Path signed;
        String untouched;
        try(var s=pipeline.ingest(apk,temp.resolve("original"))) {
            var v=open(s,owner);
            untouched=v.block(find(v,"onFinishInflate()V")).text();
            var change=edit(v,id,Files.readString(Path.of("audit/edit.txt")).strip());
            v.apply(change);
            signed=new ApktoolFacade().sign(s.workspace());
        }
        try(var s=pipeline.ingest(signed,temp.resolve("verified"))) {
            var v=open(s,owner);
            assertEquals(untouched,v.block(find(v,"onFinishInflate()V")).text());
            String code=v.block(find(v,id)).text();
            for(String token:new String[]{"Context;->getPackageName","Intent;->setPackage","View;->setContentDescription",
                    "String;->trim","Character;->isISOControl","if-","goto","iget-object","StringBuilder;->append"})
                assertTrue(code.contains(token),token);
        }
    }
}

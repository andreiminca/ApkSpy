package dev.apkjadx.core;

import com.android.tools.smali.baksmali.*;
import com.android.tools.smali.dexlib2.*;
import org.objectweb.asm.*;
import java.util.jar.*;
import java.io.*;
import java.nio.file.*;
import static dev.apkjadx.core.ApktoolFacade.*;

final class CompilerBridge {
    private static String internal(String type) { return type.substring(1,type.length()-1); }

    private static void stubs(Path apk, Path output) throws IOException {
        var container = DexFileFactory.loadDexContainer(apk.toFile(),com.android.tools.smali.dexlib2.Opcodes.getDefault());
        try(var jar = new JarOutputStream(Files.newOutputStream(output))) {
            for(String entry:container.getDexEntryNames()) {
                for(var cls:container.getEntry(entry).getDexFile().getClasses()) {
                    String name = internal(cls.getType());
                    if(name.startsWith("java/") || name.contains("..") || name.contains("\\") || name.startsWith("/")) continue;
                    ClassWriter w = new ClassWriter(0);
                    w.visit(52,cls.getAccessFlags() & 0xffff,name,null,
                            cls.getSuperclass()==null ? null : internal(cls.getSuperclass()),
                            cls.getInterfaces().stream().map(CompilerBridge::internal).toArray(String[]::new));
                    for(var f:cls.getFields()) w.visitField(f.getAccessFlags() & 0xffff,f.getName(),f.getType(),null,null).visitEnd();
                    for(var m:cls.getMethods()) {
                        String desc = "("+String.join("",m.getParameterTypes())+")"+m.getReturnType();
                        w.visitMethod(m.getAccessFlags() & 0xffff,m.getName(),desc,null,null).visitEnd();
                    }
                    w.visitEnd();
                    jar.putNextEntry(new JarEntry(name+".class"));
                    jar.write(w.toByteArray());
                    jar.closeEntry();
                }
            }
        }
    }

    static Path compile(Workspace ws,String owner,String source) throws Exception {
        Path tmp = Files.createTempDirectory(ws.root(),"edit-");
        Path stub = ws.root().resolve("stubs.jar");
        if(Files.notExists(stub)) {
            Path pending = tmp.resolve("pending.jar");
            stubs(ws.root().resolve("input.apk"),pending);
            Files.move(pending,stub);
        }
        Path android = tool("platforms","android.jar");
        String simple = owner.substring(owner.lastIndexOf('.')+1);
        if(!simple.matches("[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*"))
            throw new IOException("Invalid Java class name");
        Path java = Files.writeString(tmp.resolve(simple+".java"),CompilationShell.prepare(source,owner,stub));
        Path classes = Files.createDirectory(tmp.resolve("classes"));
        run(BIN.resolve("javac"),"-proc:none","-encoding","UTF-8","-g","-source","8","-target","8",
                "-bootclasspath",android,"-cp",stub,"-d",classes,java);
        Path target = classes.resolve(owner.replace('.','/')+".class");
        try(var files=Files.walk(classes)) {
            if(!Files.isRegularFile(target) || files.filter(Files::isRegularFile).count()!=1)
                throw new IOException("Edit requires additional classes or a renamed class");
        }
        run(JAVA,"-cp",tool("build-tools","lib/d8.jar"),"com.android.tools.r8.D8","--lib",android,
                "--classpath",stub,"--output",tmp,target);
        return disassemble(tmp);
    }

    static Path disassemble(Path tmp) throws IOException {
        events.get().accept("baksmali reading "+tmp);
        try {
        var dex = DexFileFactory.loadDexFile(tmp.resolve("classes.dex").toFile(),com.android.tools.smali.dexlib2.Opcodes.getDefault());
        Path out = Files.createDirectory(tmp.resolve("smali"));
        if(dex.getClasses().size()!=1) throw new IOException("Expected one class, got "+dex.getClasses().size());
        var options=new BaksmaliOptions();
        options.localsDirective=true;
        if(!Baksmali.disassembleDexFile(dex,out.toFile(),1,options))
            throw new IOException("Disassembler returned false");
        events.get().accept("baksmali wrote "+out);
        return out;
        } catch(Exception e) { throw new IOException("baksmali failed in "+tmp+": "+e,e); }
    }
}

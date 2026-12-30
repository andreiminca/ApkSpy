package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.*;
import java.util.jar.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class CompilationShellTest {
    @TempDir Path temp;

    private Path stub() throws Exception {
        Path path=temp.resolve("classes.jar");
        try(var jar=new JarOutputStream(Files.newOutputStream(path))){
            for(String name:new String[]{"demo/Child","other/Parent"}){
                ClassWriter w=new ClassWriter(0);
                boolean parent=name.equals("other/Parent");
                w.visit(52,Opcodes.ACC_PUBLIC,name,null,parent?"java/lang/Object":"other/Parent",null);
                if(parent){
                    w.visitMethod(Opcodes.ACC_PRIVATE,"<init>","()V",null,null).visitEnd();
                    w.visitMethod(Opcodes.ACC_PROTECTED,"<init>","(JLjava/lang/String;[I)V",null,null).visitEnd();
                }
                w.visitEnd();
                jar.putNextEntry(new JarEntry(name+".class"));
                jar.write(w.toByteArray());
                jar.closeEntry();
            }
        }
        return path;
    }

    @Test void unusedImportAndMissingConstructor() throws Exception {
        String shell=CompilationShell.prepare("""
                package demo;
                import missing.R;
                import java.util.List;
                public class Child extends other.Parent {
                    List<String> values;
                    int value() { return 2; }
                }
                ""","demo.Child",stub());
        assertFalse(shell.contains("missing.R"));
        assertTrue(shell.contains("import java.util.List;"));
        assertTrue(shell.contains("private Child(long p0, java.lang.String p1, int[] p2) { super(p0, p1, p2); }"));
    }
    @Test void leavesExplicitConstructorAndResourceReferenceAlone() throws Exception {
        String source="""
                package demo;
                import example.R;
                public class Child extends other.Parent {
                    Child() { super(0L,"",null); }
                    int value() { return R.id.label; }
                }
                """;
        assertEquals(source,CompilationShell.prepare(source,"demo.Child",stub()));
    }
}

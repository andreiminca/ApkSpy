package dev.apkjadx.core;

import com.sun.source.tree.*;
import com.sun.source.util.*;
import java.io.*;
import java.net.URI;
import java.nio.file.Path;
import java.util.*;
import java.util.jar.JarFile;
import javax.tools.*;
import org.objectweb.asm.*;

/** Changes are confined to the source passed to javac. Only the selected method is transplanted. */
final class CompilationShell {
    static String prepare(String source,String owner,Path stub) throws IOException {
        var input=new SimpleJavaFileObject(URI.create("string:///Shell.java"),JavaFileObject.Kind.SOURCE) {
            public CharSequence getCharContent(boolean ignore){return source;}
        };
        var compiler=ToolProvider.getSystemJavaCompiler();
        try(var manager=compiler.getStandardFileManager(null,null,null)){
            var diagnostics=new DiagnosticCollector<JavaFileObject>();
            var task=(JavacTask)compiler.getTask(null,manager,diagnostics,List.of("-proc:none"),null,List.of(input));
            var unit=task.parse().iterator().next();
            if(!diagnostics.getDiagnostics().isEmpty())throw new IOException("Java syntax "+diagnostics.getDiagnostics());
            var positions=Trees.instance(task).getSourcePositions();
            Set<String> used=new HashSet<>();
            new TreeScanner<Void,Void>(){
                public Void visitIdentifier(IdentifierTree t,Void v){used.add(t.getName().toString());return null;}
            }.scan(unit.getTypeDecls(),null);
            StringBuilder result=new StringBuilder(source);
            for(var imp:unit.getImports()){
                String name=imp.getQualifiedIdentifier().toString();
                if(name.endsWith(".*") || used.contains(name.substring(name.lastIndexOf('.')+1)))continue;
                int start=(int)positions.getStartPosition(unit,imp),end=(int)positions.getEndPosition(unit,imp);
                for(int i=start;i<end;i++) if(!Character.isWhitespace(source.charAt(i)))result.setCharAt(i,' ');
            }
            String simple=owner.substring(owner.lastIndexOf('.')+1);
            for(var t:unit.getTypeDecls()){
                if(!(t instanceof ClassTree c) || c.getKind()!=Tree.Kind.CLASS || c.getExtendsClause()==null
                        || !c.getSimpleName().contentEquals(simple))continue;
                if(c.getMembers().stream().anyMatch(m->m instanceof MethodTree mt && mt.getReturnType()==null))continue;
                String ctor=forwarder(stub,owner.replace('.','/'),simple);
                if(!ctor.isEmpty())result.insert((int)positions.getEndPosition(unit,c)-1,ctor);
            }
            return result.toString();
        }
    }

    private static ClassReader read(JarFile jar,String name) throws IOException {
        var entry=jar.getJarEntry(name+".class");
        if(entry==null)return null;
        try(var stream=jar.getInputStream(entry)){return new ClassReader(stream);}
    }
    private static String forwarder(Path stub,String owner,String simple) throws IOException {
        try(var jar=new JarFile(stub.toFile())){
            var cls=read(jar,owner);
            if(cls==null || cls.getSuperName()==null)return "";
            var parent=read(jar,cls.getSuperName());
            if(parent==null)return "";
            var choices=new ArrayList<Type[]>();
            boolean samePackage=owner.substring(0,owner.lastIndexOf('/')+1)
                    .equals(parent.getClassName().substring(0,parent.getClassName().lastIndexOf('/')+1));
            parent.accept(new ClassVisitor(Opcodes.ASM9){
                public MethodVisitor visitMethod(int flags,String name,String desc,String signature,String[] exceptions){
                    if(name.equals("<init>") && (flags&Opcodes.ACC_PRIVATE)==0
                            && (samePackage || (flags&(Opcodes.ACC_PUBLIC|Opcodes.ACC_PROTECTED))!=0))
                        choices.add(Type.getArgumentTypes(desc));
                    return null;
                }
            },ClassReader.SKIP_CODE);
            Type[] args=choices.stream().min(Comparator.comparingInt(a->a.length)).orElse(null);
            if(args==null || args.length==0)return "";
            var params=new StringJoiner(", ");
            var values=new StringJoiner(", ");
            for(int i=0;i<args.length;i++){
                params.add(args[i].getClassName()+" p"+i);
                values.add("p"+i);
            }
            return "\nprivate "+simple+"("+params+") { super("+values+"); }\n";
        }
    }
}

package dev.apkjadx.core;

import com.sun.source.tree.*;
import com.sun.source.util.*;
import jadx.api.*;
import java.util.*;
import java.nio.file.*;
import java.io.*;
import java.net.URI;
import javax.tools.*;

public final class SourceView {
    public record Region(JavaMethod method,int start,int end) {
        public String id() { return method.getMethodNode().getMethodInfo().getShortId(); }
        public String toString() { return id(); }
    }
    public record Change(MethodSignatureMapper.SmaliBlock oldBlock,String replacement,String source,Region region) {}
    private final Workspace ws;
    private final JavaClass cls;
    private final MethodSignatureMapper mapper = new MethodSignatureMapper();
    private final List<Region> regions = new ArrayList<>();
    private String source;
    private final Path saved;
    public SourceView(Workspace ws, JavaClass cls) throws Exception {
        this.ws=ws;
        this.cls=cls;
        String raw=cls.getRawName();
        Path base=Files.createDirectories(ws.javaRoot()).toRealPath();
        saved=base.resolve(raw.replace('.','/')+".java").normalize();
        if(!saved.startsWith(base)) throw new IOException("Invalid class path");
        source=cls.getCode();
        regions.addAll(scan(cls,source));
        restore();
    }

    public static List<Region> scan(JavaClass cls,String source) throws IOException {
        var regions=new ArrayList<Region>();
        var input=new SimpleJavaFileObject(URI.create("string:///Preview.java"),JavaFileObject.Kind.SOURCE) {
            public CharSequence getCharContent(boolean ignore) { return source; }
        };
        String rawCode = cls.getCode();
        boolean crlf = rawCode != null && rawCode.indexOf('\r') >= 0 && source.indexOf('\r') < 0;
        var compiler=ToolProvider.getSystemJavaCompiler();
        try(var manager=compiler.getStandardFileManager(null,null,null)) {
            var task=(JavacTask)compiler.getTask(null,manager,d -> ApktoolFacade.events.get().accept(d.toString()),List.of("-proc:none"),null,List.of(input));
            var unit=task.parse().iterator().next();
            var pos=Trees.instance(task).getSourcePositions();
            var matchedMethods = new HashSet<JavaMethod>();
            var unmatchedTrees = new ArrayList<MethodTree>();
            for(var type:unit.getTypeDecls()) if(type instanceof ClassTree c)
                for(var member:c.getMembers()) if(member instanceof MethodTree m && m.getBody()!=null) {
                    int from=(int)pos.getStartPosition(unit,m),start=(int)pos.getStartPosition(unit,m.getBody());
                    int end=(int)pos.getEndPosition(unit,m.getBody());
                    if(start<0 || end<=start || end>source.length()) continue;
                    boolean found = false;
                    for(var method:cls.getMethods()) {
                        int def=adjustPos(rawCode, method.getDefPos(), crlf);
                        if(def>=from && def<start) {
                            regions.add(new Region(method,start,end));
                            matchedMethods.add(method);
                            found = true;
                        }
                    }
                    if (!found) unmatchedTrees.add(m);
                }
            for (var m : unmatchedTrees) {
                int start=(int)pos.getStartPosition(unit,m.getBody()), end=(int)pos.getEndPosition(unit,m.getBody());
                String treeName = m.getReturnType() == null ? "<init>" : m.getName().toString();
                int paramCount = m.getParameters().size();
                for (var method : cls.getMethods()) {
                    if (matchedMethods.contains(method)) continue;
                    var info = method.getMethodNode().getMethodInfo();
                    if (info.getName().equals(treeName) && info.getArgsCount() == paramCount) {
                        regions.add(new Region(method, start, end));
                        matchedMethods.add(method);
                        break;
                    }
                }
            }
        }
        return List.copyOf(regions);
    }

    private static int adjustPos(String raw, int pos, boolean crlf) {
        if (!crlf || pos <= 0 || raw == null) return pos;
        int limit = Math.min(pos, raw.length()), cr = 0;
        for (int i = 0; i < limit; i++) if (raw.charAt(i) == '\r') cr++;
        return pos - cr;
    }
    private void restore() throws IOException {
        Files.createDirectories(saved.getParent());
        if(Files.exists(saved)) {
            String edited=Files.readString(saved);
            if(!edited.equals(source)) {
                var offsets=Files.readAllLines(offsetFile());
                if(offsets.size()!=regions.size()) throw new IOException("Source map changed");
                for(int i=0;i<regions.size();i++) {
                    var pair=offsets.get(i).split(" ");
                    regions.set(i,new Region(regions.get(i).method,Integer.parseInt(pair[0]),Integer.parseInt(pair[1])));
                }
                source=edited;
            }
        } else Files.writeString(saved,source);
    }
    private Path offsetFile() { return saved.resolveSibling(saved.getFileName()+".map"); }
    public String source(){ return source; }
    public List<Region> regions(){ return List.copyOf(regions); }
    public MethodSignatureMapper.SmaliBlock block(Region r) throws IOException {
        return mapper.locate(r.method.getMethodNode(),ws.apktoolDir());
    }
    public Integer debugLine(int javaLine){ return cls.getSourceLine(javaLine); }

    private static void validateBody(String body) throws IOException {
        String prefix="class Check { void selected() ";
        var input=new SimpleJavaFileObject(URI.create("string:///Check.java"),JavaFileObject.Kind.SOURCE) {
            public CharSequence getCharContent(boolean ignore){return prefix+body+"}";}
        };
        var compiler=ToolProvider.getSystemJavaCompiler();
        var diagnostics=new DiagnosticCollector<JavaFileObject>();
        try(var manager=compiler.getStandardFileManager(null,null,null)){
            var task=(JavacTask)compiler.getTask(null,manager,diagnostics,List.of("-proc:none"),null,List.of(input));
            var unit=task.parse().iterator().next();
            if(!diagnostics.getDiagnostics().isEmpty()) throw new IOException("Java syntax "+diagnostics.getDiagnostics());
            var method=(MethodTree)((ClassTree)unit.getTypeDecls().get(0)).getMembers().get(0);
            if(Trees.instance(task).getSourcePositions().getEndPosition(unit,method.getBody())!=prefix.length()+body.length())
                throw new IOException("Only one method body is allowed");
            new TreeScanner<Void,Void>(){
                public Void visitLambdaExpression(LambdaExpressionTree t,Void p){
                    throw new UnsupportedOperationException("Lambda needs synthetic methods and classes");
                }
                public Void visitMemberReference(MemberReferenceTree t,Void p){
                    throw new UnsupportedOperationException("Method reference needs a generated adapter");
                }
            }.scan(method.getBody(),null);
        }
    }

    public Change preview(Region r,String edited) throws Exception {
        var old=block(r);
        int delta=edited.length()-source.length();
        if(!regions.contains(r) || !edited.startsWith(source.substring(0,r.start)) ||
                !edited.endsWith(source.substring(r.end)) || r.end+delta<=r.start)
            throw new IOException("Edit only the selected method body");
        String body=edited.substring(r.start,r.end+delta);
        if(!body.startsWith("{") || !body.endsWith("}")) throw new IOException("Keep the method braces");
        validateBody(body);
        StringBuilder shell=new StringBuilder(source);
        for(int i=regions.size()-1;i>=0;i--) {
            Region other=regions.get(i);
            if(other.equals(r)) shell.replace(other.start,other.end,body);
            else if(!other.id().startsWith("<")) shell.replace(other.start,other.end,"{ throw new AssertionError(); }");
        }
        Path out=CompilerBridge.compile(ws,cls.getRawName(),shell.toString());
        String generated=mapper.locate(r.method.getMethodNode(),out).text();
        String replacement=MethodPatch.merge(old.text(),generated);
        if(replacement.contains("->access$") || replacement.contains("->lambda$"))
            throw new IOException("Generated helper methods are unsupported");
        return new Change(old,replacement,edited,r);
    }

    public void apply(Change change) throws Exception {
        Region r=change.region;
        var old=block(r);
        if(!old.equals(change.oldBlock) || !regions.contains(r)) throw new IOException("Stale preview");
        Path file=old.file();
        String original=Files.readString(file);
        String nl=original.contains("\r\n") ? "\r\n":"\n";
        String before=old.text().replace("\n",nl);
        int at=original.indexOf(before);
        if(at<0 || original.lastIndexOf(before)!=at) throw new IOException("Ambiguous block");
        Path backup=Files.createTempDirectory(ws.root(),"backup-");
        Files.copy(file,backup.resolve(file.getFileName()));
        int delta=change.source.length()-source.length();
        var updated=regions.stream().map(m -> new Region(m.method,m.start+(m.start>r.start?delta:0),
                m.end+(m.end>=r.end?delta:0))).toList();
        Path staged=Files.writeString(backup.resolve("pending"),original.substring(0,at)
                +change.replacement.replace("\n",nl)+original.substring(at+before.length()));
        Files.move(staged,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        try {
            Files.write(offsetFile(),updated.stream().map(m -> m.start+" "+m.end).toList());
            Files.writeString(saved,change.source);
        } catch(IOException e) {
            Files.copy(backup.resolve(file.getFileName()),file,StandardCopyOption.REPLACE_EXISTING);
            throw e;
        }
        regions.clear();
        regions.addAll(updated);
        source=change.source;
    }
}

package dev.apkjadx.core;

import jadx.core.dex.nodes.MethodNode;
import java.io.*;
import java.nio.file.*;
import java.util.regex.*;

public final class MethodSignatureMapper {
    public record SmaliBlock(Path file, int firstLine, int lastLine, String text) {}
    public SmaliBlock locate(MethodNode method, Path root) throws IOException {
        var info = method.getMethodInfo();
        return locate(root,info.getDeclClass().getRawName(),info.getShortId());
    }
    public SmaliBlock locate(Path root,String owner,String id) throws IOException {
        Path base = root.toRealPath();
        String name = owner.replace('.','/');
        SmaliBlock found = null;
        try(var dirs = Files.list(base)) {
            for(Path dir : java.util.stream.Stream.concat(java.util.stream.Stream.of(base),
                    dirs.filter(p -> p.getFileName().toString().matches("smali(_classes[0-9]+)?"))).toList()) {
                Path file = dir.resolve(name+".smali");
                if (!Files.isRegularFile(file) || !file.toRealPath().startsWith(base)) continue;
                var lines = Files.readAllLines(file);
                if(lines.stream().noneMatch(l -> l.startsWith(".class ") && l.trim().endsWith(" L"+name+";"))) continue;
                var header = Pattern.compile("^\\s*\\.method\\s+(?:\\S+\\s+)*"+Pattern.quote(id)+"\\s*(?:#.*)?$");
                for(int i=0;i<lines.size();i++) {
                    if(!header.matcher(lines.get(i)).matches()) continue;
                    int j=i+1;
                    while(j<lines.size() && !lines.get(j).trim().equals(".end method")) {
                        if(lines.get(j).startsWith(".method ")) throw new IOException("Malformed "+file);
                        j++;
                    }
                    if(j==lines.size() || found!=null) throw new IOException("Incomplete or ambiguous "+id);
                    found=new SmaliBlock(file,i+1,j+1,String.join("\n",lines.subList(i,j+1)));
                }
            }
        }
        if(found==null) throw new IOException("No exact Smali match for "+owner+"->"+id);
        return found;
    }
}

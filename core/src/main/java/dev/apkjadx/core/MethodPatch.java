package dev.apkjadx.core;

import java.io.IOException;
import java.util.List;

/** Keep declaration metadata. Code-relative labels, locals and debug ranges belong to the new DEX. */
final class MethodPatch {
    private record Parts(String declaration, String registers, List<String> metadata, List<String> code) {}

    private static Parts split(String block) throws IOException {
        var lines=block.lines().toList();
        if(lines.size()<4 || !lines.get(1).trim().matches("\\.(locals|registers) \\d+"))
            throw new IOException("Missing register declaration or method has no implementation");
        int i=2;
        boolean annotation=false;
        for(;i<lines.size();i++){
            String line=lines.get(i).trim();
            if(line.startsWith(".annotation ")) annotation=true;
            if(annotation) {
                if(line.equals(".end annotation")) annotation=false;
                continue;
            }
            if(line.startsWith(".param v")) throw new IOException("Cannot relocate absolute parameter register");
            if(line.isEmpty() || line.startsWith("#") || line.startsWith(".param p") || line.equals(".end param")) continue;
            break;
        }
        if(annotation || i>=lines.size()) throw new IOException("Incomplete method metadata");
        return new Parts(lines.get(0),lines.get(1),lines.subList(2,i),lines.subList(i,lines.size()));
    }

    static String merge(String original,String compiled) throws IOException {
        var old=split(original);
        var fresh=split(compiled);
        if(old.declaration.contains(" static ")!=fresh.declaration.contains(" static "))
            throw new IOException("Static calling convention changed");
        StringBuilder text=new StringBuilder(old.declaration).append('\n').append(fresh.registers);
        for(String line:old.metadata) text.append('\n').append(line);
        for(String line:fresh.code) text.append('\n').append(line);
        return text.toString();
    }
}

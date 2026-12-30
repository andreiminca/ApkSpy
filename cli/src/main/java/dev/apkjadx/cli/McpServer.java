package dev.apkjadx.cli;

import com.google.gson.*;
import dev.apkjadx.core.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

final class McpServer {
    private final Path root;
    private final boolean allowWrite;
    private IngestionPipeline.Result session;
    private SourceView view;
    private String owner, token;
    private SourceView.Change pending;
    private final Gson gson=new GsonBuilder().serializeNulls().create();
    private final Map<String,Object> tools=new LinkedHashMap<>();
    private final List<String> auditLog=new ArrayList<>();

    McpServer(Path root) {
        this(root, false);
    }

    McpServer(Path root, boolean allowWrite) {
        this.root=root;
        this.allowWrite=allowWrite;
        tool("open_apk","Open an APK relative to the configured directory. Starts a fresh workspace.","path");
        tool("classes","Filter raw class names. Empty query lists all. Offset starts at zero.","query","offset");
        tool("status","Inspect the current workspace and pending review.");
        tool("discard","Cancel the pending preview without applying it.");
        tool("find_methods","Search raw owner and descriptor across DEX methods.","query","offset");
        tool("resources","List decoded resource paths matching a substring.","query","offset");
        tool("read_xml","Read 120 decoded XML lines starting at one-based line.","path","line");
        tool("source","Read 120 lines of Java starting at one-based line, plus editable DEX method IDs.","owner","line");
        tool("method","Read Java body and original Smali for an exact method ID.","owner","method");
        tool("preview","Compile one braced Java body. Returns proposed Smali and a review token.","owner","method","body");
        tool("apply","Apply only the pending preview with the matching token.","token");
        tool("build","Rebuild, align, debug-sign and verify the applied workspace.");
        tool("method_cfg","Build Control Flow Graph (blocks, edges, loop flag, DOT) for a method.","owner","method");
        tool("call_graph","Inspect outgoing/incoming calls and recursion for a method in its class.","owner","method");
        tool("security_scorecard","Run OWASP MASVS manifest & Smali security rules and return a JSON scorecard.");
        tool("snapshot_list","List named workspace snapshots with SHA-256 integrity status.");
        tool("snapshot_create","Create a named SHA-256 verified workspace snapshot (requires --allow-write).","label");
    }
    void tool(String name,String description,String... fields) {
        var props=new LinkedHashMap<String,Object>();
        for(String key:fields) props.put(key,Map.of("type",key.equals("line")||key.equals("offset")?"integer":"string"));
        tools.put(name,Map.of("name",name,"description",description,"inputSchema",
                Map.of("type","object","properties",props,"required",fields,"additionalProperties",false)));
    }
    private static String arg(JsonObject a,String key) {
        if(!a.has(key)) throw new IllegalArgumentException("Required argument "+key);
        return a.get(key).getAsString();
    }
    private static long nonNeg(JsonObject a, String key) {
        long v = a.get(key).getAsLong();
        if (v < 0) throw new IllegalArgumentException(key + " must be >= 0");
        return v;
    }

    private static long oneBased(JsonObject a, String key) {
        long v = a.get(key).getAsLong();
        if (v < 1) throw new IllegalArgumentException(key + " must be >= 1");
        return v;
    }

    Object call(String name,JsonObject a) throws Exception {
        if(!tools.containsKey(name)) throw new IllegalArgumentException("Unknown tool "+name);
        auditLog.add(java.time.Instant.now() + " tool=" + name + " writeMode=" + allowWrite);
        System.err.println("[MCP-AUDIT] tool=" + name + " allowWrite=" + allowWrite);
        if(name.equals("open_apk")){
            Path apk=root.resolve(arg(a,"path")).toRealPath();
            if(!apk.startsWith(root)||!Files.isRegularFile(apk)||!apk.toString().toLowerCase(Locale.ROOT).endsWith(".apk"))
                throw new IOException("Expected an APK inside "+root);
            var base=Files.createDirectories(Path.of(System.getProperty("user.home"),"ApkSpy"));
            var next=new IngestionPipeline().ingest(apk,Files.createTempDirectory(base,"mcp-"));
            if(session!=null) session.close();
            session=next;view=null;owner=null;pending=null;
            return Map.of("classes",session.jadx().getClasses().size(),"workspace",session.workspace().root().toString(),"readOnly",!allowWrite);
        }
        if(session==null) throw new IOException("Open an APK first");
        if(name.equals("discard")) {pending=null;return Map.of("pending",false);}
        if(name.equals("status")) return Map.of("pending",pending!=null,"workspace",session.workspace().root().toString(),
                "owner",owner==null?"":owner,"readOnly",!allowWrite,"auditCount",auditLog.size());
        if(name.equals("find_methods")){
            String q=arg(a,"query").toLowerCase(Locale.ROOT);
            return session.jadx().getClasses().stream().flatMap(c->c.getClassNode().getMethods().stream()
                .map(m->c.getRawName()+"->"+m.getMethodInfo().getShortId()))
                .filter(id->id.toLowerCase(Locale.ROOT).contains(q)).skip(nonNeg(a,"offset")).limit(100).toList();
        }
        Path decoded=session.workspace().apktoolDir().toRealPath();
        if(name.equals("resources")){
            String q=arg(a,"query").toLowerCase(Locale.ROOT);
            try(var paths=Files.walk(decoded)){
                return paths.filter(Files::isRegularFile).map(decoded::relativize).map(Path::toString)
                    .map(p->p.replace('\\','/')).filter(p->p.startsWith("res/")||p.equals("AndroidManifest.xml"))
                    .filter(p->p.toLowerCase(Locale.ROOT).contains(q)).sorted().skip(nonNeg(a,"offset")).limit(100).toList();
            }
        }
        if(name.equals("read_xml")){
            Path file=decoded.resolve(arg(a,"path")).toRealPath();
            if(!(file.startsWith(decoded.resolve("res"))||file.equals(decoded.resolve("AndroidManifest.xml")))
                    || !file.toString().endsWith(".xml")) throw new IOException("Expected decoded resource XML");
            try(var lines=Files.lines(file)){return lines.skip(oneBased(a,"line")-1).limit(120).toList();}
        }
        if(name.equals("classes")){
            String q=arg(a,"query").toLowerCase(Locale.ROOT);
            var matches=session.jadx().getClasses().stream().map(c->c.getRawName())
                    .filter(n->n.toLowerCase(Locale.ROOT).contains(q)).sorted().toList();
            return Map.of("total",matches.size(),"names",matches.stream().skip(nonNeg(a,"offset")).limit(100).toList());
        }
        if(name.equals("build")){
            if(!allowWrite) throw new SecurityException("MCP server is in read-only mode. Start with --allow-write to enable build.");
            if(pending!=null) throw new IOException("Apply the pending preview before building");
            return Map.of("verifiedApk",new ApktoolFacade().sign(session.workspace()).toString());
        }
        if(name.equals("apply")){
            if(!allowWrite) throw new SecurityException("MCP server is in read-only mode. Start with --allow-write to enable apply.");
            if(pending==null || !arg(a,"token").equals(token)) throw new IOException("Invalid or expired preview");
            view.apply(pending);pending=null;
            return Map.of("applied",true);
        }
        if(name.equals("snapshot_list")){
            return new SnapshotManager(session.workspace().root().resolve("workspace.apk")).listSnapshots();
        }
        if(name.equals("snapshot_create")){
            if(!allowWrite) throw new SecurityException("MCP server is in read-only mode. Start with --allow-write to enable snapshot_create.");
            var snap = new SnapshotManager(session.workspace().root().resolve("workspace.apk"))
                    .createSnapshot(arg(a, "label"), new SessionState());
            return Map.of("name", snap.name(), "createdAt", snap.createdAt(), "sha256", snap.sha256());
        }
        if(name.equals("security_scorecard")){
            Path manifestPath = decoded.resolve("AndroidManifest.xml");
            String manifestXml = Files.isRegularFile(manifestPath) ? Files.readString(manifestPath, StandardCharsets.UTF_8) : "";
            var manifestFindings = ManifestRiskAnalyzer.analyze(manifestXml);
            var reg = new AnalysisRuleRegistry();
            SecurityAnalysisRules.registerAll(reg);
            List<AnalysisRule.Context.ClassSource> smaliClasses = new ArrayList<>();
            Path smaliDir = decoded.resolve("smali");
            if(Files.isDirectory(smaliDir)){
                try(var walk = Files.walk(smaliDir)){
                    for(Path p : walk.filter(Files::isRegularFile).filter(p -> p.toString().endsWith(".smali")).limit(200).toList()){
                        String rel = smaliDir.relativize(p).toString().replace('\\', '/').replace(".smali", "").replace('/', '.');
                        smaliClasses.add(new AnalysisRule.Context.ClassSource(rel, Files.readString(p, StandardCharsets.UTF_8)));
                    }
                }
            }
            var codeFindings = reg.runAll(new AnalysisRule.Context(manifestXml, smaliClasses, List.of()));
            int crit = (int) manifestFindings.stream().filter(f -> f.severity() == ManifestRiskAnalyzer.Severity.CRITICAL).count();
            int high = (int) manifestFindings.stream().filter(f -> f.severity() == ManifestRiskAnalyzer.Severity.HIGH).count()
                    + (int) codeFindings.stream().filter(f -> "HIGH".equalsIgnoreCase(f.severity())).count();
            int med = (int) manifestFindings.stream().filter(f -> f.severity() == ManifestRiskAnalyzer.Severity.MEDIUM).count()
                    + (int) codeFindings.stream().filter(f -> "MEDIUM".equalsIgnoreCase(f.severity())).count();
            int score = Math.max(0, 100 - crit * 20 - high * 10 - med * 4);
            return Map.of("score", score, "critical", crit, "high", high, "medium", med,
                    "manifestFindings", manifestFindings, "codeFindings", codeFindings);
        }
        String raw=arg(a,"owner");
        if(!raw.equals(owner)){
            var cls=session.jadx().getClasses().stream().filter(c->c.getRawName().equals(raw)).findFirst()
                    .orElseThrow(()->new IOException("Unknown class "+raw));
            view=new SourceView(session.workspace(),cls);owner=raw;pending=null;
        }
        if(name.equals("source")) return Map.of("java",view.source().lines().skip(oneBased(a,"line")-1).limit(120).toList(),
                "methods",view.regions().stream().map(SourceView.Region::id).toList());
        var r=view.regions().stream().filter(m->m.id().equals(arg(a,"method"))).findFirst()
                .orElseThrow(()->new IOException("Unknown method. Use source to list editable IDs."));
        if(name.equals("method"))return Map.of("body",view.source().substring(r.start(),r.end()),"smali",view.block(r).text());
        if(name.equals("method_cfg")){
            var cfg = ControlFlowGraphBuilder.build(view.block(r).text());
            return Map.of("blocks", cfg.blocks(), "edges", cfg.edges(), "hasLoop", cfg.hasLoop(), "dot", cfg.toDot());
        }
        if(name.equals("call_graph")){
            var cg = new CallGraphBuilder();
            String fullSmali = Files.readString(SmaliPatcher.resolveClassSmali(decoded, raw), StandardCharsets.UTF_8);
            cg.indexClass(raw, fullSmali);
            String fullId = raw + "->" + r.id();
            return Map.of("method", fullId, "outgoing", cg.outgoingCalls(fullId),
                    "incoming", cg.incomingCalls(fullId), "recursive", cg.detectRecursiveMethods());
        }
        if(!allowWrite) throw new SecurityException("MCP server is in read-only mode. Start with --allow-write to enable preview/apply.");
        pending=null;
        pending=view.preview(r,view.source().substring(0,r.start())+arg(a,"body").strip()+view.source().substring(r.end()));
        token=UUID.randomUUID().toString();
        return Map.of("token",token,"before",pending.oldBlock().text(),"after",pending.replacement());
    }
    void run() throws Exception {
        var out=new PrintWriter(new OutputStreamWriter(System.out,StandardCharsets.UTF_8),true);
        System.setOut(System.err);
        var input=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
        try {
            for(String line;(line=input.readLine())!=null;){
                if(line.length()>1_048_576){
                    JsonObject errReply=new JsonObject();
                    errReply.addProperty("jsonrpc","2.0");
                    errReply.add("id",JsonNull.INSTANCE);
                    errReply.add("error",gson.toJsonTree(Map.of("code",-32600,"message","Request exceeds 1MB limit")));
                    out.println(gson.toJson(errReply));
                    continue;
                }
                JsonObject reply=new JsonObject();reply.addProperty("jsonrpc","2.0");reply.add("id",JsonNull.INSTANCE);
                try {
                    var request=JsonParser.parseString(line).getAsJsonObject();
                    if(!request.has("id")) continue;
                    reply.add("id",request.get("id"));
                    var params=request.has("params")?request.getAsJsonObject("params"):new JsonObject();
                    switch(arg(request,"method")){
                        case "initialize" -> reply.add("result",gson.toJsonTree(Map.of("protocolVersion","2025-06-18",
                            "capabilities",Map.of("tools",Map.of()),"serverInfo",Map.of("name","apkspy","version","1.1.0"))));
                        case "ping" -> reply.add("result",new JsonObject());
                        case "tools/list" -> reply.add("result",gson.toJsonTree(Map.of("tools",tools.values())));
                        case "tools/call" -> {
                            String body;boolean failed=false;
                            try {body=gson.toJson(call(arg(params,"name"),params.has("arguments")?params.getAsJsonObject("arguments"):new JsonObject()));}
                            catch(Exception e){failed=true;body=e.toString();e.printStackTrace(System.err);}
                            reply.add("result",gson.toJsonTree(Map.of("isError",failed,"content",List.of(Map.of("type","text","text",body)))));
                        }
                        default -> reply.add("error",gson.toJsonTree(Map.of("code",-32601,"message","Unknown method")));
                    }
                } catch(Exception e){reply.add("error",gson.toJsonTree(Map.of("code",-32600,"message",e.toString())));}
                out.println(gson.toJson(reply));
            }
        } finally { if(session!=null) session.close(); }
    }
}

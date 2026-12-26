package me.redlez.dragonruntime.internal;

import me.redlez.dragonruntime.*;
import me.redlez.dragonruntime.model.LaunchRequest;
import me.redlez.dragonruntime.model.MinecraftSession;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class Launcher {
    private final Path root; private final RuntimeListener listener; private final Installer installer;
    public Launcher(Path root,RuntimeListener listener,Installer installer){this.root=root;this.listener=listener;this.installer=installer;}

    public GameProcess launch(LaunchRequest request) throws Exception {
        Path gameDir=request.gameDirectory()==null?root:request.gameDirectory().toAbsolutePath().normalize();
        Files.createDirectories(gameDir);
        Path profileDir=root.resolve("versions").resolve(request.versionId());
        Path profileJson=profileDir.resolve(request.versionId()+".json");
        if(!Files.isRegularFile(profileJson)){
            if(!request.installIfMissing() || request.versionId().toLowerCase(Locale.ROOT).contains("forge"))
                throw new FileNotFoundException("Minecraft profile is not installed: "+request.versionId()+". Install it first.");
            installer.install(me.redlez.dragonruntime.model.InstallRequest.vanilla(request.versionId()));
        }
        ResolvedMetadata resolved=resolveMetadata(request.versionId(),new LinkedHashSet<>(),0);
        Map<String,Object> version=resolved.metadata();
        String clientVersionId=resolved.clientVersionId();
        if(hasMissingFiles(version,clientVersionId)){
            if(!request.installIfMissing())throw new IOException("Minecraft installation is incomplete for "+request.versionId()+". Enable installIfMissing or install the version first.");
            listener.onLog("Repairing missing base files for "+request.versionId());
            installer.install(me.redlez.dragonruntime.model.InstallRequest.vanilla(clientVersionId));
            resolved=resolveMetadata(request.versionId(),new LinkedHashSet<>(),0);
            version=resolved.metadata();clientVersionId=resolved.clientVersionId();
            if(hasMissingFiles(version,clientVersionId))
                throw new IOException("The profile "+request.versionId()+" still has missing files. Reinstall it using its loader provider.");
        }
        String mainClass=Json.string(version.get("mainClass"),null);
        if(mainClass==null)throw new IOException("mainClass missing from version metadata: "+request.versionId());
        Path clientVersionDir=root.resolve("versions").resolve(clientVersionId);
        Path nativesDir=clientVersionDir.resolve(clientVersionId+"-natives");Files.createDirectories(nativesDir);
        String assetIndex=Json.string(Json.get(version.get("assetIndex"),"id"),clientVersionId);
        Map<String,Boolean> features=new HashMap<>(request.features());
        if(request.width()!=null)features.putIfAbsent("has_custom_resolution",true);
        List<String> classpath=buildClasspath(version,features);
        Path clientJar=clientVersionDir.resolve(clientVersionId+".jar");
        if(Files.isRegularFile(clientJar))classpath.add(0,clientJar.toString());
        if(classpath.isEmpty())throw new IOException("No libraries were found for "+request.versionId()+". Install the version before launching.");
        String cp=String.join(File.pathSeparator,new LinkedHashSet<>(classpath));
        int requiredJava=Json.integer(Json.get(version.get("javaVersion"),"majorVersion"),8);
        Path java=JavaRuntime.select(request.javaExecutable(),requiredJava,root.resolve("runtime"),installer.http(),listener);
        Map<String,String> placeholders=placeholders(request,gameDir,nativesDir,assetIndex,cp);
        placeholders.put("version_type",Json.string(version.get("type"),"release"));
        Map<String,Object> loggingFile=Json.object(Json.get(Json.object(Json.get(Json.object(version.get("logging")),"client")),"file"));
        String logId=Json.string(loggingFile.get("id"),"client-1.12.xml");
        placeholders.put("path",root.resolve("assets/log_configs").resolve(logId).toString());
        List<String> jvm=argumentList(Json.get(version.get("arguments"),"jvm"),features);
        List<String> game=argumentList(Json.get(version.get("arguments"),"game"),features);
        if(jvm.isEmpty())jvm.addAll(List.of("-Djava.library.path=${natives_directory}","-cp","${classpath}"));
        if(game.isEmpty()){
            String legacy=Json.string(version.get("minecraftArguments"),null);
            if(legacy!=null)game.addAll(splitLegacyArguments(legacy));
        }
        replace(jvm,placeholders);replace(game,placeholders);
        // Venom patch: apply Mojang's logging config (Log4Shell mitigation on older versions).
        String logArg=Json.string(Json.get(Json.get(version.get("logging"),"client"),"argument"),null);
        if(logArg!=null)jvm.add(logArg.replace("${path}",placeholders.get("path")));
        jvm.add("-Dlog4j2.formatMsgNoLookups=true");
        if(jvm.stream().noneMatch(a->a.startsWith("-Xmx")))jvm.add(0,"-Xmx"+request.maxMemoryMb()+"M");
        if(jvm.stream().noneMatch(a->a.startsWith("-Xms"))&&request.minMemoryMb()>0)jvm.add(0,"-Xms"+request.minMemoryMb()+"M");
        if(jvm.stream().noneMatch(a->a.startsWith("-Djava.library.path=")))jvm.add("-Djava.library.path="+nativesDir);
        if(!containsClassPathArgument(jvm)){jvm.add("-cp");jvm.add(cp);}
        jvm.addAll(request.extraJvmArguments());game.addAll(request.extraGameArguments());
        List<String> command=new ArrayList<>();command.add(java.toString());command.addAll(jvm);command.add(mainClass);command.addAll(game);
        listener.onLog("Starting Minecraft "+request.versionId()+" with Java "+requiredJava+"+");
        listener.onLog("Java executable: "+java);
        ProcessBuilder pb=new ProcessBuilder(command).directory(gameDir.toFile()).redirectErrorStream(true);
        Process process=pb.start();listener.onGameStarted(process);
        Thread output=new Thread(()->pumpOutput(process),"DragonRuntime-GameOutput");output.setDaemon(true);output.start();
        Thread watcher=new Thread(()->{try{int code=process.waitFor();listener.onGameStopped(code);}catch(InterruptedException e){Thread.currentThread().interrupt();}},"DragonRuntime-GameWatcher");watcher.setDaemon(true);watcher.start();
        return new GameProcess(process);
    }

    private ResolvedMetadata resolveMetadata(String id,Set<String> visited,int depth)throws Exception{
        if(depth>8||!visited.add(id))throw new IOException("Invalid Minecraft profile inheritance chain at "+id);
        Path json=root.resolve("versions").resolve(id).resolve(id+".json");
        if(!Files.isRegularFile(json))throw new FileNotFoundException("Version metadata not found: "+json);
        Map<String,Object> child=Json.object(Json.parse(Files.readString(json)));
        String parentId=Json.string(child.get("inheritsFrom"),null);
        if(parentId==null||parentId.isBlank())return new ResolvedMetadata(child,id);
        ResolvedMetadata parent=resolveMetadata(parentId,visited,depth+1);
        return new ResolvedMetadata(mergeMetadata(parent.metadata(),child),parent.clientVersionId());
    }

    private Map<String,Object> mergeMetadata(Map<String,Object> parent,Map<String,Object> child){
        Map<String,Object> merged=new LinkedHashMap<>(parent);
        for(Map.Entry<String,Object> entry:child.entrySet()){
            String key=entry.getKey();Object value=entry.getValue();
            if(key.equals("inheritsFrom"))continue;
            if(key.equals("libraries")){merged.put(key,mergeLibraries(Json.array(parent.get(key)),Json.array(value)));continue;}
            if(key.equals("arguments")){merged.put(key,mergeArguments(Json.object(parent.get(key)),Json.object(value)));continue;}
            if(key.equals("downloads")){Map<String,Object> downloads=new LinkedHashMap<>(Json.object(parent.get(key)));downloads.putAll(Json.object(value));merged.put(key,downloads);continue;}
            merged.put(key,value);
        }
        return merged;
    }
    // Venom patch: a loader's library replaces the base game's copy of the same artifact, whatever its version.
    private List<Object> mergeLibraries(List<Object> parent,List<Object> child){
        Set<String> replaced=new HashSet<>();for(Object lib:child)replaced.add(artifactKey(lib));
        List<Object> merged=new ArrayList<>();
        for(Object lib:parent){String key=artifactKey(lib);if(key.isEmpty()||!replaced.contains(key))merged.add(lib);}
        merged.addAll(child);return merged;
    }
    /** group:artifact plus classifier, so native jars stay separate from the main jar. */
    private static String artifactKey(Object lib){
        String[] p=Json.string(Json.get(lib,"name"),"").split(":");
        if(p.length<3)return "";
        return p[0]+":"+p[1]+(p.length>3?":"+p[3]:"");
    }
    private Map<String,Object> mergeArguments(Map<String,Object> parent,Map<String,Object> child){
        Map<String,Object> merged=new LinkedHashMap<>(parent);
        for(String key:List.of("jvm","game")){
            List<Object> base=new ArrayList<>(Json.array(parent.get(key))),extra=new ArrayList<>(Json.array(child.get(key)));
            if(key.equals("jvm")&&hasClassPathOption(extra))removeClassPathOption(base);
            base.addAll(extra);if(!base.isEmpty())merged.put(key,base);
        }
        for(Map.Entry<String,Object> e:child.entrySet())if(!e.getKey().equals("jvm")&&!e.getKey().equals("game"))merged.put(e.getKey(),e.getValue());
        return merged;
    }
    private boolean hasMissingFiles(Map<String,Object> version,String clientVersionId)throws IOException{
        Path versionDir=root.resolve("versions").resolve(clientVersionId);
        if(!Files.isRegularFile(versionDir.resolve(clientVersionId+".jar")))return true;
        boolean hasNatives=false;
        for(Object raw:Json.array(version.get("libraries"))){Map<String,Object> lib=Json.object(raw);if(!Rules.allowed(lib.get("rules"),Map.of()))continue;
            Map<String,Object> downloads=Json.object(lib.get("downloads"));
            Map<String,Object> artifact=Json.object(downloads.get("artifact"));String path=Json.string(artifact.get("path"),null);
            if(path!=null&&!Files.isRegularFile(root.resolve("libraries").resolve(path)))return true;
            String nativeKey=Json.string(Json.get(lib.get("natives"),Platform.mojangName()),null);
            if(nativeKey!=null){hasNatives=true;nativeKey=nativeKey.replace("${arch}",Platform.nativeArchToken());String nativePath=Json.string(Json.get(Json.object(downloads.get("classifiers")).get(nativeKey),"path"),null);
                if(nativePath!=null&&!Files.isRegularFile(root.resolve("libraries").resolve(nativePath)))return true;}
        }
        if(hasNatives){Path nativesDir=versionDir.resolve(clientVersionId+"-natives");if(!Files.isDirectory(nativesDir))return true;try(var walk=Files.walk(nativesDir)){if(walk.noneMatch(Files::isRegularFile))return true;}}
        Map<String,Object> asset=Json.object(version.get("assetIndex"));String assetId=Json.string(asset.get("id"),null);
        if(assetId!=null){Path indexPath=root.resolve("assets/indexes").resolve(assetId+".json");if(!Files.isRegularFile(indexPath))return true;
            Map<String,Object> index=Json.object(Json.parse(Files.readString(indexPath)));
            for(Object value:Json.object(index.get("objects")).values()){String hash=Json.string(Json.get(value,"hash"),"");if(hash.length()==40&&!Files.isRegularFile(root.resolve("assets/objects").resolve(hash.substring(0,2)).resolve(hash)))return true;}
        }
        Map<String,Object> logging=Json.object(Json.get(Json.object(version.get("logging")),"client"));
        Map<String,Object> logFile=Json.object(logging.get("file"));String logId=Json.string(logFile.get("id"),null);
        if(logId!=null&&!Files.isRegularFile(root.resolve("assets/log_configs").resolve(logId)))return true;
        return false;
    }
    private record ResolvedMetadata(Map<String,Object> metadata,String clientVersionId){}

    private List<String> buildClasspath(Map<String,Object> version,Map<String,Boolean> features)throws IOException{
        List<String> result=new ArrayList<>();for(Object raw:Json.array(version.get("libraries"))){Map<String,Object> lib=Json.object(raw);if(!Rules.allowed(lib.get("rules"),features))continue;
            Map<String,Object> artifact=Json.object(Json.get(lib.get("downloads"),"artifact"));String path=Json.string(artifact.get("path"),null);if(path==null)continue;
            Path jar=root.resolve("libraries").resolve(path).normalize();if(!jar.startsWith(root.resolve("libraries")))throw new IOException("Unsafe library path in metadata: "+path);
            if(Files.isRegularFile(jar))result.add(jar.toString());else listener.onLog("Library missing (reinstall may be required): "+jar);
        }return result;
    }
    private Map<String,String> placeholders(LaunchRequest r,Path gameDir,Path natives,String assetIndex,String cp){
        MinecraftSession s=r.session();Map<String,String> p=new HashMap<>();
        p.put("auth_player_name",s.username());p.put("version_name",r.versionId());p.put("game_directory",gameDir.toString());
        p.put("assets_root",root.resolve("assets").toString());p.put("assets_index_name",assetIndex);p.put("auth_uuid",s.uuid().toString());
        p.put("auth_access_token",s.accessToken());p.put("user_type",s.userType());p.put("version_type","release");
        p.put("natives_directory",natives.toString());p.put("library_directory",root.resolve("libraries").toString());p.put("classpath",cp);
        p.put("classpath_separator",File.pathSeparator);p.put("launcher_name","DragonRuntime");p.put("launcher_version","0.1.0");
        p.put("clientid","");p.put("game_assets",root.resolve("assets/virtual").resolve(assetIndex).toString());p.put("auth_session","token:"+s.accessToken()+":"+s.uuid());p.put("auth_xuid","");p.put("user_properties","{}");
        p.put("resolution_width",Integer.toString(r.width()==null?854:r.width()));p.put("resolution_height",Integer.toString(r.height()==null?480:r.height()));
        return p;
    }
    private List<String> argumentList(Object raw,Map<String,Boolean> features){
        List<String> out=new ArrayList<>();for(Object item:Json.array(raw)){
            if(item instanceof String s){out.add(s);continue;}Map<String,Object> object=Json.object(item);if(!Rules.allowed(object.get("rules"),features))continue;
            Object value=object.get("value");if(value instanceof String s)out.add(s);else for(Object v:Json.array(value))if(v instanceof String s)out.add(s);
        }return out;
    }
    private static boolean hasClassPathOption(List<Object> args){for(Object arg:args)if(arg instanceof String s&&(s.equals("-cp")||s.equals("-classpath")||s.equals("--class-path")))return true;return false;}
    private static void removeClassPathOption(List<Object> args){for(int i=0;i<args.size();i++)if(args.get(i) instanceof String s&&(s.equals("-cp")||s.equals("-classpath")||s.equals("--class-path"))){args.remove(i);if(i<args.size())args.remove(i);return;}}
    private static boolean containsClassPathArgument(List<String> args){for(int i=0;i<args.size();i++)if(args.get(i).equals("-cp")||args.get(i).equals("-classpath")||args.get(i).equals("--class-path"))return true;return false;}
    private static void replace(List<String> args,Map<String,String> values){for(int i=0;i<args.size();i++){String s=args.get(i);for(Map.Entry<String,String> e:values.entrySet())s=s.replace("${"+e.getKey()+"}",e.getValue());args.set(i,s);}}
    private static List<String> splitLegacyArguments(String value){List<String> out=new ArrayList<>();StringBuilder token=new StringBuilder();boolean quoted=false;for(int i=0;i<value.length();i++){char c=value.charAt(i);if(c=='"'){quoted=!quoted;}else if(Character.isWhitespace(c)&&!quoted){if(token.length()>0){out.add(token.toString());token.setLength(0);}}else token.append(c);}if(token.length()>0)out.add(token.toString());return out;}
    private void pumpOutput(Process p){try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream(),java.nio.charset.StandardCharsets.UTF_8))){String line;while((line=r.readLine())!=null)listener.onGameOutput(line);}catch(IOException e){if(p.isAlive())listener.onError("game-output",e);}}
}

package me.redlez.dragonruntime.internal;

import me.redlez.dragonruntime.RuntimeListener;
import me.redlez.dragonruntime.model.InstallRequest;
import me.redlez.dragonruntime.model.InstallResult;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class Installer {
    private final Path root; private final HttpFiles http; private final ExecutorService workers; private final RuntimeListener listener;
    public Installer(Path root,HttpFiles http,ExecutorService workers,RuntimeListener listener){this.root=root;this.http=http;this.workers=workers;this.listener=listener;}
    HttpFiles http(){ return http; }

    public InstallResult install(InstallRequest request) throws Exception {
        if(request.loader()!=InstallRequest.Loader.VANILLA)throw new UnsupportedOperationException("No "+request.loader()+" provider is installed. DragonRuntime 0.1 currently installs Vanilla; mod-loader adapters are the next milestone.");
        String id=request.minecraftVersion();
        listener.onLog("Resolving Minecraft "+id);
        Map<String,Object> versionEntry=null;
        for(Object item:Json.array(VersionManagerData.manifest(http,root).get("versions"))){Map<String,Object> v=Json.object(item);if(id.equals(Json.string(v.get("id"),""))){versionEntry=v;break;}}
        if(versionEntry==null)throw new IllegalArgumentException("Unknown Minecraft version: "+id);
        String metadataUrl=Json.string(versionEntry.get("url"),null);if(metadataUrl==null)throw new IOException("Version metadata URL missing for "+id);
        Path versionDir=root.resolve("versions").resolve(id);Files.createDirectories(versionDir);
        Path versionJsonFile=versionDir.resolve(id+".json");
        // Venom patch: only fetch the version file when the local copy is missing or out of date.
        String metadataSha1=Json.string(versionEntry.get("sha1"),null);
        boolean haveJson=Files.isRegularFile(versionJsonFile);
        if(!haveJson||metadataSha1==null||!HttpFiles.isValid(versionJsonFile,metadataSha1,0)){
            try{Files.writeString(versionJsonFile,http.getText(metadataUrl));}
            catch(IOException e){if(!haveJson)throw e;listener.onLog("Offline, using the saved version file for "+id);}
        }
        Map<String,Object> version=Json.object(Json.parse(Files.readString(versionJsonFile)));
        // Stays behind if the install is interrupted, so the version isn't listed as installed.
        Path incomplete=versionDir.resolve(".incomplete");Files.writeString(incomplete,"");

        List<DownloadTask> tasks=new ArrayList<>(); Set<Path> nativeArchives=new LinkedHashSet<>();
        for(Object raw:Json.array(version.get("libraries"))){Map<String,Object> lib=Json.object(raw);if(!Rules.allowed(lib.get("rules"),Map.of()))continue;
            Map<String,Object> downloads=Json.object(lib.get("downloads"));
            Map<String,Object> artifact=Json.object(downloads.get("artifact"));
            if(!artifact.isEmpty())addTask(tasks,artifact,root.resolve("libraries"));
            Map<String,Object> natives=Json.object(lib.get("natives"));String nativeKey=Json.string(natives.get(Platform.mojangName()),null);
            if(nativeKey!=null){nativeKey=nativeKey.replace("${arch}",Platform.nativeArchToken());Map<String,Object> classifiers=Json.object(downloads.get("classifiers"));Map<String,Object> nativeArtifact=Json.object(classifiers.get(nativeKey));if(!nativeArtifact.isEmpty()){Path p=addTask(tasks,nativeArtifact,root.resolve("libraries"));nativeArchives.add(p);}}
        }

        Map<String,Object> client=Json.object(Json.get(version.get("downloads"),"client"));
        if(!client.isEmpty()){
            String clientUrl=Json.string(client.get("url"),null);
            if(clientUrl==null)throw new IOException("Minecraft client download URL is missing for version "+id);
            Path clientJar=versionDir.resolve(id+".jar");
            tasks.add(new DownloadTask(clientUrl,clientJar,Json.string(client.get("sha1"),null),
                    Json.longValue(client.get("size"),0),"Minecraft client "+id));
        } else throw new IOException("Minecraft client download is missing for version "+id);

        Map<String,Object> logging=Json.object(version.get("logging"));
        Map<String,Object> clientLogging=Json.object(logging.get("client"));
        Map<String,Object> loggingFile=Json.object(clientLogging.get("file"));
        if(!loggingFile.isEmpty()){
            String loggingId=Json.string(loggingFile.get("id"),"client-log4j.xml");
            Path loggingPath=root.resolve("assets/log_configs").resolve(loggingId);
            tasks.add(new DownloadTask(Json.string(loggingFile.get("url"),null),loggingPath,
                    Json.string(loggingFile.get("sha1"),null),Json.longValue(loggingFile.get("size"),0),"Logging config "+loggingId));
        }

        Map<String,Object> assetIndex=Json.object(version.get("assetIndex"));String assetIndexId=Json.string(assetIndex.get("id"),null);
        if(assetIndexId!=null){Path indexPath=root.resolve("assets/indexes").resolve(assetIndexId+".json");
            DownloadTask indexTask=new DownloadTask(Json.string(assetIndex.get("url"),null),indexPath,Json.string(assetIndex.get("sha1"),null),Json.longValue(assetIndex.get("size"),0),"Asset index "+assetIndexId);tasks.add(indexTask);
            // Fetch index first; then queue its objects.
            runTasks(List.of(indexTask));Map<String,Object> index=Json.object(Json.parse(Files.readString(indexPath)));
            Map<String,Object> objects=Json.object(index.get("objects"));
            for(Map.Entry<String,Object> entry:objects.entrySet()){Map<String,Object> obj=Json.object(entry.getValue());String hash=Json.string(obj.get("hash"),"");if(hash.length()!=40)continue;
                Path dest=root.resolve("assets/objects").resolve(hash.substring(0,2)).resolve(hash);
                tasks.add(new DownloadTask("https://resources.download.minecraft.net/"+hash.substring(0,2)+"/"+hash,dest,hash,Json.longValue(obj.get("size"),0),"Asset "+entry.getKey()));
            }
            // Virtual asset links are materialized after object downloads complete.
        }

        List<DownloadTask> missing=findMissing(tasks);
        long bytes=missing.stream().mapToLong(t->Math.max(0,t.size)).sum();
        listener.onLog("Installing "+id+": "+missing.size()+" files, about "+bytes+" bytes ("+(tasks.stream().map(DownloadTask::path).distinct().count()-missing.size())+" already there)");
        runTasks(missing);
        if(assetIndexId!=null){Path indexPath=root.resolve("assets/indexes").resolve(assetIndexId+".json");createVirtualAssets(Json.object(Json.parse(Files.readString(indexPath))),indexPath);}
        Path nativesDir=versionDir.resolve(id+"-natives");
        try{
            if(Files.exists(nativesDir))try(var walk=Files.walk(nativesDir)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
            Files.createDirectories(nativesDir);
            for(Path archive:nativeArchives)NativeExtractor.extract(archive,nativesDir);
        }catch(IOException e){
            // Windows locks these while a game is running; the ones already there still work.
            if(!Files.isDirectory(nativesDir))throw e;
            listener.onLog("Kept the existing native files: "+e.getMessage());
        }
        Files.deleteIfExists(incomplete);
        return new InstallResult(id,id,root,bytes);
    }

    private Path addTask(List<DownloadTask> tasks,Map<String,Object> item,Path base) throws IOException {
        String url=Json.string(item.get("url"),null),relative=Json.string(item.get("path"),null),sha1=Json.string(item.get("sha1"),null);
        if(url==null||relative==null)throw new IOException("Invalid download metadata: missing URL or path");
        Path destination=base.resolve(relative).normalize();if(!destination.startsWith(base.normalize()))throw new IOException("Unsafe download path: "+relative);
        tasks.add(new DownloadTask(url,destination,sha1,Json.longValue(item.get("size"),0),destination.getFileName().toString()));return destination;
    }
    /** Checks what is already on disk (size and SHA-1) and returns only what still has to be fetched. */
    private List<DownloadTask> findMissing(List<DownloadTask> tasks) throws Exception {
        Map<Path,DownloadTask> unique=new LinkedHashMap<>();for(DownloadTask task:tasks)unique.put(task.path,task);
        listener.onLog("Checking "+unique.size()+" files");
        Map<DownloadTask,Future<Boolean>> checks=new LinkedHashMap<>();
        for(DownloadTask task:unique.values())checks.put(task,workers.submit(()->HttpFiles.isValid(task.path,task.sha1,task.size)));
        List<DownloadTask> missing=new ArrayList<>();
        for(var check:checks.entrySet())if(!check.getValue().get())missing.add(check.getKey());
        return missing;
    }
    private void runTasks(List<DownloadTask> tasks) throws Exception {
        List<Future<?>> futures=new ArrayList<>();for(DownloadTask task:tasks)futures.add(workers.submit(()->{try{http.download(task.url,task.path,task.sha1,task.size,task.name);}catch(Exception e){throw new CompletionException(e);}}));
        Exception failure=null;for(Future<?> future:futures){try{future.get();}catch(ExecutionException e){Throwable cause=e.getCause();if(cause instanceof CompletionException&&cause.getCause()!=null)cause=cause.getCause();if(failure==null)failure=cause instanceof Exception ex?ex:new Exception(cause);else failure.addSuppressed(cause);}catch(InterruptedException e){Thread.currentThread().interrupt();throw e;}}
        if(failure!=null)throw failure;
    }
    private void createVirtualAssets(Map<String,Object> index,Path indexPath) throws IOException {
        boolean virtual=Json.bool(index.get("virtual"),false),mapToResources=Json.bool(index.get("map_to_resources"),false);if(!virtual&&!mapToResources)return;
        String id=indexPath.getFileName().toString().replaceFirst("\\.json$","");Path source=root.resolve("assets/objects");Path target=root.resolve("assets/virtual").resolve(id);
        for(Map.Entry<String,Object> e:Json.object(index.get("objects")).entrySet()){
            String hash=Json.string(Json.get(e.getValue(),"hash"),"");if(hash.length()!=40)continue;Path src=source.resolve(hash.substring(0,2)).resolve(hash);if(!Files.isRegularFile(src))continue;
            Path dest=target.resolve(e.getKey()).normalize();if(!dest.startsWith(target))throw new IOException("Unsafe virtual asset path");Files.createDirectories(dest.getParent());if(!Files.exists(dest))Files.copy(src,dest);
            if(mapToResources){Path resources=root.resolve("resources").resolve(e.getKey()).normalize();if(resources.startsWith(root.resolve("resources"))){Files.createDirectories(resources.getParent());if(!Files.exists(resources))Files.copy(src,resources);}}
        }
    }
    private record DownloadTask(String url,Path path,String sha1,long size,String name) { }

    /** Manifest cache helper duplicated here to keep Installer independent of public API internals. */
    private static final class VersionManagerData {
        static Map<String,Object> manifest(HttpFiles http,Path root)throws Exception{
            Path file=root.resolve("cache/version_manifest_v2.json");if(Files.isRegularFile(file)&&Files.getLastModifiedTime(file).toInstant().isAfter(java.time.Instant.now().minusSeconds(3600)))return Json.object(Json.parse(Files.readString(file)));
            try{String json=http.getText("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");Files.createDirectories(file.getParent());Files.writeString(file,json);return Json.object(Json.parse(json));}
            catch(IOException e){if(!Files.isRegularFile(file))throw e;return Json.object(Json.parse(Files.readString(file)));}
        }
    }
}

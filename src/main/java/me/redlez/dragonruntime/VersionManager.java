package me.redlez.dragonruntime;

import me.redlez.dragonruntime.internal.HttpFiles;
import me.redlez.dragonruntime.internal.Json;
import me.redlez.dragonruntime.model.VersionInfo;
import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** Queries the official Mojang version manifest. */
public final class VersionManager {
    static final String MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private final Path cacheDirectory;
    private final HttpFiles http;
    VersionManager(Path cacheDirectory, HttpFiles http) { this.cacheDirectory=cacheDirectory; this.http=http; }

    public List<VersionInfo> list() throws IOException, InterruptedException { return list(false); }
    public List<VersionInfo> list(boolean refresh) throws IOException, InterruptedException {
        Map<String,Object> root=manifest(refresh); List<VersionInfo> result=new ArrayList<>();
        for(Object item:Json.array(root.get("versions"))){Map<String,Object> v=Json.object(item);
            try{result.add(new VersionInfo(Json.string(v.get("id"),""),Json.string(v.get("type"),"unknown"),Instant.parse(Json.string(v.get("releaseTime"),Instant.EPOCH.toString())),Json.string(v.get("url"),"")));}
            catch(RuntimeException ignored){ }
        }
        return Collections.unmodifiableList(result);
    }
    public Optional<VersionInfo> find(String id) throws IOException, InterruptedException {
        return list().stream().filter(v->v.id().equals(id)).findFirst();
    }
    public String latestRelease() throws IOException, InterruptedException { return Json.string(Json.get(manifest(false).get("latest"),"release"),""); }
    public String latestSnapshot() throws IOException, InterruptedException { return Json.string(Json.get(manifest(false).get("latest"),"snapshot"),""); }
    Map<String,Object> manifest(boolean refresh) throws IOException, InterruptedException {
        Path file=cacheDirectory.resolve("version_manifest_v2.json");
        if(!refresh&&Files.isRegularFile(file)&&Files.getLastModifiedTime(file).toInstant().isAfter(Instant.now().minusSeconds(3600)))return Json.object(Json.parse(Files.readString(file)));
        String content;
        try{content=http.getText(MANIFEST_URL);}
        catch(IOException e){if(!Files.isRegularFile(file))throw e;return Json.object(Json.parse(Files.readString(file)));}
Files.createDirectories(file.getParent());Files.writeString(file,content,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING);
        return Json.object(Json.parse(content));
    }
}

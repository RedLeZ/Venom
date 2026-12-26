package me.redlez.dragonruntime.loader;

import me.redlez.dragonruntime.RuntimeListener;
import me.redlez.dragonruntime.internal.*;
import me.redlez.dragonruntime.model.InstallRequest;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Built-in Forge client installer adapter, based on Forge's published installer and promotions metadata. */
public final class ForgeLoaderProvider implements LoaderProvider {
    private static final String PROMOTIONS_URL="https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json";
    private static final String FORGE_MAVEN="https://maven.minecraftforge.net/net/minecraftforge/forge/";
    private final Path gameDirectory;
    private final HttpFiles http;
    private final RuntimeListener listener;

    public ForgeLoaderProvider(Path gameDirectory,HttpFiles http,RuntimeListener listener){this.gameDirectory=gameDirectory;this.http=http;this.listener=listener;}
    @Override public InstallRequest.Loader loader(){return InstallRequest.Loader.FORGE;}

    @Override public List<String> listVersions(String minecraftVersion)throws Exception{
        Map<String,Object> promos=promotions();Set<String> versions=new TreeSet<>();
        for(Map.Entry<String,Object> e:promos.entrySet())if(e.getKey().startsWith(minecraftVersion+"-"))versions.add(Json.string(e.getValue(),""));
        versions.remove("");return List.copyOf(versions);
    }

    @Override public String install(String minecraftVersion,String requestedLoaderVersion,Path ignoredGameDirectory)throws Exception{
        String forgeBuild=resolveBuild(minecraftVersion,requestedLoaderVersion);
        if(!forgeBuild.matches("[A-Za-z0-9._+-]+"))throw new IllegalArgumentException("Invalid Forge build version: "+forgeBuild);
        String fullVersion=minecraftVersion+"-"+forgeBuild;
        String profileId=minecraftVersion+"-forge-"+forgeBuild;
        Path profileJson=gameDirectory.resolve("versions").resolve(profileId).resolve(profileId+".json");
        if(!Files.isRegularFile(profileJson)){
            Path installerDir=gameDirectory.resolve("runtime/installers/forge");Files.createDirectories(installerDir);
            Path installerJar=installerDir.resolve(fullVersion+"-installer.jar");
            String installerUrl=FORGE_MAVEN+fullVersion+"/forge-"+fullVersion+"-installer.jar";
            String installerSha1=null;
            try{installerSha1=http.getText(installerUrl+".sha1").trim().split("\\s+")[0];}catch(Exception ignored){}
            if(installerSha1==null||installerSha1.length()!=40)Files.deleteIfExists(installerJar);
            http.download(installerUrl,installerJar,installerSha1,0,"Forge installer "+fullVersion);
            try(java.util.zip.ZipFile ignored=new java.util.zip.ZipFile(installerJar.toFile())){}catch(IOException e){Files.deleteIfExists(installerJar);throw new IOException("Downloaded Forge installer is not a valid JAR: "+installerJar,e);}

            Path vanillaJson=gameDirectory.resolve("versions").resolve(minecraftVersion).resolve(minecraftVersion+".json");
            if(!Files.isRegularFile(vanillaJson))throw new FileNotFoundException("Vanilla base version is not installed: "+minecraftVersion);
            Map<String,Object> vanilla=Json.object(Json.parse(Files.readString(vanillaJson)));
            int requiredJava=Json.integer(Json.get(vanilla.get("javaVersion"),"majorVersion"),8);
            Path javaExecutable=JavaRuntime.select(null,requiredJava,gameDirectory.resolve("runtime"),http,listener);
            listener.onLog("Running Forge client installer for "+fullVersion);
            Process process=new ProcessBuilder(javaExecutable.toString(),"-jar",installerJar.toString(),"--installClient",gameDirectory.toString())
                    .directory(gameDirectory.toFile()).redirectErrorStream(true).start();
            try(BufferedReader output=new BufferedReader(new InputStreamReader(process.getInputStream(),java.nio.charset.StandardCharsets.UTF_8))){String line;while((line=output.readLine())!=null)listener.onLog("[Forge] "+line);}
            int exit=process.waitFor();if(exit!=0)throw new IOException("Forge installer failed with exit code "+exit+" for "+fullVersion);
        }
        if(!Files.isRegularFile(profileJson))profileJson=findProfile(minecraftVersion,forgeBuild);
        if(profileJson==null||!Files.isRegularFile(profileJson))throw new IOException("Forge installer completed but did not create the expected profile: "+profileId);
        profileId=profileJson.getFileName().toString().replaceFirst("\\.json$","");
        Map<String,Object> installedProfile=Json.object(Json.parse(Files.readString(profileJson)));
        if(!minecraftVersion.equals(Json.string(installedProfile.get("inheritsFrom"),"")))
            throw new IOException("Forge profile does not inherit from the requested Minecraft version: "+profileId);
        ensureLibraries(profileJson,minecraftVersion);
        listener.onLog("Forge profile installed: "+profileId);
        return profileId;
    }

    private String resolveBuild(String mc,String requested)throws Exception{
        if(requested==null||requested.isBlank()||requested.equalsIgnoreCase("latest")||requested.equalsIgnoreCase("recommended")){
            Map<String,Object> promos=promotions();String key=mc+"-"+(requested==null||requested.isBlank()?"latest":requested.toLowerCase(Locale.ROOT));
            String build=Json.string(promos.get(key),null);if(build==null&&key.endsWith("-recommended"))build=Json.string(promos.get(mc+"-latest"),null);
            if(build==null)throw new IllegalArgumentException("No Forge "+(requested==null?"latest":requested)+" build is published for Minecraft "+mc);
            return build;
        }
        String value=requested.trim();
        if(value.startsWith(mc+"-forge-"))return value.substring((mc+"-forge-").length());
        if(value.startsWith(mc+"-"))return value.substring((mc+"-").length());
        return value;
    }

    private Map<String,Object> promotions()throws Exception{return Json.object(Json.get(Json.parse(http.getText(PROMOTIONS_URL)),"promos"));}

    private Path findProfile(String mc,String build)throws IOException{
        Path versions=gameDirectory.resolve("versions");if(!Files.isDirectory(versions))return null;
        try(var dirs=Files.list(versions)){
            for(Path dir:dirs.filter(Files::isDirectory).toList()){
                String id=dir.getFileName().toString();if(!id.toLowerCase(Locale.ROOT).contains("forge")||!id.contains(build))continue;
                Path json=dir.resolve(id+".json");if(!Files.isRegularFile(json))continue;
                try{Map<String,Object> meta=Json.object(Json.parse(Files.readString(json)));if(mc.equals(Json.string(meta.get("inheritsFrom"),"")))return json;}catch(Exception ignored){}
            }
        }
        return null;
    }

    private void ensureLibraries(Path profileJson,String minecraftVersion)throws Exception{
        Map<String,Object> profile=Json.object(Json.parse(Files.readString(profileJson)));
        Path nativesDir=gameDirectory.resolve("versions").resolve(minecraftVersion).resolve(minecraftVersion+"-natives");Files.createDirectories(nativesDir);
        for(Object raw:Json.array(profile.get("libraries"))){Map<String,Object> lib=Json.object(raw);if(!Rules.allowed(lib.get("rules"),Map.of()))continue;
            Map<String,Object> downloads=Json.object(lib.get("downloads"));Map<String,Object> artifact=Json.object(downloads.get("artifact"));
            if(!artifact.isEmpty()){
                String rel=Json.string(artifact.get("path"),null),url=Json.string(artifact.get("url"),null);
                if(rel!=null&&url!=null){Path target=gameDirectory.resolve("libraries").resolve(rel).normalize();if(!target.startsWith(gameDirectory.resolve("libraries")))throw new IOException("Unsafe Forge library path: "+rel);
                    http.download(url,target,Json.string(artifact.get("sha1"),null),Json.longValue(artifact.get("size"),0),"Forge library "+target.getFileName());}
            }
            String nativeKey=Json.string(Json.get(lib.get("natives"),Platform.mojangName()),null);
            if(nativeKey!=null){nativeKey=nativeKey.replace("${arch}",Platform.nativeArchToken());Map<String,Object> nativeArtifact=Json.object(Json.object(downloads.get("classifiers")).get(nativeKey));
                String rel=Json.string(nativeArtifact.get("path"),null),url=Json.string(nativeArtifact.get("url"),null);
                if(rel!=null&&url!=null){Path target=gameDirectory.resolve("libraries").resolve(rel).normalize();if(!target.startsWith(gameDirectory.resolve("libraries")))throw new IOException("Unsafe Forge native path: "+rel);
                    http.download(url,target,Json.string(nativeArtifact.get("sha1"),null),Json.longValue(nativeArtifact.get("size"),0),"Forge native "+target.getFileName());NativeExtractor.extract(target,nativesDir);}
            }
        }
    }
}

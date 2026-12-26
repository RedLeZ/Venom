package me.redlez.dragonruntime;

import me.redlez.dragonruntime.internal.*;
import me.redlez.dragonruntime.loader.LoaderProvider;
import me.redlez.dragonruntime.loader.ForgeLoaderProvider;
import me.redlez.dragonruntime.model.*;
import java.io.IOException;
import java.nio.file.*;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/**
 * Entry point for the standalone Minecraft runtime.
 * The runtime has no UI dependencies; clients observe work through RuntimeListener.
 */
public final class MinecraftRuntime implements AutoCloseable {
    private final Path gameDirectory;
    private final RuntimeListener listener;
    private final ExecutorService workers;
    private final HttpFiles http;
    private final Installer installer;
    private final Launcher launcher;
    private final VersionManager versions;
    private final Map<InstallRequest.Loader,LoaderProvider> loaderProviders;

    private MinecraftRuntime(Builder b) {
        gameDirectory=b.gameDirectory.toAbsolutePath().normalize();listener=b.listener;
        workers=Executors.newFixedThreadPool(b.downloadThreads,r->{Thread t=new Thread(r,"DragonRuntime-Download");t.setDaemon(true);return t;});
        HttpClient client=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).connectTimeout(Duration.ofSeconds(20)).build();
        http=new HttpFiles(client,listener);installer=new Installer(gameDirectory,http,workers,listener);
        launcher=new Launcher(gameDirectory,listener,installer);versions=new VersionManager(gameDirectory.resolve("cache"),http);
        Map<InstallRequest.Loader,LoaderProvider> providers=new EnumMap<>(InstallRequest.Loader.class);
        providers.put(InstallRequest.Loader.FORGE,new ForgeLoaderProvider(gameDirectory,http,listener));
        ServiceLoader.load(LoaderProvider.class).forEach(p->providers.put(p.loader(),p));loaderProviders=Collections.unmodifiableMap(providers);
    }

    public static Builder builder(){return new Builder();}
    public Path gameDirectory(){return gameDirectory;}
    public VersionManager versions(){return versions;}

    public InstallResult install(InstallRequest request)throws Exception{
        Objects.requireNonNull(request,"request");
        if(request.loader()==InstallRequest.Loader.VANILLA)return installer.install(request);
        LoaderProvider provider=loaderProviders.get(request.loader());
        if(provider==null)throw new UnsupportedOperationException("No "+request.loader()+" adapter is registered. Add a LoaderProvider through Java ServiceLoader.");
        installer.install(InstallRequest.vanilla(request.minecraftVersion()));
        listener.onLog("Installing "+request.loader()+" for Minecraft "+request.minecraftVersion());
        String profileId=provider.install(request.minecraftVersion(),request.loaderVersion(),gameDirectory);
        return new InstallResult(request.minecraftVersion(),profileId,gameDirectory,0);
    }
    public CompletableFuture<InstallResult> installAsync(InstallRequest request){return CompletableFuture.supplyAsync(()->{try{return install(request);}catch(Exception e){throw new CompletionException(e);}});}
    public List<String> loaderVersions(InstallRequest.Loader loader,String minecraftVersion)throws Exception{
        if(loader==InstallRequest.Loader.VANILLA)return versions.list().stream().filter(v->v.type().equals("release")).map(VersionInfo::id).toList();
        LoaderProvider provider=loaderProviders.get(loader);if(provider==null)throw new UnsupportedOperationException("No "+loader+" adapter is registered");return List.copyOf(provider.listVersions(minecraftVersion));
    }
    public GameProcess launch(LaunchRequest request)throws Exception{return launcher.launch(Objects.requireNonNull(request,"request"));}
    public CompletableFuture<GameProcess> launchAsync(LaunchRequest request){return CompletableFuture.supplyAsync(()->{try{return launch(request);}catch(Exception e){throw new CompletionException(e);}});}

    @Override public void close(){workers.shutdown();}

    /** Locates the conventional Minecraft directory for the current operating system. */
    public static Path defaultGameDirectory(){
        String os=System.getProperty("os.name","").toLowerCase(Locale.ROOT);Path home=Path.of(System.getProperty("user.home"));
        if(os.contains("win")){String appData=System.getenv("APPDATA");return (appData==null?home.resolve("AppData/Roaming"):Path.of(appData)).resolve(".minecraft");}
        if(os.contains("mac"))return home.resolve("Library/Application Support/minecraft");
        return home.resolve(".minecraft");
    }

    public static final class Builder {
        private Path gameDirectory=defaultGameDirectory();
        private RuntimeListener listener=new RuntimeListener(){};
        private int downloadThreads=6;
        private Builder(){}
        public Builder gameDirectory(Path path){gameDirectory=Objects.requireNonNull(path);return this;}
        public Builder listener(RuntimeListener value){listener=value==null?new RuntimeListener(){}:value;return this;}
        public Builder downloadThreads(int count){if(count<1||count>32)throw new IllegalArgumentException("downloadThreads must be between 1 and 32");downloadThreads=count;return this;}
        public MinecraftRuntime build(){return new MinecraftRuntime(this);}
    }
}

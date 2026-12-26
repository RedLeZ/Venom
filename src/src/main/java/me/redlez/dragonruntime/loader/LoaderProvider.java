package me.redlez.dragonruntime.loader;

import me.redlez.dragonruntime.model.InstallRequest;
import java.nio.file.Path;
import java.util.List;

/** Extension point for external mod-loader adapters. Register implementations with ServiceLoader. */
public interface LoaderProvider {
    InstallRequest.Loader loader();
    List<String> listVersions(String minecraftVersion) throws Exception;
    /** Installs the loader and returns the profile/version id that the runtime should launch. */
    String install(String minecraftVersion, String loaderVersion, Path gameDirectory) throws Exception;
}

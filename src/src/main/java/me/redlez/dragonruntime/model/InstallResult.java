package me.redlez.dragonruntime.model;

import java.nio.file.Path;

public record InstallResult(String minecraftVersion, String installedVersionId, Path gameDirectory, long downloadedBytes) { }

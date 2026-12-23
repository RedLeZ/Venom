package me.redlez.dragonruntime.model;

import java.nio.file.Path;
import java.util.*;

public final class LaunchRequest {
    private final String versionId;
    private final MinecraftSession session;
    private final int minMemoryMb, maxMemoryMb;
    private final Path javaExecutable, gameDirectory;
    private final Integer width, height;
    private final List<String> extraJvmArguments, extraGameArguments;
    private final Map<String, Boolean> features;
    private final boolean installIfMissing;

    private LaunchRequest(Builder b) {
        versionId = Objects.requireNonNull(b.versionId, "versionId");
        session = Objects.requireNonNull(b.session, "session");
        minMemoryMb = b.minMemoryMb; maxMemoryMb = b.maxMemoryMb;
        javaExecutable = b.javaExecutable; gameDirectory = b.gameDirectory;
        width = b.width; height = b.height;
        extraJvmArguments = List.copyOf(b.extraJvmArguments);
        extraGameArguments = List.copyOf(b.extraGameArguments);
        features = Map.copyOf(b.features);
        installIfMissing = b.installIfMissing;
        if (versionId.isBlank() || !versionId.matches("[A-Za-z0-9._-]+")) throw new IllegalArgumentException("Invalid Minecraft version id: " + versionId);
        if (minMemoryMb < 0 || maxMemoryMb < 512 || (minMemoryMb > 0 && minMemoryMb > maxMemoryMb))
            throw new IllegalArgumentException("Invalid memory values");
        if ((width == null) != (height == null) || (width != null && (width <= 0 || height <= 0)))
            throw new IllegalArgumentException("Width and height must both be positive");
    }

    public String versionId() { return versionId; }
    public MinecraftSession session() { return session; }
    public int minMemoryMb() { return minMemoryMb; }
    public int maxMemoryMb() { return maxMemoryMb; }
    public Path javaExecutable() { return javaExecutable; }
    public Path gameDirectory() { return gameDirectory; }
    public Integer width() { return width; }
    public Integer height() { return height; }
    public List<String> extraJvmArguments() { return extraJvmArguments; }
    public List<String> extraGameArguments() { return extraGameArguments; }
    public Map<String, Boolean> features() { return features; }
    public boolean installIfMissing() { return installIfMissing; }

    public static Builder builder(String versionId, MinecraftSession session) { return new Builder(versionId, session); }
    public static final class Builder {
        private final String versionId; private final MinecraftSession session;
        private int minMemoryMb = 512, maxMemoryMb = 4096;
        private Path javaExecutable, gameDirectory;
        private Integer width, height;
        private final List<String> extraJvmArguments = new ArrayList<>(), extraGameArguments = new ArrayList<>();
        private final Map<String, Boolean> features = new HashMap<>();
        private boolean installIfMissing = true;
        private Builder(String versionId, MinecraftSession session) { this.versionId = versionId; this.session = session; }
        public Builder memory(int minMb, int maxMb) { minMemoryMb = minMb; maxMemoryMb = maxMb; return this; }
        public Builder javaExecutable(Path path) { javaExecutable = path; return this; }
        public Builder gameDirectory(Path path) { gameDirectory = path; return this; }
        public Builder resolution(int w, int h) { width = w; height = h; return this; }
        public Builder addJvmArgument(String value) { extraJvmArguments.add(value); return this; }
        public Builder addGameArgument(String value) { extraGameArguments.add(value); return this; }
        public Builder feature(String name, boolean enabled) { features.put(name, enabled); return this; }
        public Builder installIfMissing(boolean value) { installIfMissing = value; return this; }
        public LaunchRequest build() { return new LaunchRequest(this); }
    }
}

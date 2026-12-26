package me.redlez.dragonruntime.model;

import java.util.Objects;

/** Describes a Minecraft version and the loader profile to install. */
public final class InstallRequest {
    public enum Loader { VANILLA, FORGE, FABRIC, NEOFORGE, QUILT }

    private final String minecraftVersion;
    private final Loader loader;
    private final String loaderVersion;

    private InstallRequest(Builder builder) {
        this.minecraftVersion = Objects.requireNonNull(builder.minecraftVersion, "minecraftVersion").trim();
        if (minecraftVersion.isEmpty() || !minecraftVersion.matches("[A-Za-z0-9._-]+")) throw new IllegalArgumentException("Invalid Minecraft version id: " + minecraftVersion);
        this.loader = Objects.requireNonNull(builder.loader, "loader");
        this.loaderVersion = builder.loaderVersion;
    }

    public String minecraftVersion() { return minecraftVersion; }
    public Loader loader() { return loader; }
    public String loaderVersion() { return loaderVersion; }

    public static Builder builder(String minecraftVersion) { return new Builder(minecraftVersion); }
    public static InstallRequest vanilla(String minecraftVersion) { return builder(minecraftVersion).build(); }

    public static final class Builder {
        private final String minecraftVersion;
        private Loader loader = Loader.VANILLA;
        private String loaderVersion;
        private Builder(String minecraftVersion) { this.minecraftVersion = minecraftVersion; }
        public Builder loader(Loader loader) { this.loader = loader; return this; }
        public Builder loaderVersion(String version) { this.loaderVersion = version; return this; }
        public InstallRequest build() { return new InstallRequest(this); }
    }
}

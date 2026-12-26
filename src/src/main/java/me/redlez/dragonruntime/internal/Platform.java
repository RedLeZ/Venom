package me.redlez.dragonruntime.internal;

import java.util.Locale;

public final class Platform {
    public enum OS { WINDOWS, OSX, LINUX, UNKNOWN }
    private static final String NAME = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    private static final String ARCH = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
    private Platform() { }
    public static OS os() {
        if (NAME.contains("win")) return OS.WINDOWS;
        if (NAME.contains("mac") || NAME.contains("darwin")) return OS.OSX;
        if (NAME.contains("linux") || NAME.contains("unix") || NAME.contains("bsd")) return OS.LINUX;
        return OS.UNKNOWN;
    }
    public static String mojangName() { return switch (os()) { case WINDOWS -> "windows"; case OSX -> "osx"; case LINUX -> "linux"; default -> "unknown"; }; }
    public static boolean isArm() { return ARCH.contains("aarch64") || ARCH.contains("arm64") || ARCH.startsWith("arm"); }
    public static String adoptiumArch() { if (ARCH.contains("aarch64") || ARCH.contains("arm64")) return "aarch64"; if (ARCH.startsWith("arm")) return "arm"; return "x64"; }
    public static String nativeArchToken() { return ARCH.contains("64") ? "64" : "32"; }
    public static String executableName() { return os() == OS.WINDOWS ? "java.exe" : "java"; }
}

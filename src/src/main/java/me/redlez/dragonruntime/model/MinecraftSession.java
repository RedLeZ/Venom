package me.redlez.dragonruntime.model;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;

/** Account/session data supplied by an authentication integration. */
public final class MinecraftSession {
    private final String username;
    private final UUID uuid;
    private final String accessToken;
    private final String userType;
    private final boolean authenticated;

    private MinecraftSession(String username, UUID uuid, String accessToken, String userType, boolean authenticated) {
        this.username = Objects.requireNonNull(username, "username");
        this.uuid = Objects.requireNonNull(uuid, "uuid");
        this.accessToken = Objects.requireNonNull(accessToken, "accessToken");
        this.userType = Objects.requireNonNull(userType, "userType");
        this.authenticated = authenticated;
        if (username.isBlank()) throw new IllegalArgumentException("Username cannot be empty");
    }

    /** Development/offline identity. Online-mode servers generally reject this session. */
    public static MinecraftSession offline(String username) {
        UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8));
        return new MinecraftSession(username, id, "0", "legacy", false);
    }

    /** Use with a token obtained from an authorized Microsoft/Minecraft authentication flow. */
    public static MinecraftSession authenticated(String username, UUID uuid, String accessToken) {
        return new MinecraftSession(username, uuid, accessToken, "msa", true);
    }

    public String username() { return username; }
    public UUID uuid() { return uuid; }
    public String accessToken() { return accessToken; }
    public String userType() { return userType; }
    public boolean authenticated() { return authenticated; }
}

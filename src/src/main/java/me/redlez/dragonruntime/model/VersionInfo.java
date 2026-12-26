package me.redlez.dragonruntime.model;

import java.time.Instant;

public record VersionInfo(String id, String type, Instant releaseTime, String metadataUrl) { }

package com.fxk.sync;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * User-editable configuration for cross-player FXKVisual sync.
 * Stored in config/fxksync.json.
 */
public final class SyncConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile SyncConfig instance;

    public boolean enabled = true;
    public boolean syncCosmetics = true;
    public boolean syncAnimations = true;
    public boolean showBadge = true;
    public int heartbeatSeconds = 8;
    public int ttlSeconds = 30;
    public List<String> brokers = new ArrayList<>(Arrays.asList(
            "wss://broker.emqx.io:8084/mqtt",
            "wss://broker.hivemq.com:8884/mqtt"
    ));

    public static SyncConfig get() {
        SyncConfig cfg = instance;
        if (cfg == null) {
            synchronized (SyncConfig.class) {
                cfg = instance;
                if (cfg == null) {
                    cfg = load();
                    instance = cfg;
                }
            }
        }
        return cfg;
    }

    private static SyncConfig load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("fxksync.json");
        try {
            if (Files.isRegularFile(path)) {
                String text = Files.readString(path, StandardCharsets.UTF_8);
                SyncConfig cfg = GSON.fromJson(text, SyncConfig.class);
                if (cfg != null) {
                    cfg.sanitize();
                    return cfg;
                }
            }
        } catch (Throwable ignored) {
        }
        SyncConfig cfg = new SyncConfig();
        cfg.sanitize();
        try {
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(cfg), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
        }
        return cfg;
    }

    private void sanitize() {
        if (heartbeatSeconds < 3) heartbeatSeconds = 3;
        if (heartbeatSeconds > 20) heartbeatSeconds = 20;
        if (ttlSeconds < heartbeatSeconds * 2) ttlSeconds = heartbeatSeconds * 2;
        if (ttlSeconds > 120) ttlSeconds = 120;
        List<String> valid = new ArrayList<>();
        if (brokers != null) {
            for (String broker : brokers) {
                if (broker == null) continue;
                String trimmed = broker.trim();
                if (trimmed.startsWith("ws://") || trimmed.startsWith("wss://")) {
                    valid.add(trimmed);
                }
            }
        }
        if (valid.isEmpty()) {
            valid.add("wss://broker.emqx.io:8084/mqtt");
            valid.add("wss://broker.hivemq.com:8884/mqtt");
        }
        brokers = valid;
    }
}

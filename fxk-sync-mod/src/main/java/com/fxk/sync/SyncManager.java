package com.fxk.sync;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Keeps the local FXK user's profile published on a public MQTT broker (retained message scoped
 * to the current server) and collects profiles of other FXK users on the same server.
 * None of this runs on the render thread and every failure is swallowed, so networking can
 * never crash or block the game.
 */
public final class SyncManager {
    private static final boolean FXK_LOADED = FabricLoader.getInstance().isModLoaded("fxkvisual");
    private static final ConcurrentHashMap<String, RosterEntry> PROFILES = new ConcurrentHashMap<>();
    private static final long LOOP_DELAY_MS = 200L;
    private static volatile boolean running;
    private static Thread worker;

    private SyncManager() {
    }

    public static final class RosterEntry {
        public final String uuid;
        public final String name;
        public final String rawJson;
        public final long lastSeen;

        RosterEntry(String uuid, String name, String rawJson, long lastSeen) {
            this.uuid = uuid;
            this.name = name;
            this.rawJson = rawJson;
            this.lastSeen = lastSeen;
        }
    }

    public static synchronized void start() {
        if (running) return;
        running = true;
        worker = new Thread(SyncManager::loop, "fxksync-net");
        worker.setDaemon(true);
        worker.start();
    }

    public static synchronized void stop() {
        running = false;
        Thread t = worker;
        if (t != null) {
            t.interrupt();
            try {
                // Do not hold up game shutdown: the worker is a daemon thread and also
                // clears its retained message from the finally block when it gets a chance.
                t.join(300L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        worker = null;
    }

    public static boolean isFxkVisualLoaded() {
        return FXK_LOADED;
    }

    private static void loop() {
        MqttClient mqtt = null;
        String sessionServerKey = null;
        String ownTopic = null;
        String ownUuid = null;
        String ownName = null;
        int brokerOffset = 0;
        long nextPublishAt = 0L;
        long nextConnectAt = 0L;
        try {
            while (running) {
                try {
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client == null || client.player == null || client.world == null || client.player.getGameProfile() == null) {
                        if (mqtt != null) {
                            endSession(mqtt, ownTopic);
                            mqtt = null;
                        }
                        sessionServerKey = null;
                        ownTopic = null;
                        PROFILES.clear();
                        sleepQuietly(400L);
                        continue;
                    }

                    String serverKey = currentServerKey(client);
                    String uuid = normalizeUuid(client.player.getUuidAsString());
                    String name = client.player.getGameProfile().getName();
                    if (serverKey == null || uuid == null || name == null || name.isEmpty()) {
                        if (mqtt != null) {
                            endSession(mqtt, ownTopic);
                            mqtt = null;
                        }
                        sessionServerKey = null;
                        ownTopic = null;
                        PROFILES.clear();
                        sleepQuietly(400L);
                        continue;
                    }

                    if (mqtt != null && (!mqtt.isOpen() || !serverKey.equals(sessionServerKey)
                            || !uuid.equals(ownUuid) || !name.equals(ownName))) {
                        endSession(mqtt, ownTopic);
                        mqtt = null;
                        sessionServerKey = null;
                        ownTopic = null;
                        PROFILES.clear();
                    }

                    long now = System.currentTimeMillis();
                    if (mqtt == null) {
                        if (now < nextConnectAt) {
                            prune(now);
                            sleepQuietly(LOOP_DELAY_MS);
                            continue;
                        }
                        SyncConfig cfg = SyncConfig.get();
                        String prefix = "fxksync/v1/" + topicHash(serverKey) + "/";
                        boolean connected = false;
                        for (int attempt = 0; attempt < cfg.brokers.size() && running; attempt++) {
                            int idx = (brokerOffset + attempt) % cfg.brokers.size();
                            String broker = cfg.brokers.get(idx);
                            final String expectedPrefix = prefix;
                            MqttClient.MessageListener listener = (topic, payload, retained) ->
                                    handleMessage(expectedPrefix, topic, payload, retained);
                            try {
                                MqttClient c = MqttClient.connect(URI.create(broker), "fxk" + randomClientId(), listener, 8000L);
                                try {
                                    c.subscribe(prefix + "+");
                                } catch (Throwable t) {
                                    c.abort();
                                    throw t;
                                }
                                mqtt = c;
                                brokerOffset = idx;
                                sessionServerKey = serverKey;
                                ownUuid = uuid;
                                ownName = name;
                                ownTopic = prefix + uuid;
                                nextPublishAt = 0L;
                                connected = true;
                                FxkSyncClient.LOGGER.info("[fxksync] connected to {} ({})", broker, serverKey);
                                break;
                            } catch (Throwable t) {
                                FxkSyncClient.LOGGER.warn("[fxksync] broker {} unavailable: {}", broker, t.toString());
                                nextConnectAt = System.currentTimeMillis() + 4000L;
                            }
                        }
                        if (!connected) {
                            nextConnectAt = System.currentTimeMillis() + 6000L;
                            prune(now);
                            sleepQuietly(LOOP_DELAY_MS);
                            continue;
                        }
                    }

                    now = System.currentTimeMillis();
                    if (now >= nextPublishAt && mqtt != null && ownTopic != null) {
                        try {
                            String json = buildOwnJson(client, uuid, name);
                            if (json != null) {
                                mqtt.publish(ownTopic, json.getBytes(StandardCharsets.UTF_8), true);
                            }
                        } catch (Throwable t) {
                            try {
                                mqtt.abort();
                            } catch (Throwable ignored) {
                            }
                            mqtt = null;
                            sessionServerKey = null;
                            ownTopic = null;
                            PROFILES.clear();
                            nextConnectAt = System.currentTimeMillis() + 3000L;
                            sleepQuietly(LOOP_DELAY_MS);
                            continue;
                        }
                        nextPublishAt = now + SyncConfig.get().heartbeatSeconds * 1000L;
                    }

                    prune(now);
                    sleepQuietly(LOOP_DELAY_MS);
                } catch (Throwable t) {
                    sleepQuietly(1000L);
                }
            }
        } finally {
            if (mqtt != null) {
                endSession(mqtt, ownTopic);
            }
            PROFILES.clear();
        }
    }

    private static String buildOwnJson(MinecraftClient client, String uuid, String name) {
        if (FXK_LOADED) {
            try {
                String json = com.fxk.sync.fxk.FxkBridge.buildOwnProfileJson(client, uuid, name);
                if (json != null) return json;
            } catch (Throwable ignored) {
            }
        }
        JsonObject root = new JsonObject();
        root.addProperty("v", 1);
        root.addProperty("uuid", uuid);
        root.addProperty("name", name);
        root.addProperty("ts", System.currentTimeMillis());
        return root.toString();
    }

    private static void endSession(MqttClient mqtt, String ownTopic) {
        try {
            if (ownTopic != null) {
                mqtt.publish(ownTopic, new byte[0], true);
            }
        } catch (Throwable ignored) {
        }
        try {
            mqtt.disconnect();
        } catch (Throwable ignored) {
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ignored) {
            Thread.interrupted();
        }
    }

    private static String randomClientId() {
        return Long.toHexString(ThreadLocalRandom.current().nextLong());
    }

    private static void handleMessage(String prefix, String topic, byte[] payload, boolean retained) {
        try {
            if (topic == null || !topic.startsWith(prefix)) return;
            String rest = topic.substring(prefix.length());
            int slash = rest.indexOf('/');
            String uuidPart = normalizeUuid(slash >= 0 ? rest.substring(0, slash) : rest);
            if (uuidPart == null) return;
            String raw = payload == null ? "" : new String(payload, StandardCharsets.UTF_8).trim();
            if (raw.isEmpty()) {
                PROFILES.remove(uuidPart);
                return;
            }
            if (raw.length() > 4096) return;
            if (!PROFILES.containsKey(uuidPart) && PROFILES.size() >= 256) return;
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonObject()) return;
            JsonObject root = parsed.getAsJsonObject();
            JsonElement uuidEl = root.get("uuid");
            if (uuidEl == null || !uuidEl.isJsonPrimitive()) return;
            if (!uuidPart.equals(normalizeUuid(uuidEl.getAsString()))) return;
            JsonElement nameEl = root.get("name");
            if (nameEl == null || !nameEl.isJsonPrimitive()) return;
            String name = nameEl.getAsString();
            if (name.isEmpty() || name.length() > 32) return;
            long now = System.currentTimeMillis();
            if (retained) {
                long ttlMs = SyncConfig.get().ttlSeconds * 1000L;
                long ts = readLong(root.get("ts"), 0L);
                if (ts > 0L && (now - ts > ttlMs || ts - now > 10L * 60L * 1000L)) return;
            }
            PROFILES.put(uuidPart, new RosterEntry(uuidPart, name, raw, now));
        } catch (Throwable ignored) {
        }
    }

    private static long readLong(JsonElement element, long fallback) {
        try {
            if (element != null && element.isJsonPrimitive()) return element.getAsLong();
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static void prune(long now) {
        long ttlMs = SyncConfig.get().ttlSeconds * 1000L;
        PROFILES.entrySet().removeIf(entry -> !isFresh(entry.getValue(), now, ttlMs));
    }

    private static boolean isFresh(RosterEntry entry, long now, long ttlMs) {
        return entry != null && now - entry.lastSeen <= ttlMs;
    }

    public static RosterEntry findEntryForName(String name) {
        if (name == null) return null;
        long now = System.currentTimeMillis();
        long ttlMs = SyncConfig.get().ttlSeconds * 1000L;
        UUID uuid = null;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null) {
            if (client.player != null && client.player.getGameProfile() != null
                    && name.equals(client.player.getGameProfile().getName())) {
                uuid = client.player.getUuid();
            } else if (client.getNetworkHandler() != null) {
                try {
                    PlayerListEntry listEntry = client.getNetworkHandler().getPlayerListEntry(name);
                    if (listEntry != null && listEntry.getProfile() != null) {
                        uuid = listEntry.getProfile().getId();
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        if (uuid != null) {
            String key = normalizeUuid(uuid.toString());
            if (key != null) {
                RosterEntry entry = PROFILES.get(key);
                if (entry != null && isFresh(entry, now, ttlMs)) return entry;
            }
        }
        for (RosterEntry entry : PROFILES.values()) {
            if (entry.name.equalsIgnoreCase(name) && isFresh(entry, now, ttlMs)) return entry;
        }
        return null;
    }

    public static boolean isTracked(UUID uuid, String name) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.player != null && client.player.getGameProfile() != null
                && name != null && name.equals(client.player.getGameProfile().getName())) {
            return true;
        }
        long now = System.currentTimeMillis();
        long ttlMs = SyncConfig.get().ttlSeconds * 1000L;
        if (uuid != null) {
            String key = normalizeUuid(uuid.toString());
            if (key != null) {
                RosterEntry entry = PROFILES.get(key);
                if (entry != null && isFresh(entry, now, ttlMs)) return true;
            }
        }
        if (name != null) {
            for (RosterEntry entry : PROFILES.values()) {
                if (entry.name.equalsIgnoreCase(name) && isFresh(entry, now, ttlMs)) return true;
            }
        }
        return false;
    }

    /**
     * Stable identifier of the server the player is currently on. Returns null in singleplayer
     * or when no address can be determined.
     */
    public static String currentServerKey(MinecraftClient client) {
        if (client == null) return null;
        String raw = null;
        try {
            ServerInfo info = client.getCurrentServerEntry();
            if (info != null && info.address != null && !info.address.trim().isEmpty()) {
                raw = info.address;
            }
        } catch (Throwable ignored) {
        }
        if (raw == null) {
            try {
                if (client.getServer() != null) return null;
                ClientPlayNetworkHandler handler = client.getNetworkHandler();
                if (handler != null && handler.getConnection() != null) {
                    SocketAddress address = handler.getConnection().getAddress();
                    if (address instanceof InetSocketAddress inet && inet.getHostString() != null
                            && !inet.getHostString().isEmpty()) {
                        raw = inet.getHostString() + ":" + inet.getPort();
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (raw == null) return null;
        raw = raw.trim().toLowerCase(Locale.ROOT);
        if (raw.endsWith(":25565")) raw = raw.substring(0, raw.length() - 6);
        if (raw.endsWith(".")) raw = raw.substring(0, raw.length() - 1);
        return raw.isEmpty() ? "local" : raw;
    }

    public static String topicHash(String serverKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(("fxksync/v1|" + serverKey).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(24);
            for (int i = 0; i < 12; i++) {
                sb.append(Character.forDigit((hash[i] >> 4) & 0xF, 16));
                sb.append(Character.forDigit(hash[i] & 0xF, 16));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "fallback" + Integer.toHexString(serverKey.hashCode());
        }
    }

    public static String normalizeUuid(String value) {
        if (value == null) return null;
        StringBuilder sb = new StringBuilder(32);
        for (int i = 0; i < value.length(); i++) {
            char c = Character.toLowerCase(value.charAt(i));
            if (c == '-') continue;
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!hex || sb.length() >= 32) return null;
            sb.append(c);
        }
        return sb.length() == 32 ? sb.toString() : null;
    }
}

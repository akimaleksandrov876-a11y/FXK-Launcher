package com.fxk.sync.fxk;

import com.fxk.clickgui.CosmeticsModule;
import com.fxk.clickgui.PlayerAnimationModule;
import com.fxk.sync.SyncConfig;
import com.fxk.sync.SyncManager;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Adapter between the networking core and FXKVisual internals. Every method here is only called
 * when FXKVisual is loaded.
 */
public final class FxkBridge {
    private static final ConcurrentHashMap<String, Cached> CACHE = new ConcurrentHashMap<>();

    private record Cached(String rawJson, RemoteProfile profile) {
    }

    private FxkBridge() {
    }

    public static String buildOwnProfileJson(MinecraftClient client, String uuidKey, String name) {
        JsonObject root = new JsonObject();
        root.addProperty("v", 1);
        root.addProperty("uuid", uuidKey);
        root.addProperty("name", name);
        root.addProperty("ts", System.currentTimeMillis());

        JsonObject cos = new JsonObject();
        cos.addProperty("on", CosmeticsModule.enabled());
        cos.addProperty("wing", RemoteProfile.wingCodeFromDisplay(CosmeticsModule.wingMode()));
        cos.addProperty("head", RemoteProfile.headCodeFromDisplay(CosmeticsModule.headMode()));
        cos.addProperty("cape", CosmeticsModule.capeEnabled());
        cos.addProperty("capeTex", normalizeCapeTexture(CosmeticsModule.capeTexture()));
        cos.addProperty("capePhysics", CosmeticsModule.capePhysics());
        cos.addProperty("animWings", CosmeticsModule.animatedWings());
        cos.addProperty("wingScale", round3(CosmeticsModule.wingScale()));
        cos.addProperty("flapSpeed", round3(CosmeticsModule.flapSpeed()));
        cos.addProperty("flapAmount", round3(CosmeticsModule.flapAmount()));
        root.add("cos", cos);

        JsonObject anim = new JsonObject();
        anim.addProperty("on", PlayerAnimationModule.enabled());
        anim.addProperty("mode", RemoteProfile.modeToCode(PlayerAnimationModule.mode()));
        anim.addProperty("speed", round3(PlayerAnimationModule.speed()));
        root.add("anim", anim);

        return root.toString();
    }

    private static String normalizeCapeTexture(String value) {
        if ("logo".equals(value) || "anime2".equals(value) || "anime1".equals(value)) return value;
        return "anime1";
    }

    private static double round3(double value) {
        if (!Double.isFinite(value)) return 0.0;
        return Math.round(value * 1000.0) / 1000.0;
    }

    public static RemoteProfile resolveRemote(PlayerEntityRenderState state) {
        if (state == null) return null;
        SyncConfig config = SyncConfig.get();
        if (!config.enabled) return null;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.world == null) return null;
        if (state.id == client.player.getId()) return null;
        SyncManager.RosterEntry entry = SyncManager.findEntryForName(state.name);
        if (entry == null) return null;

        Cached cached = CACHE.get(entry.uuid);
        if (cached != null && cached.rawJson.equals(entry.rawJson)) {
            return cached.profile;
        }
        RemoteProfile profile = parse(entry, config);
        if (profile == null) return null;
        if (CACHE.size() > 512) CACHE.clear();
        CACHE.put(entry.uuid, new Cached(entry.rawJson, profile));
        return profile;
    }

    private static RemoteProfile parse(SyncManager.RosterEntry entry, SyncConfig config) {
        try {
            JsonObject root = JsonParser.parseString(entry.rawJson).getAsJsonObject();
            return RemoteProfile.parse(root, entry.uuid, entry.name, config.syncCosmetics, config.syncAnimations);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean canAnimateRemote(PlayerEntityRenderState state, RemoteProfile profile) {
        if (state == null || profile == null || !profile.animEnabled) return false;
        if (!PlayerAnimationModule.enabled()) return false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.world == null || client.currentScreen != null) {
            return false;
        }
        return !state.spectator && !state.isGliding && !state.isSwimming && !state.hasVehicle
                && state.sleepingDirection == null && state.deathTime <= 0.0f;
    }
}

package com.fxk.sync.fxk;

import com.fxk.clickgui.PlayerAnimationModule;
import com.fxk.clickgui.cosmetics.config.CosmeticsConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;

/**
 * Snapshot of another FXK user's cosmetics and animation settings. Only loaded when FXKVisual
 * is installed.
 */
public final class RemoteProfile {
    public final String uuid;
    public final String name;
    public final CosmeticsConfig cosmetics;
    public final boolean animEnabled;
    public final String animMode;
    public final double animSpeed;

    private RemoteProfile(String uuid, String name, CosmeticsConfig cosmetics,
                          boolean animEnabled, String animMode, double animSpeed) {
        this.uuid = uuid;
        this.name = name;
        this.cosmetics = cosmetics;
        this.animEnabled = animEnabled;
        this.animMode = animMode;
        this.animSpeed = animSpeed;
    }

    public static RemoteProfile parse(JsonObject root, String uuid, String name,
                                      boolean syncCosmetics, boolean syncAnimations) {
        if (root == null || uuid == null || name == null || name.isEmpty()) return null;

        CosmeticsConfig config = new CosmeticsConfig();
        config.enabled = false;
        config.wingMode = "none";
        config.headMode = "none";
        config.cape = false;
        config.capeTexture = "anime1";
        config.capePhysics = false;
        config.animatedWings = false;
        config.showOnAllPlayers = true;

        if (syncCosmetics) {
            JsonObject cos = object(root, "cos");
            if (cos != null) {
                config.enabled = bool(cos, "on", false);
                config.wingMode = string(cos, "wing", 24, "none");
                config.headMode = string(cos, "head", 24, "none");
                config.cape = bool(cos, "cape", true);
                config.capeTexture = string(cos, "capeTex", 12, "anime1");
                config.capePhysics = bool(cos, "capePhysics", true);
                config.animatedWings = bool(cos, "animWings", true);
                config.wingScale = clamp(number(cos, "wingScale", 1.0f), 0.5f, 2.0f, 1.0f);
                config.flapSpeed = clamp(number(cos, "flapSpeed", 0.22f), 0.05f, 0.8f, 0.22f);
                config.flapAmount = clamp(number(cos, "flapAmount", 0.28f), 0.0f, 0.8f, 0.28f);
                config.validate();
                // validate() only clamps too-small values, so enforce upper bounds as well.
                config.wingScale = clamp(config.wingScale, 0.5f, 2.0f, 1.0f);
                config.flapSpeed = clamp(config.flapSpeed, 0.05f, 0.8f, 0.22f);
                config.flapAmount = clamp(config.flapAmount, 0.0f, 0.8f, 0.28f);
                config.showOnAllPlayers = true;
            }
        }

        boolean animEnabled = false;
        String animMode = PlayerAnimationModule.DANCE;
        double animSpeed = 1.0;
        if (syncAnimations) {
            JsonObject anim = object(root, "anim");
            if (anim != null) {
                animEnabled = bool(anim, "on", false);
                animMode = modeFromCode(string(anim, "mode", 16, "dance"));
                animSpeed = clamp(numberDouble(anim, "speed", 1.0), 0.4, 2.0, 1.0);
            }
        }

        return new RemoteProfile(uuid, name, config, animEnabled, animMode, animSpeed);
    }

    public static String modeFromCode(String code) {
        if (code == null) return PlayerAnimationModule.DANCE;
        return switch (code.toLowerCase(Locale.ROOT)) {
            case "sit" -> PlayerAnimationModule.SIT;
            case "lie" -> PlayerAnimationModule.LIE;
            case "somersault" -> PlayerAnimationModule.SOMERSAULT;
            default -> PlayerAnimationModule.DANCE;
        };
    }

    public static String modeToCode(String mode) {
        if (PlayerAnimationModule.SIT.equals(mode)) return "sit";
        if (PlayerAnimationModule.LIE.equals(mode)) return "lie";
        if (PlayerAnimationModule.SOMERSAULT.equals(mode)) return "somersault";
        return "dance";
    }

    public static String wingCodeFromDisplay(String display) {
        if (display == null) return "none";
        return switch (display) {
            case "Black" -> "black";
            case "Demon 3D" -> "demon";
            case "Angel 3D" -> "angel";
            case "Crystal" -> "crystal";
            case "Fairy" -> "fairy";
            case "Angel Pack" -> "pack_angel";
            case "Demon Pack" -> "pack_demon";
            case "Butterfly" -> "butterfly";
            case "Phoenix" -> "phoenix";
            case "Ghoul" -> "ghoul";
            case "Dragon" -> "dragon";
            default -> "none";
        };
    }

    public static String headCodeFromDisplay(String display) {
        if (display == null) return "none";
        return switch (display) {
            case "Classic Hat" -> "classic";
            case "Demon Horns" -> "demon_horns";
            case "Bunny Ears" -> "bunny_ears";
            case "Santa Hat" -> "santa_hat";
            case "Pumpkin Wizard" -> "pumpkin_wizard";
            case "Spider" -> "spider";
            case "Undertaker" -> "undertaker";
            case "PePe" -> "pepe";
            case "Happy" -> "happy";
            default -> "none";
        };
    }

    private static JsonObject object(JsonObject root, String key) {
        JsonElement element = root.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static String string(JsonObject root, String key, int maxLength, String fallback) {
        try {
            JsonElement element = root.get(key);
            if (element == null || !element.isJsonPrimitive()) return fallback;
            String value = element.getAsString();
            if (value == null) return fallback;
            if (value.length() > maxLength) value = value.substring(0, maxLength);
            return value;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static boolean bool(JsonObject root, String key, boolean fallback) {
        try {
            JsonElement element = root.get(key);
            if (element == null || !element.isJsonPrimitive()) return fallback;
            return element.getAsBoolean();
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static float number(JsonObject root, String key, float fallback) {
        try {
            JsonElement element = root.get(key);
            if (element == null || !element.isJsonPrimitive()) return fallback;
            float value = element.getAsFloat();
            return Float.isFinite(value) ? value : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static double numberDouble(JsonObject root, String key, double fallback) {
        try {
            JsonElement element = root.get(key);
            if (element == null || !element.isJsonPrimitive()) return fallback;
            double value = element.getAsDouble();
            return Double.isFinite(value) ? value : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static double clamp(double value, double min, double max, double fallback) {
        if (!Double.isFinite(value)) return fallback;
        return Math.max(min, Math.min(max, value));
    }

    private static float clamp(float value, float min, float max, float fallback) {
        if (!Float.isFinite(value)) return fallback;
        return Math.max(min, Math.min(max, value));
    }
}

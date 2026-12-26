package com.fxk.skins;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;

import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Texture helpers and runtime registry for user-drawn skins from the FXK pixel studio.
 * Custom skins are stored as 16x16 PNG files in config/fxkskins/custom/&lt;name&gt;.png
 * and registered dynamically as fxkskins:custom/&lt;name&gt;.
 */
public final class SkinTextures {
    public static final String MOD_ID = "fxkskins";

    /** Names of custom skins that are known on disk (even if texture got dropped by a resource reload). */
    private static final Set<String> CUSTOM = ConcurrentHashMap.newKeySet();
    private static final Set<String> CUSTOM_ON_DISK = ConcurrentHashMap.newKeySet();

    private SkinTextures() {
    }

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    /** Identifier of a bundled texture inside the mod jar, e.g. textures/item/sword_blood.png */
    public static Identifier tex(String relativePng) {
        return id("textures/" + relativePng + ".png");
    }

    public static Identifier customId(String name) {
        return id("custom/" + name);
    }

    public static Path customDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("fxkskins").resolve("custom");
    }

    public static Path customFile(String name) {
        return customDir().resolve(name + ".png");
    }

    public static boolean hasCustom(String name) {
        return name != null && CUSTOM.contains(name);
    }

    public static boolean existsOnDisk(String name) {
        return name != null && CUSTOM_ON_DISK.contains(name) && Files.isRegularFile(customFile(name));
    }

    /** Sanitizes a user supplied name into a valid [a-z0-9_] identifier (max 24 chars). */
    public static String sanitizeName(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length() && sb.length() < 24; i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_') {
                sb.append(c);
            } else if (c == ' ' || c == '-' || c == '.') {
                sb.append('_');
            }
        }
        return sb.toString();
    }

    public static void loadAllCustom() {
        CUSTOM_ON_DISK.clear();
        try {
            Path dir = customDir();
            Files.createDirectories(dir);
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.png")) {
                for (Path p : ds) {
                    String fileName = p.getFileName().toString();
                    String name = fileName.substring(0, fileName.length() - 4).toLowerCase(Locale.ROOT);
                    if (!sanitizeName(name).equals(name) || name.isEmpty()) continue;
                    CUSTOM_ON_DISK.add(name);
                    register(name, p);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Re-registers a custom texture if it was dropped (e.g. after F3+T resource reload). */
    public static void ensureRegistered() {
        if (CUSTOM_ON_DISK.isEmpty()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return;
        TextureManager tm = client.getTextureManager();
        if (tm == null) return;
        for (String name : new ArrayList<>(CUSTOM_ON_DISK)) {
            AbstractTexture current = tm.getTexture(customId(name));
            if (current instanceof NativeImageBackedTexture) continue;
            Path file = customFile(name);
            if (Files.isRegularFile(file)) {
                register(name, file);
            }
        }
    }

    private static void register(String name, Path file) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return;
        TextureManager tm = client.getTextureManager();
        if (tm == null) return;
        NativeImage image = null;
        try {
            image = NativeImage.read(Files.readAllBytes(file));
            if (image.getWidth() != 16 || image.getHeight() != 16) {
                image.close();
                return;
            }
            NativeImageBackedTexture tex = new NativeImageBackedTexture(image);
            try {
                tex.setFilter(false, false);
            } catch (Throwable ignored) {
            }
            tm.registerTexture(customId(name), tex);
            CUSTOM.add(name);
        } catch (Throwable t) {
            if (image != null) {
                try {
                    image.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /**
     * Saves a 16x16 ARGB pixel buffer (row-major, top-left origin) as a custom skin,
     * registers it as a texture and returns the sanitized name (or null on failure).
     */
    public static String saveCustom(String rawName, int[] argbPixels) {
        String name = sanitizeName(rawName);
        if (name.isEmpty()) name = "my_skin";
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return null;
        NativeImage image = null;
        try {
            Path dir = customDir();
            Files.createDirectories(dir);
            Path file = dir.resolve(name + ".png");
            image = new NativeImage(16, 16, true);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int argb = argbPixels != null && y * 16 + x < argbPixels.length ? argbPixels[y * 16 + x] : 0;
                    image.setColorArgb(x, y, argb);
                }
            }
            image.writeTo(file);
            CUSTOM_ON_DISK.add(name);
            register(name, file);
            return name;
        } catch (Throwable t) {
            return null;
        } finally {
            if (image != null) {
                try {
                    image.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** Loads an existing custom skin into a 16x16 ARGB pixel buffer, or null if not present. */
    public static int[] loadPixels(String rawname) {
        String name = sanitizeName(rawname);
        if (name.isEmpty()) return null;
        Path file = customFile(name);
        if (!Files.isRegularFile(file)) return null;
        try {
            try (NativeImage image = NativeImage.read(Files.readAllBytes(file))) {
                if (image.getWidth() != 16 || image.getHeight() != 16) return null;
                int[] out = new int[256];
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        out[y * 16 + x] = image.getColorArgb(x, y);
                    }
                }
                return out;
            }
        } catch (Throwable t) {
            return null;
        }
    }

    public static List<String> knownCustomOnDisk() {
        return new ArrayList<>(CUSTOM_ON_DISK);
    }

    public static boolean isKnownTexture(Identifier id) {
        return id != null;
    }
}

package com.fxk.skins;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON configuration stored in config/fxkskins.json.
 * Holds the active preset per category and a few global switches.
 */
public final class SkinsConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile SkinsConfig instance;
    private static volatile boolean loaded;

    public int version = 2;
    public Map<String, String> active = new LinkedHashMap<>();
    public Map<String, String> overrides = new LinkedHashMap<>();
    public List<String> favorites = new ArrayList<>();
    public String lastCategory = "talismans";
    public String theme = "theme_fxk";
    public boolean optimizerAutoApply = true;
    public List<String> customNames = new ArrayList<>();

    public static boolean isLoaded() {
        return loaded && instance != null;
    }

    public static SkinsConfig get() {
        SkinsConfig c = instance;
        if (c == null) {
            c = new SkinsConfig();
            c.applyDefaults();
            instance = c;
        }
        return c;
    }

    public static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("fxkskins.json");
    }

    public static synchronized void load() {
        SkinsConfig c = new SkinsConfig();
        c.applyDefaults();
        Path path = configPath();
        if (Files.isRegularFile(path)) {
            try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                SkinsConfig parsed = GSON.fromJson(r, SkinsConfig.class);
                if (parsed != null) {
                    if (parsed.active != null) c.active = new LinkedHashMap<>(parsed.active);
                    if (parsed.theme != null) c.theme = parsed.theme;
                    c.optimizerAutoApply = parsed.optimizerAutoApply;
                    if (parsed.customNames != null) c.customNames = new ArrayList<>(parsed.customNames);
                    if (parsed.overrides != null) c.overrides = new LinkedHashMap<>(parsed.overrides);
                    if (parsed.favorites != null) c.favorites = new ArrayList<>(parsed.favorites);
                    if (parsed.lastCategory != null && SkinsRegistry.category(parsed.lastCategory) != null)
                        c.lastCategory = parsed.lastCategory;
                }
            } catch (Throwable ignored) {
                // Corrupted config: fall back to defaults.
            }
        }
        instance = c;
        loaded = true;
    }

    private void applyDefaults() {
        active = new LinkedHashMap<>();
        for (SkinsRegistry.Category cat : SkinsRegistry.CATEGORIES) {
            active.put(cat.id, "none");
        }
        active.put("talismans", "auto");
        theme = "theme_fxk";
        optimizerAutoApply = true;
        customNames = new ArrayList<>();
    }

    public static synchronized void save() {
        SkinsConfig c = instance;
        if (c == null) return;
        try {
            Path path = configPath();
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            Path temp = path.resolveSibling("fxkskins.json.tmp");
            try (Writer w = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(c, w);
            }
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException e) {
            org.slf4j.LoggerFactory.getLogger("fxkskins").warn("Cannot save FXK Skins", e);
        }
    }

    public String active(String category) {
        String v = active.get(category);
        return v == null ? "none" : v;
    }

    public void setActive(String category, String presetId) {
        if (presetId == null) presetId = "none";
        active.put(category, presetId);
    }

    /** Per-item overrides precede category presets, including explicit 'none'. */
    public String resolve(String category, String vanillaItem) {
        if (!overrides.isEmpty()) {
            String choice = overrides.get(category + "/" + vanillaItem);
            if (choice != null) return choice;
        }
        return active(category);
    }

    public void rememberCustom(String name) {
        if (name == null || name.isEmpty()) return;
        if (!customNames.contains(name)) {
            customNames.add(name);
            if (customNames.size() > 64) customNames.remove(0);
        }
    }
}

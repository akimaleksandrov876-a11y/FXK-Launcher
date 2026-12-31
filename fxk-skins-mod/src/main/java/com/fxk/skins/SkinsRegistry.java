package com.fxk.skins;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * All built-in categories, presets and full theme presets.
 */
public final class SkinsRegistry {
    public enum Type {
        TALISMAN, ARMOR, SWORD, WEAPON, ITEMS, SKY, GRASS, FIRE, HUD, OPTIMIZER
    }

    public static final class Option {
        public final String id;
        public final String display;
        public final String tex;
        public final String style;
        public final int color;
        public final int color2;
        public final int color3;
        public final boolean watermark;
        public final boolean coords;
        public final boolean fps;

        private Option(String id, String display, String tex, String style, int color, int color2, int color3,
                       boolean watermark, boolean coords, boolean fps) {
            this.id = id;
            this.display = display;
            this.tex = tex;
            this.style = style;
            this.color = color;
            this.color2 = color2;
            this.color3 = color3;
            this.watermark = watermark;
            this.coords = coords;
            this.fps = fps;
        }

        static Option off() {
            return new Option("none", "Выкл", null, null, 0, 0, 0, false, false, false);
        }

        static Option plain(String id, String display) {
            return new Option(id, display, null, null, 0, 0, 0, false, false, false);
        }

        static Option tex(String id, String display, String tex) {
            return new Option(id, display, tex, null, 0, 0, 0, false, false, false);
        }

        static Option style(String id, String display, String style) {
            return new Option(id, display, null, style, 0, 0, 0, false, false, false);
        }

        static Option tint(String id, String display, int color) {
            return new Option(id, display, null, null, color, 0, 0, false, false, false);
        }

        static Option sky(String id, String display, String style, int skyColor, int fogColor, int cloudColor) {
            return new Option(id, display, null, style, skyColor, fogColor, cloudColor, false, false, false);
        }

        static Option color(String id, String display, int color) {
            return new Option(id, display, null, null, color, 0, 0, false, false, false);
        }

        static Option hud(String id, String display, String style, int color, boolean watermark, boolean coords, boolean fps) {
            return new Option(id, display, null, style, color, 0, 0, watermark, coords, fps);
        }
    }

    public static final class Category {
        public final String id;
        public final String display;
        public final Type type;
        public final List<Option> options;

        Category(String id, String display, Type type, List<Option> options) {
            this.id = id;
            this.display = display;
            this.type = type;
            this.options = options;
        }
    }

    public static final class Theme {
        public final String id;
        public final String display;
        public final Map<String, String> active;

        Theme(String id, String display, Map<String, String> active) {
            this.id = id;
            this.display = display;
            this.active = active;
        }

        public void apply(SkinsConfig cfg) {
            cfg.overrides.clear();
            for (Map.Entry<String, String> e : active.entrySet()) {
                cfg.setActive(e.getKey(), e.getValue());
            }
            cfg.theme = id;
        }
    }

    // ---------------------------------------------------------------------
    // Talisman name matching (FunTime-style custom names, RU + EN keywords)
    // ---------------------------------------------------------------------
    public static final String[] TALISMAN_ORDER = {
            "krushitel", "karatel", "razdor", "tiran", "yarost", "vihr", "mrak", "demon"
    };

    private static final Map<String, String[]> TALISMAN_KEYWORDS = new LinkedHashMap<>();

    static {
        TALISMAN_KEYWORDS.put("krushitel", new String[]{"крушител", "krushitel", "crusher", "destroyer"});
        TALISMAN_KEYWORDS.put("karatel", new String[]{"карател", "karatel", "punisher"});
        TALISMAN_KEYWORDS.put("razdor", new String[]{"раздор", "razdor", "strife", "discord"});
        TALISMAN_KEYWORDS.put("tiran", new String[]{"тиран", "tiran", "tyrant"});
        TALISMAN_KEYWORDS.put("yarost", new String[]{"ярост", "yarost", "fury", "rage"});
        TALISMAN_KEYWORDS.put("vihr", new String[]{"вихр", "vihr", "vortex", "whirl", "tornado"});
        TALISMAN_KEYWORDS.put("mrak", new String[]{"мрак", "mrak", "eclipse", "shadow", "darkness"});
        TALISMAN_KEYWORDS.put("demon", new String[]{"демон", "demon", "devil"});
    }

    private static boolean hasWord(String lower, String word) {
        int from = 0;
        while (true) {
            int i = lower.indexOf(word, from);
            if (i < 0) return false;
            int end = i + word.length();
            boolean leftOk = i == 0 || !Character.isLetterOrDigit(lower.charAt(i - 1));
            boolean rightOk = end >= lower.length() || !Character.isLetterOrDigit(lower.charAt(end));
            if (leftOk && rightOk) return true;
            from = i + 1;
        }
    }

    private static boolean containsKeyword(String lower, String kw) {
        boolean cyrillic = false;
        for (int i = 0; i < kw.length(); i++) {
            if (kw.charAt(i) >= 0x0400) {
                cyrillic = true;
                break;
            }
        }
        if (cyrillic) return lower.contains(kw);
        return hasWord(lower, kw);
    }

    /** Returns one of TALISMAN_ORDER or null. */
    public static String talismanKey(String lowerName) {
        if (lowerName == null || lowerName.isEmpty()) return null;
        for (Map.Entry<String, String[]> e : TALISMAN_KEYWORDS.entrySet()) {
            for (String kw : e.getValue()) {
                if (containsKeyword(lowerName, kw)) return e.getKey();
            }
        }
        return null;
    }

    public static boolean looksLikeTalisman(String lowerName) {
        if (lowerName == null || lowerName.isEmpty()) return false;
        if (lowerName.contains("талисман") || lowerName.contains("talisman")
                || lowerName.contains("амулет") || lowerName.contains("amulet")) {
            return true;
        }
        return talismanKey(lowerName) != null;
    }

    // ---------------------------------------------------------------------
    // Categories
    // ---------------------------------------------------------------------
    public static final List<Category> CATEGORIES;
    private static final Map<String, Category> BY_ID = new LinkedHashMap<>();

    private static Category cat(String id, String display, Type type, Option... options) {
        Category c = new Category(id, display, type, Arrays.asList(options));
        BY_ID.put(id, c);
        return c;
    }

    static {
        List<Category> cats = new ArrayList<>();

        cats.add(cat("talismans", "Талисманы", Type.TALISMAN,
                Option.off(),
                Option.plain("auto", "Авто (по названию)"),
                Option.tex("talisman_krushitel", "Крушитель", "talisman_krushitel"),
                Option.tex("talisman_karatel", "Каратель", "talisman_karatel"),
                Option.tex("talisman_razdor", "Раздор", "talisman_razdor"),
                Option.tex("talisman_tiran", "Тиран", "talisman_tiran"),
                Option.tex("talisman_yarost", "Ярость", "talisman_yarost"),
                Option.tex("talisman_vihr", "Вихрь", "talisman_vihr"),
                Option.tex("talisman_mrak", "Мрак", "talisman_mrak"),
                Option.tex("talisman_demon", "Демон", "talisman_demon")));

        cats.add(cat("armor", "Броня", Type.ARMOR,
                Option.off(),
                Option.tex("armor_ruby", "Рубиновая", "ruby"),
                Option.tex("armor_frost", "Ледяная", "frost"),
                Option.tex("armor_gold", "Золотая", "gold"),
                Option.tex("armor_emerald", "Изумрудная", "emerald"),
                Option.tex("armor_void", "Пустотная", "void"),
                Option.tex("armor_neon", "Неоновая", "neon"),
                Option.tex("armor_blood", "Кровавая", "blood")));

        cats.add(cat("swords", "Мечи", Type.SWORD,
                Option.off(),
                Option.tex("sword_blood", "Кровавый клинок", "sword_blood"),
                Option.tex("sword_frost", "Ледяной клинок", "sword_frost"),
                Option.tex("sword_neon", "Неоновый клинок", "sword_neon"),
                Option.tex("sword_gold", "Золотой клинок", "sword_gold"),
                Option.tex("sword_void", "Пустотный клинок", "sword_void")));

        cats.add(cat("weapons", "Оружие", Type.WEAPON,
                Option.off(),
                Option.style("weapon_nether", "Адское оружие", "nether"),
                Option.style("weapon_frost", "Ледяное оружие", "frost"),
                Option.style("weapon_neon", "Неоновое оружие", "neon"),
                Option.style("weapon_gold", "Золотое оружие", "gold")));

        cats.add(cat("items", "Предметы", Type.ITEMS,
                Option.off(),
                Option.style("items_art_food", "Арт: еда и ягоды", "art_food"),
                Option.style("items_art_debris", "Арт: обломки и ресурсы", "art_debris"),
                Option.tint("items_gold", "Золотая тема (все предметы)", 0xFFFFDF8A),
                Option.tint("items_frost", "Ледяная тема (все предметы)", 0xFF9FE8FF),
                Option.tint("items_blood", "Кровавая тема (все предметы)", 0xFFFF6B6B),
                Option.tint("items_void", "Пустотная тема (все предметы)", 0xFFA070FF),
                Option.tint("items_neon", "Неоновая тема (все предметы)", 0xFF7BFFEA),
                Option.tint("items_emerald", "Изумрудная тема (все предметы)", 0xFF7DFFA0),
                Option.tint("items_rainbow", "Радужная тема (переливается)", 0)));

        cats.add(cat("sky", "Небо", Type.SKY,
                Option.off(),
                Option.sky("sky_fxk", "FXK Неон", "fxk", 0xFF0B1633, 0xFF16224D, 0xFF6FE7FF),
                Option.sky("sky_aurora", "Аврора", "aurora", 0xFF0E5F55, 0xFF1E9C8A, 0xFFB9FFF2),
                Option.sky("sky_sunset", "Закат", "sunset", 0xFFFF7A3D, 0xFFFF9A5C, 0xFFFFD1B0),
                Option.sky("sky_nether", "Ад", "nether", 0xFF5A1010, 0xFF7A1A10, 0xFFCC5533),
                Option.sky("sky_ender", "Энд", "ender", 0xFF160B2E, 0xFF241242, 0xFF7A5CFF),
                Option.sky("sky_blood", "Кровавое", "blood", 0xFF6E0A12, 0xFF8A1A1A, 0xFFD04040),
                Option.sky("sky_ocean", "Океан", "ocean", 0xFF1E5FA8, 0xFF3A8FD8, 0xFFD8F0FF)));

        cats.add(cat("grass", "Трава", Type.GRASS,
                Option.off(),
                Option.color("grass_neon", "Неоновая зелень", 0xFF39FFB0),
                Option.color("grass_gold", "Золотая осень", 0xFFFFB52E),
                Option.color("grass_frost", "Ледяная хвоя", 0xFF8FE8FF),
                Option.color("grass_crimson", "Багряная листва", 0xFFE0344A),
                Option.color("grass_purple", "Аметистовая", 0xFFB07CFF),
                Option.color("grass_emerald", "Изумрудная", 0xFF17D860)));

        cats.add(cat("fire", "Огонь", Type.FIRE,
                Option.off(),
                Option.style("fire_red", "Красное пламя", "red"),
                Option.style("fire_blue", "Синее пламя", "blue"),
                Option.style("fire_green", "Зелёное пламя", "green"),
                Option.style("fire_purple", "Фиолетовое пламя", "purple"),
                Option.style("fire_white", "Белое пламя", "white"),
                Option.style("fire_rainbow", "Радужное пламя", "rainbow")));

        cats.add(cat("hud", "HUD", Type.HUD,
                Option.off(),
                Option.hud("hud_fxk", "FXK (крест, всё)", "cross", 0xFF35F0FF, true, true, true),
                Option.hud("hud_minimal", "Минимал (точка, FPS)", "dot", 0xFFFFFFFF, false, false, true),
                Option.hud("hud_neon", "Неон (круг, координаты)", "circle", 0xFFFF3DF2, true, true, false),
                Option.hud("hud_blood", "Кровь (X, всё)", "x", 0xFFFF3B3B, false, true, true),
                Option.hud("hud_gold", "Золото (уголки, всё)", "corners", 0xFFFFC83D, true, true, true),
                Option.hud("hud_frost", "Лёд (крест, всё)", "cross", 0xFF9FE8FF, true, true, true)));

        cats.add(cat("optimizer", "Оптимизатор", Type.OPTIMIZER,
                Option.off(),
                Option.style("opt_balanced", "Сбалансированный", "balanced"),
                Option.style("opt_fps", "Максимум FPS", "fps"),
                Option.style("opt_ultra", "Ультра (без частиц и облаков)", "ultra")));

        CATEGORIES = List.copyOf(cats);
    }

    public static List<Category> studioTargets() {
        List<Category> out = new ArrayList<>();
        for (String id : new String[]{"talismans", "swords", "weapons", "items"}) {
            Category c = BY_ID.get(id);
            if (c != null) out.add(c);
        }
        return out;
    }

    public static Category category(String id) {
        return BY_ID.get(id);
    }

    public static Option findOption(String categoryId, String optionId) {
        Category c = BY_ID.get(categoryId);
        if (c == null || optionId == null) return null;
        for (Option o : c.options) {
            if (o.id.equals(optionId)) return o;
        }
        return null;
    }

    /** Returns the active option for a category, or null when off/unknown. */
    public static Option activePreset(String categoryId) {
        if (!SkinsConfig.isLoaded()) return null;
        String active = SkinsConfig.get().active(categoryId);
        if (active == null || active.equals("none")) return null;
        return findOption(categoryId, active);
    }

    // ---------------------------------------------------------------------
    // Full themes
    // ---------------------------------------------------------------------
    public static final List<Theme> THEMES;

    private static Theme theme(String id, String display, String... kv) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String catId : new String[]{"talismans", "armor", "swords", "weapons", "items", "sky", "grass", "fire", "hud", "optimizer"}) {
            map.put(catId, "none");
        }
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(kv[i], kv[i + 1]);
        }
        return new Theme(id, display, map);
    }

    static {
        List<Theme> themes = new ArrayList<>();
        themes.add(theme("theme_fxk", "FXK Неон",
                "talismans", "auto", "armor", "armor_neon", "swords", "sword_neon", "weapons", "weapon_neon",
                "items", "items_neon", "sky", "sky_fxk", "grass", "grass_neon", "fire", "fire_blue", "hud", "hud_fxk"));
        themes.add(theme("theme_frost", "Лёд",
                "talismans", "auto", "armor", "armor_frost", "swords", "sword_frost", "weapons", "weapon_frost",
                "items", "items_frost", "sky", "sky_ocean", "grass", "grass_frost", "fire", "fire_blue", "hud", "hud_frost"));
        themes.add(theme("theme_nether", "Ад",
                "talismans", "auto", "armor", "armor_blood", "swords", "sword_blood", "weapons", "weapon_nether",
                "items", "items_blood", "sky", "sky_nether", "grass", "grass_crimson", "fire", "fire_red", "hud", "hud_blood",
                "optimizer", "opt_fps"));
        themes.add(theme("theme_void", "Пустота",
                "talismans", "auto", "armor", "armor_void", "swords", "sword_void", "weapons", "weapon_neon",
                "items", "items_void", "sky", "sky_ender", "grass", "grass_purple", "fire", "fire_purple", "hud", "hud_neon"));
        themes.add(theme("theme_gold", "Золото",
                "talismans", "auto", "armor", "armor_gold", "swords", "sword_gold", "weapons", "weapon_gold",
                "items", "items_gold", "sky", "sky_sunset", "grass", "grass_gold", "fire", "fire_red", "hud", "hud_gold"));
        themes.add(theme("theme_off", "Сбросить всё"));
        THEMES = List.copyOf(themes);
    }

    public static Theme themeById(String id) {
        for (Theme t : THEMES) {
            if (t.id.equals(id)) return t;
        }
        return null;
    }

    private SkinsRegistry() {
    }
}

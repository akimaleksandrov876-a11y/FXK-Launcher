package com.fxk.orbit.bridge;

import com.fxk.orbit.ui.Catalog;
import com.fxk.orbit.weather.Weather;
import com.fxk.orbit.look.Outfit;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Adapter to FXKVisual 1.1.3's private module interfaces. Bind the members once and retain
 * the original entries, including their visibility predicates, setters and persistence logic.
 */
public final class VisualCatalog implements Catalog {
    private static final String CARD = "FXKCardClickGuiScreen";
    private static final Class<?> SCREEN = type(CARD), MODULE = type(CARD + "$ModuleEntry");
    private static final Class<?> SETTING = type(CARD + "$SettingEntry"), CONFIG = type("FXKConfig");
    private static final Class<?> BRIDGE = type("LegacyBridge"), REF = type("LegacyBridge$ModuleRef");
    private static final Field LEGACY_SETTING = field(type(CARD + "$LegacySettingEntry"), "setting");
    private static final Method SET_RAW = method(type("LegacyBridge$SettingRef"), "setRaw", Object.class);
    private static final Class<?> RANGE = type("LegacyBridge$SliderRange"), SOUNDS = type("ClickGuiSounds");
    private static final Class<?> THEMES = type("ThemeManager"), PRESET = type("ThemeManager$ThemePreset");
    private static final Field MODULES = field(SCREEN, "modules"), INSTANCE = field(BRIDGE, "INSTANCE");
    private static final Field GUI_SCALE = field(CONFIG, "guiScale"), VINES = field(CONFIG, "vinesEnabled"),
            VINE_SCALE = field(CONFIG, "vineScale"), SPEED = field(CONFIG, "vineSpeed"),
            LEAVES = field(CONFIG, "leafColor"), GLOW = field(CONFIG, "glowColor");
    private static final Method REBUILD = method(SCREEN, "rebuildModules"), LEGACY = method(BRIDGE, "modules"),
            HIDDEN = method(REF, "hidden"), REF_NAME = method(REF, "name"), ALT = method(BRIDGE, "isAltManagerModule", String.class),
            DESCRIPTION = method(SCREEN, "russianModuleDescription", MODULE), KEY_NAME = method(SCREEN, "keyName", int.class),
            CURRENT = method(THEMES, "current"), SELECT = method(THEMES, "select", PRESET), SAVE = method(CONFIG, "save");
    private static final Method ID = method(MODULE, "id"), NAME = method(MODULE, "name"), CATEGORY = method(MODULE, "category"),
            ENABLED = method(MODULE, "enabled"), TOGGLEABLE = method(MODULE, "toggleable"), TOGGLE = method(MODULE, "toggle"),
            SETTINGS = method(MODULE, "settings");
    private static final Method LABEL = method(SETTING, "name"), VISIBLE = method(SETTING, "visible"),
            VALUE = method(SETTING, "value"), TEXT = method(SETTING, "valueText"), KEY = method(SETTING, "isKeySetting"),
            KEY_VALUE = method(SETTING, "isKeyValue"), COLOR = method(SETTING, "isColorValue"),
            EDITABLE = method(SETTING, "isTextEditable"), SLIDER = method(SETTING, "sliderRange"),
            CHOICES = method(SETTING, "choiceOptions"), CHOOSE = method(SETTING, "selectChoice", String.class),
            SET_TEXT = method(SETTING, "setText", String.class), SET_KEY = method(SETTING, "setKey", int.class),
            SET_COLOR = method(SETTING, "setColorValue", int.class), SET_NUMBER = method(SETTING, "setNumericValue", double.class),
            ADJUST = method(SETTING, "adjust", int.class), MIN = method(RANGE, "min"), MAX = method(RANGE, "max"), STEP = method(RANGE, "step");
    private static final Method NAVIGATE = method(SOUNDS, "navigate"), FLIP = method(SOUNDS, "toggle", boolean.class),
            CHANGE = method(SOUNDS, "adjust"), CLOSE = method(SOUNDS, "close");
    private static final Object[] PRESETS = PRESET.getEnumConstants();
    private static final List<Theme> PALETTES = Arrays.stream(PRESETS).map(value ->
            new Theme(get(field(PRESET, "displayName"), value), get(field(PRESET, "accent"), value))).toList();

    private final Object host;
    private final boolean second;
    private List<?> legacy;
    private Object first;
    private List<Feature> features;

    public VisualCatalog(Object host) {
        this.host = host;
        this.second = !SCREEN.isInstance(host);
    }

    /** FXK's entries delegate to the same module state even when neither ClickGUI is visible. */
    static VisualCatalog forAssistant(){
        try { return new VisualCatalog(SCREEN.getConstructor().newInstance()); }
        catch(ReflectiveOperationException e){throw new IllegalStateException("FXK catalog unavailable",e);}
    }

    public boolean second() { return second; }

    public Object parent() {
        return second ? get(field(host.getClass(), "parent"), host) : null;
    }

    public void save() { call(SAVE, null); }

    @Override public List<Feature> features() {
        List<?> refs = call(LEGACY, get(INSTANCE, null));
        List<?> entries = second ? refs : get(MODULES, host);
        Object head = entries.isEmpty() ? null : entries.getFirst();
        if (legacy == refs && first == head && features != null) return features;

        if (second) {
            // F9 also exposes legacy modules superseded by local implementations in the main UI.
            entries = legacyEntries(refs);
        } else if (legacy != refs || entries.isEmpty()) {
            call(REBUILD, host);
            entries = get(MODULES, host);
        }
        var list = new ArrayList<>(entries.stream().map(VisualCatalog::feature).toList());
        if (!second) list.add(com.fxk.orbit.voxel.SkinDeep.feature());
        features = List.copyOf(list);
        first = second || entries.isEmpty() ? head : entries.getFirst();
        legacy = refs;
        return features;
    }

    private static List<Object> legacyEntries(List<?> refs) {
        try {
            Constructor<?> ctor = accessible(type(CARD + "$LegacyModuleEntry").getDeclaredConstructor(REF));
            List<Object> result = new ArrayList<>();
            for (Object ref : refs) {
                String name = call(REF_NAME, ref);
                if (!(boolean)call(HIDDEN, ref) && !(boolean)call(ALT, null, name)) result.add(ctor.newInstance(ref));
            }
            return result;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Feature feature(Object entry) {
        String id = call(ID, entry);
        List<?> settings = call(SETTINGS, entry);
        List<Option> options = new ArrayList<>();
        Option binding = null;
        for (Object setting : settings) {
            var option = new VisualOption(id, setting);
            if (binding == null && (boolean)call(KEY, setting)) binding = option;
            else options.add(option);
        }
        Enum<?> category = call(CATEGORY, entry);
        String description = id.equals("local:fxk-skins") ? "Скины, палитры, прицел и студия текстур FXK." : call(DESCRIPTION, null, entry);
        if (id.equals("local:weather")) {
            Weather.controls(options);
            description = "Локальная погода: от дождя с отражениями до метели, листопада и Хэллоуина.";
        }
        if (id.equals("local:cosmetics")) {
            Outfit.controls(options);
            description = "Примерьте крылья, корону, плащ и спутника на своём персонаже.";
        }
        if(id.equals("local:future-particles") || id.equals("local:hit-particles")){
            options.add(OrbitSettings.toggle("Следы светлячков и искр","particles.trails",true,OrbitSettings.ALWAYS));
        }
        if(id.equals("local:world-tweaks") || id.equals("local:custom-sky")){
            options.add(OrbitSettings.slider("Яркость неба","sky.brightness",100,40,145,OrbitSettings.ALWAYS));
            if(id.equals("local:world-tweaks")){
                options.add(OrbitSettings.select("Качество неба","sky.quality",com.fxk.orbit.effects.SkyView.QUALITY,OrbitSettings.ALWAYS));
                options.add(OrbitSettings.toggle("Метеоры","sky.meteor",true,OrbitSettings.ALWAYS));
                description="Небо и визуальное время. Северное сияние, багровое затмение, туманность, звёзды и метеоры.";
            }
        }
        return new Feature(id, call(NAME, entry), Category.valueOf(category.name()), description,
                () -> call(ENABLED, entry), (boolean)call(TOGGLEABLE, entry) ? () -> call(TOGGLE, entry) : null,
                binding, List.copyOf(options));
    }

    @Override public Appearance appearance() {
        return new Appearance(((Number)get(GUI_SCALE, null)).floatValue(), get(VINES, null),
                ((Number)get(VINE_SCALE, null)).floatValue(), ((Number)get(SPEED, null)).floatValue(),
                get(LEAVES, null), get(GLOW, null));
    }

    @Override public List<Theme> themes() { return PALETTES; }
    @Override public Theme theme() { return PALETTES.get(((Enum<?>)call(CURRENT, null)).ordinal()); }
    @Override public void select(Theme theme) { call(SELECT, null, PRESETS[PALETTES.indexOf(theme)]); }

    @Override public void sound(Sound sound) {
        switch (sound) {
            case NAVIGATE -> call(NAVIGATE, null);
            case ENABLE, DISABLE -> call(FLIP, null, sound == Sound.ENABLE);
            case ADJUST -> call(CHANGE, null);
            case CLOSE -> call(CLOSE, null);
        }
    }

    private static final class VisualOption implements Option {
        private final Object raw;
        private final String name;
        private final Kind packedKind;
        private Kind kind;
        private Range range;

        VisualOption(String module, Object raw) {
            this.raw = raw;
            name = call(LABEL, raw);
            // In 1.1.3 these integer settings are named after items or commands. The
            // legacy name-based detector mistakes both packed colors and keys for sliders.
            packedKind = LEGACY_SETTING.getDeclaringClass().isInstance(raw) && value() instanceof Integer
                    && !(boolean)call(KEY, raw) ? switch (module) {
                case "legacy:item helper" -> Kind.COLOR;
                case "legacy:bind command", "legacy:friends", "legacy:ft helper" -> Kind.KEY;
                default -> null;
            } : null;
        }

        @Override public String name() { return name; }
        @Override public boolean visible() { return call(VISIBLE, raw); }
        @Override public Object value() { return call(VALUE, raw); }
        @Override public String label() {
            if (kind() == Kind.KEY && value() instanceof Number n) {
                return n.intValue() <= 0 ? "Нет" : call(KEY_NAME, null, n.intValue());
            }
            return Objects.toString(call(TEXT, raw), "");
        }

        @Override public Kind kind() {
            if (kind == null) kind = detectKind();
            return kind;
        }

        private Kind detectKind() {
            if (packedKind != null) return packedKind;
            if (value() instanceof Boolean) return Kind.SWITCH;
            if ((boolean)call(KEY, raw) || (boolean)call(KEY_VALUE, raw)) return Kind.KEY;
            if ((boolean)call(COLOR, raw)) return Kind.COLOR;
            Object slider = call(SLIDER, raw);
            if (slider != null) {
                range = new Range(call(MIN, slider), call(MAX, slider), call(STEP, slider));
                if (range.max() > range.min() && range.step() > 0) return Kind.SLIDER;
            }
            if (!choices().isEmpty()) return Kind.CHOICE;
            if ((boolean)call(EDITABLE, raw)) return Kind.TEXT;
            return Kind.ACTION;
        }

        @Override public Range range() { return range; }
        @Override public List<String> choices() { return call(CHOICES, raw); }
        @Override public boolean adjust(int direction) { return call(ADJUST, raw, direction); }
        @Override public boolean set(Object value) {
            if (packedKind != null) {
                int packed = (int)value;
                if (packedKind == Kind.COLOR) packed |= 0xff000000;
                return call(SET_RAW, get(LEGACY_SETTING, raw), packed);
            }
            Method setter = switch (kind()) {
                case COLOR -> SET_COLOR;
                case CHOICE -> CHOOSE;
                case KEY -> SET_KEY;
                case TEXT -> SET_TEXT;
                case SLIDER -> SET_NUMBER;
                default -> throw new IllegalStateException("Use adjust for " + kind());
            };
            return call(setter, raw, value);
        }
    }

    private static Class<?> type(String suffix) {
        try { return Class.forName("com.fxk.clickgui." + suffix); }
        catch (ClassNotFoundException e) { throw new IllegalStateException(e); }
    }

    private static <T extends AccessibleObject> T accessible(T member) {
        member.setAccessible(true);
        return member;
    }

    private static Method method(Class<?> type, String name, Class<?>... args) {
        try { return accessible(type.getDeclaredMethod(name, args)); }
        catch (NoSuchMethodException e) { throw new IllegalStateException(e); }
    }

    private static Field field(Class<?> type, String name) {
        try { return accessible(type.getDeclaredField(name)); }
        catch (NoSuchFieldException e) { throw new IllegalStateException(e); }
    }

    @SuppressWarnings("unchecked")
    private static <T> T get(Field field, Object target) {
        try { return (T)field.get(target); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    @SuppressWarnings("unchecked")
    private static <T> T call(Method method, Object target, Object... args) {
        try { return (T)method.invoke(target, args); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("FXKVisual: " + method, e); }
    }
}

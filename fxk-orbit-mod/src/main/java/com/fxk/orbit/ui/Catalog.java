package com.fxk.orbit.ui;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** Live values and commands for the UI. No Minecraft or graphics types cross this boundary. */
public interface Catalog {
    enum Category {
        RENDER("Визуал"), COMBAT("Бой"), MOVEMENT("Движение"), PLAYER("Игрок"), MISC("Разное"), CLIENT("Клиент");
        public final String title;
        Category(String title) { this.title = title; }
    }

    enum Sound { NAVIGATE, ENABLE, DISABLE, ADJUST, CLOSE }
    enum Kind { SWITCH, SLIDER, CHOICE, KEY, COLOR, TEXT, ACTION, STATUS }

    record Range(double min, double max, double step) {
        public double snap(double value) {
            double clamped = Math.clamp(value, min, max);
            return Math.clamp(min + Math.round((clamped - min) / step) * step, min, max);
        }
    }

    interface Option {
        String name();
        default String title() { return Labels.option(name()); }
        boolean visible();
        Kind kind();
        Object value();
        String label();
        boolean set(Object value);
        boolean adjust(int direction);
        default Range range() { return null; }
        default List<String> choices() { return List.of(); }
    }

    record Feature(String id, String name, Category category, String description, BooleanSupplier state,
                   Runnable toggle, Option binding, List<Option> options) {
        public boolean enabled() { return state.getAsBoolean(); }
        public boolean shortcut() { return id.equals("local:fxk-skins"); }
        public boolean matches(String query) {
            if (name.toLowerCase(Locale.ROOT).contains(query) || description.toLowerCase(Locale.ROOT).contains(query)) return true;
            for (Option option : options) {
                if (option.name().toLowerCase(Locale.ROOT).contains(query)
                        || option.title().toLowerCase(Locale.ROOT).contains(query)) return true;
            }
            return false;
        }
    }

    record Theme(String name, int accent) {}
    record Appearance(float scale, boolean vines, float vineScale, float vineSpeed, int leaves, int glow) {}

    List<Feature> features();
    List<Theme> themes();
    Theme theme();
    void select(Theme theme);
    Appearance appearance();
    void sound(Sound sound);
}

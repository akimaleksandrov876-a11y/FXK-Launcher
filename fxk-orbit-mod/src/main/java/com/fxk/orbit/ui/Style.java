package com.fxk.orbit.ui;

final class Style {
    static final int WHITE = 0xfff5f5fc, TEXT = 0xffdedfea, MUTED = 0xffa5a7bb, FAINT = 0xff85879e;
    static final int DIVIDER = 0x18cad2ff, FIELD = 0x0cf7f7ff, HOVER = 0x16e6e6ff;
    static final int GREEN = 0xff7be5c1, GOLD = 0xffffd480;
    int accent, light, bright, surface;

    void update(Catalog.Theme theme) {
        int tone = tone(theme);
        accent = mix(tone, WHITE, 0.16f);
        light = mix(tone, WHITE, 0.42f);
        bright = mix(tone, 0xff5647ce, 0.19f);
        surface = mix(0xff111219, tone, 0.037f);
    }

    static int tone(Catalog.Theme theme) {
        return theme.name().equals("Amethyst") ? 0xffa281ff : 0xff000000 | theme.accent();
    }

    static int alpha(int rgb, float alpha) {
        return (Math.round(Math.clamp(alpha, 0f, 1f) * 255) << 24) | (rgb & 0xffffff);
    }

    static int mix(int from, int to, float factor) {
        float t = Math.clamp(factor, 0f, 1f);
        return lerp(from >>> 24, to >>> 24, t) << 24 | lerp(from >> 16, to >> 16, t) << 16
                | lerp(from >> 8, to >> 8, t) << 8 | lerp(from, to, t);
    }

    private static int lerp(int a, int b, float t) {
        return Math.round((a & 255) * (1 - t) + (b & 255) * t);
    }

    static int hsv(float h, float s, float v) {
        float f = (h - (float)Math.floor(h)) * 6;
        int sector = (int)f;
        int a = Math.round(255 * v), b = Math.round(255 * v * (1 - s));
        int c = Math.round(255 * v * (1 - s * (f - sector)));
        int d = Math.round(255 * v * (1 - s * (1 - f + sector)));
        return 0xff000000 | switch (sector) {
            case 0 -> (a << 16) | (d << 8) | b;
            case 1 -> (c << 16) | (a << 8) | b;
            case 2 -> (b << 16) | (a << 8) | d;
            case 3 -> (b << 16) | (c << 8) | a;
            case 4 -> (d << 16) | (b << 8) | a;
            default -> (a << 16) | (b << 8) | c;
        };
    }

    static float sin(double x) { return (float)Math.sin(x); }
    static float cos(double x) { return (float)Math.cos(x); }
}

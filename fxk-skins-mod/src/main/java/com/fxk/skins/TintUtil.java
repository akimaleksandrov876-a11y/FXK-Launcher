package com.fxk.skins;

/** Small colour helpers shared by sky, fog, grass and HUD code. */
public final class TintUtil {
    private TintUtil() {
    }

    /** Linearly interpolates RGB from a toward b by f, keeping the alpha channel of a. */
    public static int lerpColor(float f, int a, int b) {
        if (f <= 0f) return a;
        if (f >= 1f) return b;
        int alpha = (a >>> 24) & 0xFF;
        int ar = (a >> 16) & 0xFF;
        int ag = (a >> 8) & 0xFF;
        int ab = a & 0xFF;
        int br = (b >> 16) & 0xFF;
        int bg = (b >> 8) & 0xFF;
        int bb = b & 0xFF;
        int rr = clamp255(Math.round(ar + (br - ar) * f));
        int rg = clamp255(Math.round(ag + (bg - ag) * f));
        int rb = clamp255(Math.round(ab + (bb - ab) * f));
        return (alpha << 24) | (rr << 16) | (rg << 8) | rb;
    }

    public static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    public static int red(int color) {
        return (color >> 16) & 0xFF;
    }

    public static int green(int color) {
        return (color >> 8) & 0xFF;
    }

    public static int blue(int color) {
        return color & 0xFF;
    }

    private static int clamp255(int v) {
        return v < 0 ? 0 : Math.min(v, 255);
    }
}

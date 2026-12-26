package com.fxk.skins;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;

import java.util.Locale;
import java.util.function.Function;

/**
 * In-game HUD additions drawn through Fabric's HudRenderCallback:
 * custom crosshair / watermark / coordinates / FPS and the custom fire overlay.
 */
public final class HudOverlay {
    private static final Function<Identifier, RenderLayer> GUI_LAYER = RenderLayer::getGuiTextured;

    private HudOverlay() {
    }

    private static boolean hasPlayer() {
        MinecraftClient c = MinecraftClient.getInstance();
        return c != null && c.player != null && c.world != null && c.options != null;
    }

    public static boolean isCustomCrosshairActive() {
        try {
            if (!hasPlayer()) return false;
            MinecraftClient c = MinecraftClient.getInstance();
            if (c.options.hudHidden) return false;
            if (c.options.getPerspective() != Perspective.FIRST_PERSON) return false;
            if (c.player.isSpectator()) return false;
            SkinsRegistry.Option opt = SkinsRegistry.activePreset("hud");
            return opt != null && opt.style != null;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isCustomFireActive() {
        try {
            if (!hasPlayer()) return false;
            SkinsRegistry.Option opt = SkinsRegistry.activePreset("fire");
            return opt != null && opt.style != null;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void render(DrawContext context, RenderTickCounter tickCounter) {
        try {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client == null || client.player == null || client.world == null || client.options == null) return;
            if (!SkinsConfig.isLoaded()) return;
            renderFire(context, client);
            renderHud(context, client);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Fire overlay
    // ------------------------------------------------------------------
    private static void renderFire(DrawContext context, MinecraftClient client) {
        if (!client.player.isOnFire()) return;
        SkinsRegistry.Option opt = SkinsRegistry.activePreset("fire");
        if (opt == null || opt.style == null) return;
        Identifier tex = SkinTextures.tex("fire/fire_" + opt.style);
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        int tile = Math.max(48, Math.min(160, w / 3));
        int fireHeight = Math.min(h * 3 / 4, tile * 3);
        long time = System.currentTimeMillis();
        float scroll = (time % 6000L) / 6000.0f;
        int tint;
        if ("rainbow".equals(opt.style)) {
            tint = 0xFF000000 | hsv((time % 4000L) / 4000.0f, 0.85f, 1.0f);
        } else {
            tint = 0xFFFFFFFF;
        }
        int top = h - fireHeight;
        try {
            context.enableScissor(0, top, w, h);
            for (int row = 0; row < 4; row++) {
                int y = h - (row + 1) * tile + (int) (Math.sin(time / 520.0 + row * 1.7) * 2.0);
                if (y > h || y + tile < top) continue;
                float shift = (scroll + row * 0.37f) % 1f;
                int x = -((int) (shift * tile));
                while (x < w) {
                    int drawX = x;
                    context.drawTexture(GUI_LAYER, tex, drawX, y, 0f, 0f, tile, tile, 32, 32, tint);
                    x += tile;
                }
            }
        } finally {
            context.disableScissor();
        }
    }

    // ------------------------------------------------------------------
    // HUD widgets
    // ------------------------------------------------------------------
    private static void renderHud(DrawContext context, MinecraftClient client) {
        if (client.options.hudHidden) return;
        SkinsRegistry.Option opt = SkinsRegistry.activePreset("hud");
        if (opt == null) return;
        int accent = opt.color == 0 ? 0xFF35F0FF : opt.color;
        if (opt.style != null) {
            int cx = context.getScaledWindowWidth() / 2;
            int cy = context.getScaledWindowHeight() / 2;
            if (client.options.getPerspective() == Perspective.FIRST_PERSON && !client.player.isSpectator()) {
                drawCrosshair(context, cx, cy, opt.style, accent);
            }
        }
        int x = 6;
        int y = 6;
        if (opt.watermark) {
            context.drawTextWithShadow(client.textRenderer, "FXK VISUALS", x, y, accent);
            context.drawTextWithShadow(client.textRenderer, "FXK Skins", x + 1, y + 11, 0xFFC8CCE0);
            y += 24;
        }
        if (opt.coords) {
            String s = String.format(Locale.ROOT, "XYZ: %d %d %d", client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ());
            context.drawTextWithShadow(client.textRenderer, s, x, y, 0xFFFFFFFF);
            y += 11;
        }
        if (opt.fps) {
            context.drawTextWithShadow(client.textRenderer, "FPS: " + client.getCurrentFps(), x, y, 0xFFFFFFFF);
        }
    }

    private static void drawCrosshair(DrawContext ctx, int cx, int cy, String style, int color) {
        int shadow = 0x90000000;
        drawShape(ctx, cx, cy, style, 1, 1, shadow);
        drawShape(ctx, cx, cy, style, 0, 0, color);
    }

    private static void drawShape(DrawContext ctx, int cx, int cy, String style, int ox, int oy, int color) {
        switch (style) {
            case "dot" -> ctx.fill(cx - 1 + ox, cy - 1 + oy, cx + 2 + ox, cy + 2 + oy, color);
            case "circle" -> {
                ctx.fill(cx - 2 + ox, cy - 7 + oy, cx + 2 + ox, cy - 6 + oy, color);
                ctx.fill(cx - 2 + ox, cy + 6 + oy, cx + 2 + ox, cy + 7 + oy, color);
                ctx.fill(cx - 7 + ox, cy - 2 + oy, cx - 6 + ox, cy + 2 + oy, color);
                ctx.fill(cx + 6 + ox, cy - 2 + oy, cx + 7 + ox, cy + 2 + oy, color);
                ctx.fill(cx - 5 + ox, cy - 5 + oy, cx - 3 + ox, cy - 4 + oy, color);
                ctx.fill(cx + 3 + ox, cy - 5 + oy, cx + 5 + ox, cy - 4 + oy, color);
                ctx.fill(cx - 5 + ox, cy + 4 + oy, cx - 3 + ox, cy + 5 + oy, color);
                ctx.fill(cx + 3 + ox, cy + 4 + oy, cx + 5 + ox, cy + 5 + oy, color);
                ctx.fill(cx - 1 + ox, cy - 1 + oy, cx + 1 + ox, cy + 1 + oy, color);
            }
            case "x" -> {
                for (int i = -5; i <= 4; i++) {
                    ctx.fill(cx + i + ox, cy + i + 1 + oy, cx + i + 2 + ox, cy + i + 2 + oy, color);
                    ctx.fill(cx + i + ox, cy - i + oy, cx + i + 2 + ox, cy - i + 1 + oy, color);
                }
            }
            case "corners" -> {
                int s = 8;
                int inner = 3;
                // top-left
                ctx.fill(cx - s + ox, cy - s + oy, cx - inner + ox, cy - s + 2 + oy, color);
                ctx.fill(cx - s + ox, cy - s + oy, cx - s + 2 + ox, cy - inner + oy, color);
                // top-right
                ctx.fill(cx + inner + ox, cy - s + oy, cx + s + ox, cy - s + 2 + oy, color);
                ctx.fill(cx + s - 2 + ox, cy - s + oy, cx + s + ox, cy - inner + oy, color);
                // bottom-left
                ctx.fill(cx - s + ox, cy + s - 2 + oy, cx - inner + ox, cy + s + oy, color);
                ctx.fill(cx - s + ox, cy + inner + oy, cx - s + 2 + ox, cy + s + oy, color);
                // bottom-right
                ctx.fill(cx + inner + ox, cy + s - 2 + oy, cx + s + ox, cy + s + oy, color);
                ctx.fill(cx + s - 2 + ox, cy + inner + oy, cx + s + ox, cy + s + oy, color);
                ctx.fill(cx - 1 + ox, cy - 1 + oy, cx + 2 + ox, cy + 2 + oy, color);
            }
            default -> {
                // "cross"
                int gap = 3;
                int len = 8;
                ctx.fill(cx - gap - len + ox, cy - 1 + oy, cx - gap + ox, cy + 2 + oy, color);
                ctx.fill(cx + gap + ox, cy - 1 + oy, cx + gap + len + ox, cy + 2 + oy, color);
                ctx.fill(cx - 1 + ox, cy - gap - len + oy, cx + 2 + ox, cy - gap + oy, color);
                ctx.fill(cx - 1 + ox, cy + gap + oy, cx + 2 + ox, cy + gap + len + oy, color);
            }
        }
    }

    private static int hsv(float h, float s, float v) {
        float hh = (h - (float) Math.floor(h)) * 6.0f;
        int sector = (int) Math.floor(hh);
        float f = hh - sector;
        float p = v * (1.0f - s);
        float q = v * (1.0f - s * f);
        float t = v * (1.0f - s * (1.0f - f));
        float r;
        float g;
        float b;
        switch (sector % 6) {
            case 0: r = v; g = t; b = p; break;
            case 1: r = q; g = v; b = p; break;
            case 2: r = p; g = v; b = t; break;
            case 3: r = p; g = q; b = v; break;
            case 4: r = t; g = p; b = v; break;
            default: r = v; g = p; b = q; break;
        }
        return ((int) (r * 255.0f + 0.5f) << 16) | ((int) (g * 255.0f + 0.5f) << 8) | (int) (b * 255.0f + 0.5f);
    }
}

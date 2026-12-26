package com.fxk.skins;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.particle.ParticlesMode;

/**
 * Applies lightweight client option presets. Values are written to options.txt through GameOptions.write().
 */
public final class Optimizer {
    private Optimizer() {
    }

    public static String styleOfActive() {
        SkinsRegistry.Option opt = SkinsRegistry.activePreset("optimizer");
        return opt == null ? null : opt.style;
    }

    public static void apply(String style) {
        if (style == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.options == null) return;
        try {
            switch (style) {
                case "balanced" -> {
                    client.options.getParticles().setValue(ParticlesMode.DECREASED);
                    client.options.getCloudRenderMode().setValue(CloudRenderMode.FAST);
                    client.options.getEntityShadows().setValue(true);
                    client.options.getBiomeBlendRadius().setValue(2);
                    client.options.getEntityDistanceScaling().setValue(1.0);
                }
                case "fps" -> {
                    client.options.getParticles().setValue(ParticlesMode.DECREASED);
                    client.options.getCloudRenderMode().setValue(CloudRenderMode.FAST);
                    client.options.getEntityShadows().setValue(false);
                    client.options.getBiomeBlendRadius().setValue(0);
                    client.options.getEntityDistanceScaling().setValue(0.75);
                }
                case "ultra" -> {
                    client.options.getParticles().setValue(ParticlesMode.MINIMAL);
                    client.options.getCloudRenderMode().setValue(CloudRenderMode.OFF);
                    client.options.getEntityShadows().setValue(false);
                    client.options.getBiomeBlendRadius().setValue(0);
                    client.options.getEntityDistanceScaling().setValue(0.5);
                }
                default -> {
                    return;
                }
            }
            client.options.write();
        } catch (Throwable ignored) {
        }
    }
}

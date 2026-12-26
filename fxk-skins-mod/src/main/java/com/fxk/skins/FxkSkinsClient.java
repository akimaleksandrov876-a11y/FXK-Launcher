package com.fxk.skins;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * FXK Skins client entrypoint.
 * Registers the Right Shift menu key, the HUD callback and the optimizer auto-apply hook.
 */
public class FxkSkinsClient implements ClientModInitializer {
    public static final String MOD_ID = "fxkskins";
    private static KeyBinding menuKey;
    private static boolean optimizerPending = true;
    private static int tickCounter;

    @Override
    public void onInitializeClient() {
        try {
            SkinsConfig.load();
        } catch (Throwable ignored) {
        }
        try {
            SkinTextures.loadAllCustom();
        } catch (Throwable ignored) {
        }
        try {
            menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                    "key.fxkskins.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "category.fxkskins"));
        } catch (Throwable ignored) {
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                if (menuKey != null) {
                    while (menuKey.wasPressed()) {
                        if (client.currentScreen == null) {
                            client.setScreen(new SkinsMenuScreen());
                        }
                    }
                }
                if (client.world == null) {
                    optimizerPending = true;
                } else if (optimizerPending && SkinsConfig.isLoaded()) {
                    optimizerPending = false;
                    SkinsConfig cfg = SkinsConfig.get();
                    if (cfg.optimizerAutoApply) {
                        String style = Optimizer.styleOfActive();
                        if (style != null) {
                            Optimizer.apply(style);
                        }
                    }
                }
                if (++tickCounter % 100 == 0) {
                    SkinTextures.ensureRegistered();
                }
            } catch (Throwable ignored) {
            }
        });
        HudRenderCallback.EVENT.register((context, tickCounter) -> HudOverlay.render(context, tickCounter));
    }
}

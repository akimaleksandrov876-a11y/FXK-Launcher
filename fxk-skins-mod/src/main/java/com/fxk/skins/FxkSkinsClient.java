package com.fxk.skins;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * FXK Skins client entrypoint.
 * Registers the Right Shift menu key, the HUD callback and the optimizer auto-apply hook.
 *
 * FXKVisual's ClickGUI uses Right Shift as well and opens first when pressed in-game.
 * To avoid a race between the two mods:
 *  - in-game: we wait one tick after the key press; if FXKVisual opened its ClickGUI we stay out of the way,
 *    otherwise (FXKVisual missing or rebound) we open the FXK Skins menu ourselves;
 *  - while an FXKVisual screen is already open: vanilla does not fire key bindings, so KeyboardMixin calls
 *    handleRawKey(), which opens FXK Skins on top of FXKVisual's ClickGUI (closing it returns there).
 *
 * FXKVisual's card ClickGUI also lists FXK Skins as a module (see FXKCardClickGuiScreenMixin);
 * clicking that module calls openFromClickGui().
 */
public class FxkSkinsClient implements ClientModInitializer {
    public static final String MOD_ID = "fxkskins";
    private static KeyBinding menuKey;
    private static boolean optimizerPending = true;
    private static int tickCounter;
    private static int pendingOpenTick = -1;

    @Override
    public void onInitializeClient() {
        try {
            SkinsConfig.load();
        } catch (Throwable ignored) {
        }
        // Dynamic PNGs need the texture manager and the render context to be ready.
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> SkinTextures.loadAllCustom());
        try {
            menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                    "key.fxkskins.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "category.fxkskins"));
        } catch (Throwable ignored) {
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                tickCounter++;
                boolean pressed = false;
                if (menuKey != null) {
                    while (menuKey.wasPressed()) {
                        pressed = true;
                    }
                }
                if (pressed && client.currentScreen == null) {
                    // Decide on the next tick: FXKVisual's own tick handler may open its ClickGUI in this tick.
                    pendingOpenTick = tickCounter + 1;
                }
                if (pendingOpenTick == tickCounter) {
                    pendingOpenTick = -1;
                    if (client.currentScreen == null && client.player != null) {
                        client.setScreen(SkinsMenuScreen.create(null));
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
                if (tickCounter % 100 == 0) {
                    SkinTextures.ensureRegistered();
                }
            } catch (Throwable ignored) {
            }
        });
        HudRenderCallback.EVENT.register((context, tickCounter) -> HudOverlay.render(context, tickCounter));
    }

    /** True if the raw GLFW key event matches the currently bound FXK Skins menu key. */
    public static boolean isMenuKey(int key, int scancode) {
        if (menuKey == null) return false;
        try {
            InputUtil.Key bound = KeyBindingHelper.getBoundKeyOf(menuKey);
            if (bound == null) return false;
            return bound.equals(InputUtil.fromKeyCode(key, scancode));
        } catch (Throwable t) {
            return false;
        }
    }

    /** True for screens that belong to the FXKVisual ClickGUI. */
    public static boolean isFxkVisualScreen(Screen screen) {
        if (screen == null) return false;
        String name = screen.getClass().getName();
        return name.startsWith("com.fxk.clickgui.") || name.startsWith("fxkvisual.");
    }

    /**
     * Called when the "FXK Skins" module card is clicked in FXKVisual's card ClickGUI.
     * Opens the FXK Skins menu with the ClickGUI as parent, so Esc / "Готово" / Right Shift return to it.
     */
    public static void openFromClickGui() {
        try {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client == null) return;
            Screen current = client.currentScreen;
            if (current instanceof SkinsMenuScreen || current instanceof SkinsStudioScreen) return;
            Screen parent = isFxkVisualScreen(current) ? current : null;
            pendingOpenTick = -1;
            client.setScreen(SkinsMenuScreen.create(parent));
        } catch (Throwable ignored) {
        }
    }

    /**
     * Called from KeyboardMixin at the head of Keyboard.onKey.
     * Opens the FXK Skins menu on top of an already open FXKVisual ClickGUI when our key is pressed.
     *
     * @return true if the key event was consumed
     */
    public static boolean handleRawKey(long window, int key, int scancode, int action) {
        try {
            if (action != GLFW.GLFW_PRESS) return false;
            if (!isMenuKey(key, scancode)) return false;
            MinecraftClient client = MinecraftClient.getInstance();
            if (client == null) return false;
            Screen current = client.currentScreen;
            if (current == null) return false;
            if (current instanceof SkinsMenuScreen || current instanceof SkinsStudioScreen) return false;
            if (!isFxkVisualScreen(current)) return false;
            pendingOpenTick = -1;
            client.setScreen(SkinsMenuScreen.create(current));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}

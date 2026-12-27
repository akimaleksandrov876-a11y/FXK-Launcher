package com.fxk.skins.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Adds the "FXK Skins" module to FXKVisual's card-style ClickGUI (com.fxk.clickgui.FXKCardClickGuiScreen).
 *
 * FXKVisual is closed-source, so this mixin is optional (the mixin config is not required and the
 * injector has require = 0): without FXKVisual, or if its ClickGUI changes, the mod still loads and
 * the Right Shift fallback keeps working.
 *
 * FXKVisual's ModuleEntry / GuiCategory / LocalModuleEntry types are package-private, therefore the
 * entry is built reflectively. Clicking the card calls LocalModuleEntry.toggle(), which opens the
 * FXK Skins menu with the ClickGUI as its parent screen (Esc / "Готово" / Right Shift return to it).
 */
@Mixin(targets = "com.fxk.clickgui.FXKCardClickGuiScreen", remap = false)
public abstract class FXKCardClickGuiScreenMixin {
    private static final String fxkskins$ID = "local:fxk-skins";
    private static final String fxkskins$NAME = "FXK Skins";

    @Inject(method = "localModules()Ljava/util/List;", at = @At("RETURN"), remap = false)
    private void fxkskins$addSkinsModule(CallbackInfoReturnable<List<Object>> cir) {
        try {
            List<Object> modules = cir.getReturnValue();
            if (modules == null) return;

            for (Object module : modules) {
                if (module == null) continue;
                try {
                    Method idMethod = module.getClass().getMethod("id");
                    idMethod.setAccessible(true);
                    Object id = idMethod.invoke(module);
                    if (fxkskins$ID.equals(id)) return;
                } catch (Throwable ignored) {
                }
            }

            ClassLoader loader = this.getClass().getClassLoader();
            Class<?> entryClass = Class.forName("com.fxk.clickgui.FXKCardClickGuiScreen$LocalModuleEntry", true, loader);
            Class<?> categoryClass = Class.forName("com.fxk.clickgui.FXKCardClickGuiScreen$GuiCategory", true, loader);

            Object renderCategory;
            try {
                renderCategory = fxkskins$enumConstant(categoryClass, "RENDER");
            } catch (Throwable ignored) {
                renderCategory = fxkskins$enumConstant(categoryClass, "MISC");
            }

            Constructor<?> ctor = entryClass.getDeclaredConstructor(
                    String.class, String.class, categoryClass,
                    BooleanSupplier.class, Runnable.class, List.class);
            ctor.setAccessible(true);

            Object entry = ctor.newInstance(
                    fxkskins$ID,
                    fxkskins$NAME,
                    renderCategory,
                    (BooleanSupplier) () -> false,
                    (Runnable) com.fxk.skins.FxkSkinsClient::openFromClickGui,
                    Collections.emptyList());
            modules.add(entry);
        } catch (Throwable ignored) {
            // FXKVisual changed or is absent: keep the Right Shift fallback only.
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object fxkskins$enumConstant(Class<?> enumClass, String name) {
        return Enum.valueOf((Class<? extends Enum>) enumClass.asSubclass(Enum.class), name);
    }
}

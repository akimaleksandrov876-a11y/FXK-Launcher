package com.fxk.sync.mixin;

import com.fxk.sync.BadgeRenderer;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerListHud.class)
public abstract class PlayerListHudMixin {
    @Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true)
    private void fxksync$appendBadge(PlayerListEntry entry, CallbackInfoReturnable<Text> cir) {
        if (entry == null || entry.getProfile() == null) return;
        try {
            Text original = cir.getReturnValue();
            if (original == null) return;
            Text updated = BadgeRenderer.appendBadge(original, entry.getProfile().getName(), entry.getProfile().getId());
            if (updated != original) cir.setReturnValue(updated);
        } catch (Throwable ignored) {
        }
    }
}

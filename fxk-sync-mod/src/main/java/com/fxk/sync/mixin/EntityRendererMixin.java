package com.fxk.sync.mixin;

import com.fxk.sync.BadgeRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void fxksync$appendBadge(Entity entity, CallbackInfoReturnable<Text> cir) {
        if (!(entity instanceof AbstractClientPlayerEntity player)) return;
        try {
            Text original = cir.getReturnValue();
            if (original == null || player.getGameProfile() == null) return;
            Text updated = BadgeRenderer.appendBadge(original, player.getGameProfile().getName(), player.getUuid());
            if (updated != original) cir.setReturnValue(updated);
        } catch (Throwable ignored) {
        }
    }
}

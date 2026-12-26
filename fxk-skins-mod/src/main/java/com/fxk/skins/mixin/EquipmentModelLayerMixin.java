package com.fxk.skins.mixin;

import com.fxk.skins.ItemSkinResolver;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EquipmentModel.Layer.class)
public abstract class EquipmentModelLayerMixin {
    @Inject(method = "getFullTextureId", at = @At("HEAD"), cancellable = true)
    private void fxkskins$armorSkin(EquipmentModel.LayerType layerType, CallbackInfoReturnable<Identifier> cir) {
        try {
            EquipmentModel.Layer self = (EquipmentModel.Layer) (Object) this;
            Identifier override = ItemSkinResolver.armorOverride(self.textureId(), layerType);
            if (override != null) {
                cir.setReturnValue(override);
            }
        } catch (Throwable ignored) {
        }
    }
}

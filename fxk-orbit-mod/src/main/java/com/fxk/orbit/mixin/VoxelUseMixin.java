package com.fxk.orbit.mixin;

import com.fxk.orbit.voxel.SkinDeep;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
abstract class VoxelUseMixin {
    @Inject(method="doAttack",at=@At("HEAD"),cancellable=true)
    private void fxkorbit$cancel(CallbackInfoReturnable<Boolean> ci){if(SkinDeep.cancelAim())ci.setReturnValue(false);}
    @Inject(method="doItemUse",at=@At("HEAD"),cancellable=true)
    private void fxkorbit$copy(CallbackInfo ci){if(SkinDeep.interact())ci.cancel();}
}

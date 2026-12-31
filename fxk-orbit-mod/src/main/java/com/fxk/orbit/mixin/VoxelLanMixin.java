package com.fxk.orbit.mixin;

import com.fxk.orbit.voxel.SkinDeep;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.world.GameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(IntegratedServer.class)
abstract class VoxelLanMixin {
    @Inject(method="openToLan",at=@At("HEAD"))
    private void fxkorbit$revoke(GameMode mode,boolean commands,int port,CallbackInfoReturnable<Boolean> ci){
        SkinDeep.publishing((IntegratedServer)(Object)this);
    }
}

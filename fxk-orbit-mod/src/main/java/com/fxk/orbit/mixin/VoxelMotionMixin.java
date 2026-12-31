package com.fxk.orbit.mixin;

import com.fxk.orbit.voxel.SkinDeep;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
abstract class VoxelMotionMixin {
    @Inject(method="tick",at=@At("TAIL"))
    private void fxkorbit$holdStill(CallbackInfo ci){
        if(SkinDeep.still()){
            var input=(KeyboardInput)(Object)this;
            input.movementForward=0;input.movementSideways=0;input.playerInput=PlayerInput.DEFAULT;
        }
    }
}

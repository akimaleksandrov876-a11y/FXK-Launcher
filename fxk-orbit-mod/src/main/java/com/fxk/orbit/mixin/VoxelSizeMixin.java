package com.fxk.orbit.mixin;

import com.fxk.orbit.voxel.SkinDeep;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
abstract class VoxelSizeMixin {
    @Inject(method="getBaseDimensions",at=@At("HEAD"),cancellable=true)
    private void fxkorbit$shape(EntityPose pose,CallbackInfoReturnable<EntityDimensions> ci){
        var size=SkinDeep.size((PlayerEntity)(Object)this);if(size!=null)ci.setReturnValue(size);
    }
}

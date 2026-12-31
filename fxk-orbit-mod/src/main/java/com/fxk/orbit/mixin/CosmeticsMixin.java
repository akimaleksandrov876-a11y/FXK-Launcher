package com.fxk.orbit.mixin;

import com.fxk.orbit.look.Outfit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="com.fxk.clickgui.CosmeticsModule",remap=false)
abstract class CosmeticsMixin {
    @Inject(method={"proceduralWingType","specialHatType","petType"},at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$skipModel(CallbackInfoReturnable<String> ci){
        if(Outfit.replaceOriginal())ci.setReturnValue("none");
    }
}

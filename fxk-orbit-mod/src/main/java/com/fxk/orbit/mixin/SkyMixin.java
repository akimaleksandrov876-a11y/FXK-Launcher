package com.fxk.orbit.mixin;

import com.fxk.orbit.effects.SkyView;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.Fog;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.fxk.clickgui.worldtweaks.sky.WorldTweaksSky",remap=false)
abstract class SkyMixin {
    @Shadow private static String effectiveMode(){throw new AssertionError();}
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$sky(MatrixStack matrices,VertexConsumerProvider.Immediate provider,float time,Fog fog,CallbackInfo ci){
        if(SkyView.render(provider,effectiveMode()))ci.cancel();
    }
}

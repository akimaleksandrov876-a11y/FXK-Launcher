package com.fxk.orbit.mixin;

import com.fxk.orbit.effects.Aura;
import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.fxk.clickgui.GlowModule",remap=false)
abstract class AuraMixin {
    @Inject(method="emitEllipsoid",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$halo(VertexConsumer out,Matrix4f m,Vector3f origin,Vector3f half,float thickness,
                                      float alpha,int r,int g,int b,CallbackInfo ci){
        Aura.emit(out,m,origin,half,thickness,alpha,(r<<16)|(g<<8)|b);
        ci.cancel();
    }
}

package com.fxk.orbit.mixin;

import com.fxk.orbit.effects.FxScene;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.fxk.clickgui.HitParticlesModule",remap=false)
abstract class DebrisMixin {
    @Shadow public static boolean enabled(){throw new AssertionError();}
    @Shadow public static String mode(){throw new AssertionError();}
    @Shadow public static double fallSpeed(){throw new AssertionError();}
    @Shadow public static int count(){throw new AssertionError();}

    @Inject(method="spawn",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$hit(Entity target,Vec3d player,Vec3d pos,CallbackInfo ci){
        if(!FxScene.usable())return;
        FxScene.hit(target,player,pos,count(),"Sakura".equals(mode()));ci.cancel();
    }
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$debris(MinecraftClient mc,CallbackInfo ci){
        if(!FxScene.usable())return;
        FxScene.debris(mc,enabled(),"Sakura".equals(mode()),(float)fallSpeed());ci.cancel();
    }
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$draw(WorldRenderContext ctx,CallbackInfo ci){if(FxScene.usable())ci.cancel();}
}

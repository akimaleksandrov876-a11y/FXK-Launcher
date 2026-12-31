package com.fxk.orbit.mixin;

import com.fxk.orbit.effects.FxScene;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Pseudo
@Mixin(targets="com.fxk.clickgui.TotemPopAnimationModule",remap=false)
abstract class TotemMixin {
    @Shadow public static boolean enabled(){throw new AssertionError();}
    @Shadow public static String modeName(){throw new AssertionError();}
    @Shadow public static List<String> modeNames(){throw new AssertionError();}

    @Inject(method="start",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$start(Vec3d center,CallbackInfo ci){
        if(!FxScene.usable())return;
        if(enabled())FxScene.burst(center,modeNames().indexOf(modeName()));
        ci.cancel();
    }
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$life(MinecraftClient mc,CallbackInfo ci){
        if(!FxScene.usable())return;
        FxScene.tickBursts(mc,enabled());ci.cancel();
    }
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$draw(WorldRenderContext ctx,CallbackInfo ci){if(FxScene.usable())ci.cancel();}
}

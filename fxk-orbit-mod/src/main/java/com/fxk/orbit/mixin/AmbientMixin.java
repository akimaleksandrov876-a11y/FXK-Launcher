package com.fxk.orbit.mixin;

import com.fxk.orbit.effects.FxScene;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Pseudo
@Mixin(targets="com.fxk.clickgui.FutureParticlesModule",remap=false)
abstract class AmbientMixin {
    @Shadow @Final public static List<String> MODES;
    @Shadow public static boolean enabled(){throw new AssertionError();}
    @Shadow public static String mode(){throw new AssertionError();}
    @Shadow public static double speed(){throw new AssertionError();}
    @Shadow public static double size(){throw new AssertionError();}
    @Shadow public static int density(){throw new AssertionError();}

    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$ambient(MinecraftClient mc,CallbackInfo ci){
        if(!FxScene.usable())return;
        FxScene.ambient(mc,enabled(),MODES.indexOf(mode()),density(),(float)speed(),(float)size());ci.cancel();
    }
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$draw(WorldRenderContext ctx,CallbackInfo ci){if(FxScene.usable())ci.cancel();}
}

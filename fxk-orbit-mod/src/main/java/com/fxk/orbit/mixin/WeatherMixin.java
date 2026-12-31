package com.fxk.orbit.mixin;

import com.fxk.orbit.weather.Weather;
import com.fxk.orbit.weather.WeatherScene;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Fog;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Pseudo
@Mixin(targets="com.fxk.clickgui.WeatherModule",remap=false)
abstract class WeatherMixin {
    @Shadow @Final @Mutable public static List<String> MODE_NAMES;
    @Shadow public static String modeId(){throw new AssertionError();}
    @Shadow public static double precipitationStrength(){throw new AssertionError();}
    @Shadow public static double wind(){throw new AssertionError();}
    @Shadow public static double hazeDensity(){throw new AssertionError();}
    @Shadow public static boolean puddles(){throw new AssertionError();}
    @Shadow public static boolean puddleReflections(){throw new AssertionError();}
    @Shadow public static boolean appliesTo(World world){throw new AssertionError();}

    @Inject(method="<clinit>",at=@At("TAIL"))
    private static void fxkorbit$modes(CallbackInfo ci){ MODE_NAMES=Weather.NAMES; }

    @Inject(method="normalizeMode",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$id(String name,CallbackInfoReturnable<String> ci){
        Weather mode=Weather.of(name);
        if (mode==Weather.BLIZZARD || mode==Weather.AUTUMN || mode==Weather.HALLOWEEN) ci.setReturnValue(mode.key);
    }

    @Inject(method="modeName",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$name(CallbackInfoReturnable<String> ci){ci.setReturnValue(Weather.of(modeId()).title);}

    @Inject(method="rainGradient",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$season(CallbackInfoReturnable<Float> ci){
        Weather mode=Weather.of(modeId());
        if (mode==Weather.AUTUMN) ci.setReturnValue(0f);
        if (mode==Weather.HALLOWEEN) ci.setReturnValue(0.94f);
    }

    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$tick(MinecraftClient client,CallbackInfo ci){
        if (WeatherScene.tick(client,appliesTo(client.world),Weather.of(modeId()),(float)precipitationStrength()/100)) ci.cancel();
    }

    @Inject(method="renderSurfaceOverlays",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$surface(WorldRenderContext context, CallbackInfo ci){
        if (WeatherScene.active(context.world())) ci.cancel();
    }

    @Inject(method="renderAtmosphere",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$render(WorldRenderContext context,CallbackInfo ci){
        if (WeatherScene.active(context.world()) && WeatherScene.render(context,(float)wind()/100,puddles(),puddleReflections())) ci.cancel();
    }

    @Inject(method="applyFog",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$fog(Fog original,BackgroundRenderer.FogType type,CameraSubmersionType medium,
                                    float distance,CallbackInfoReturnable<Fog> ci){
        if(original!=null && medium==CameraSubmersionType.NONE && WeatherScene.active(MinecraftClient.getInstance().world))
            ci.setReturnValue(WeatherScene.fog(original,(float)hazeDensity()/100));
    }
}

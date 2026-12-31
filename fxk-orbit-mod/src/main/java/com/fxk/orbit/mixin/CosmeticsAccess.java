package com.fxk.orbit.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets="com.fxk.clickgui.CosmeticsModule",remap=false)
public interface CosmeticsAccess {
    @Invoker(value="enabled",remap=false) static boolean orbit$enabled(){throw new AssertionError();}
    @Invoker(value="toggleEnabled",remap=false) static void orbit$toggle(){throw new AssertionError();}
}

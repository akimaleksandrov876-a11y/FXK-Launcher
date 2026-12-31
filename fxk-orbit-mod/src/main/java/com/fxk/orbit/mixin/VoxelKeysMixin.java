package com.fxk.orbit.mixin;

import com.fxk.orbit.voxel.SkinDeep;
import net.minecraft.client.Keyboard;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
abstract class VoxelKeysMixin {
    @Inject(method="onKey",at=@At("HEAD"),cancellable=true)
    private void fxkorbit$form(long window,int key,int scan,int action,int mods,CallbackInfo ci){
        if(action==GLFW.GLFW_PRESS && (mods&(GLFW.GLFW_MOD_ALT|GLFW.GLFW_MOD_CONTROL|GLFW.GLFW_MOD_SUPER))==0 && SkinDeep.press(key))ci.cancel();
    }
}

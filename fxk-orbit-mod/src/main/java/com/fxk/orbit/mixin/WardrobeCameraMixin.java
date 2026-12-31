package com.fxk.orbit.mixin;

import com.fxk.orbit.ui.Wardrobe;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class WardrobeCameraMixin {
    @Shadow protected abstract void setPos(Vec3d pos);
    @Shadow protected abstract void setRotation(float yaw,float pitch);
    @Shadow protected abstract void moveBy(float depth,float height,float side);
    @Shadow private float clipToSpace(float distance){throw new AssertionError();}

    @Inject(method="update",at=@At("TAIL"))
    private void fxkorbit$tryOn(BlockView world,Entity target,boolean third,boolean inverse,float delta,CallbackInfo ci) {
        var mc=MinecraftClient.getInstance();
        if(mc.currentScreen instanceof Wardrobe w && target==mc.player) {
            setRotation(target.getBodyYaw()+w.yaw(),w.pitch());
            setPos(target.getLerpedPos(delta).add(0,1.13,0));
            moveBy(-clipToSpace(w.distance()),0,0);
        }
    }
}

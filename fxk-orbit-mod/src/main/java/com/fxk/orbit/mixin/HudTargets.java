package com.fxk.orbit.mixin;

import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.PressableWidget;
import org.spongepowered.asm.mixin.Mixin;

// OrbitPlugin selects the methods contributed by FXKVisual after the mixins are merged.
@Mixin(value = {InGameHud.class, ChatScreen.class, TitleScreen.class, HandledScreen.class, PressableWidget.class}, priority = 100)
abstract class HudTargets {}

package com.fxk.orbit.bridge;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import org.spongepowered.asm.util.Annotations;

import java.util.List;
import java.util.Set;

/** Only touch code supplied by the indexed version of FXKVisual. */
public final class OrbitPlugin implements IMixinConfigPlugin {
    public static boolean enabled() {
        return !Boolean.getBoolean("fxk.orbit.disabled") && FabricLoader.getInstance()
                .getModContainer("fxkvisual")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString().equals("1.1.3"))
                .orElse(false);
    }

    @Override public List<String> getMixins() {
        if (!enabled()) return List.of(); // Offline launcher without the optional 147 MB download.
        return List.of("RenderTargets", "HudTargets", "GuiAccess", "ClickGuiMixin",
                "WeatherMixin", "PrecipitationMixin", "SeasonMixin", "CosmeticsAccess", "CosmeticsMixin",
                "OutfitLayerMixin", "WardrobeCameraMixin", "VoxelKeysMixin", "VoxelUseMixin", "VoxelModelMixin",
                "VoxelLanMixin", "VoxelSizeMixin", "VoxelMotionMixin", "AmbientMixin", "DebrisMixin",
                "TotemMixin", "AuraMixin", "SkyMixin", "SkyTexturesMixin", "PanoramaMixin");
    }

    @Override public void preApply(String name, ClassNode target, String mixin, IMixinInfo info) {
        if (mixin.endsWith(".RenderTargets")) target.methods.forEach(Routes::route);
    }

    @Override public void postApply(String name, ClassNode target, String mixin, IMixinInfo info) {
        if (!mixin.endsWith(".HudTargets")) return;
        for (var method : target.methods) {
            var merged = Annotations.getVisible(method, MixinMerged.class);
            if (merged == null) continue;
            String owner = Annotations.getValue(merged, "mixin");
            if (owner != null && owner.startsWith("com.fxkvisual.mixin.client.")) Routes.route(method);
        }
    }

    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> targets, Set<String> others) {}
}

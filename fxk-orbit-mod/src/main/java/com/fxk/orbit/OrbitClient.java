package com.fxk.orbit;

import com.fxk.orbit.bridge.DrawHooks;
import com.fxk.orbit.bridge.OrbitPlugin;
import com.fxk.orbit.bridge.ScreenSession;
import com.fxk.orbit.bridge.ParkBridge;
import com.fxk.orbit.weather.WeatherScene;
import com.fxk.orbit.look.Outfit;
import com.fxk.orbit.voxel.SkinDeep;
import com.fxk.orbit.effects.FxScene;
import com.fxk.orbit.effects.SkyView;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OrbitClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("fxkorbit");

    @Override public void onInitializeClient() {
        if (!OrbitPlugin.enabled()) return;
        LOG.info("FXK Orbit: renderer and ClickGUI enabled for FXKVisual 1.1.3");
        WorldRenderEvents.START.register(SkyView::start);
        WorldRenderEvents.END.register(ctx->SkyView.end());
        WorldRenderEvents.LAST.register(Outfit::render);
        SkinDeep.register();
        ParkBridge.register();
        WorldRenderEvents.LAST.register(FxScene::render);
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("fxkskins")) {
            try { com.fxk.orbit.ui.OrbitSkinsMenuScreen.install(); }
            catch (LinkageError e) { LOG.warn("Update FXK Skins to enable the Orbit gallery", e); }
        }
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            ParkBridge.shutdown();
            ScreenSession.shutdown();
            WeatherScene.shutdown();
            Outfit.shutdown();
            SkinDeep.shutdown();
            FxScene.shutdown();
            SkyView.shutdown();
            DrawHooks.shutdown();
        });
    }
}

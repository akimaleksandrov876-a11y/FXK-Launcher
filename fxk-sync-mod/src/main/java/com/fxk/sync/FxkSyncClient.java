package com.fxk.sync;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

public final class FxkSyncClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("fxksync");

    @Override
    public void onInitializeClient() {
        try {
            SyncManager.start();
            ClientLifecycleEvents.CLIENT_STOPPING.register(client -> SyncManager.stop());
        } catch (Throwable t) {
            // Sync is strictly optional: never let it break game startup.
            LOGGER.warn("[fxksync] failed to start: {}", t.toString());
        }
    }
}

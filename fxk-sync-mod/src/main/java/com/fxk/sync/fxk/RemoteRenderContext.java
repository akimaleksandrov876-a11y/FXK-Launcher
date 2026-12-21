package com.fxk.sync.fxk;

/**
 * Thread-local render context used to swap FXKVisual's static config getters to a remote user's
 * profile while their player model/cosmetics are being rendered.
 */
public final class RemoteRenderContext {
    private static final ThreadLocal<RemoteProfile> COSMETICS = new ThreadLocal<>();
    private static final ThreadLocal<RemoteProfile> ANIMATION = new ThreadLocal<>();

    private RemoteRenderContext() {
    }

    public static void setCosmetics(RemoteProfile profile) {
        if (profile == null) {
            COSMETICS.remove();
        } else {
            COSMETICS.set(profile);
        }
    }

    public static void clearCosmetics() {
        COSMETICS.remove();
    }

    public static RemoteProfile cosmetics() {
        return COSMETICS.get();
    }

    public static void setAnimation(RemoteProfile profile) {
        if (profile == null) {
            ANIMATION.remove();
        } else {
            ANIMATION.set(profile);
        }
    }

    public static void clearAnimation() {
        ANIMATION.remove();
    }

    public static RemoteProfile animation() {
        return ANIMATION.get();
    }
}

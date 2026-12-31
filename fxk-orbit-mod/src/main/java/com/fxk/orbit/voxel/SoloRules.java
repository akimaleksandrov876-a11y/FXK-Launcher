package com.fxk.orbit.voxel;

/** All signals must independently confirm the same private, local play session. */
final class SoloRules {
    private SoloRules() {}

    static boolean server(boolean running, boolean stopping, boolean singleplayer, boolean published,
                          boolean owner, int players) {
        return running && !stopping && singleplayer && !published && owner && players == 1;
    }

    static boolean client(boolean integrated, boolean localGame, boolean serverEntry, boolean sameWorld,
                          boolean connected, boolean memoryChannel, boolean privateServer) {
        return integrated && localGame && !serverEntry && sameWorld && connected && memoryChannel && privateServer;
    }

    static boolean inRange(double squaredDistance, int reach) {
        return Double.isFinite(squaredDistance) && squaredDistance >= 0 && reach > 0 && reach <= 50
                && squaredDistance <= reach * reach;
    }
}

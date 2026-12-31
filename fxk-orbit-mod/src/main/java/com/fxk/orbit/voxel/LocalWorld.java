package com.fxk.orbit.voxel;

import net.minecraft.client.MinecraftClient;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.ClientConnection;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.entity.player.PlayerEntity;

import java.util.UUID;

/** A ticket is bound to one player, connection, server and dimension. Never recreated automatically. */
final class LocalWorld {
    final ClientPlayerEntity player;
    final ClientWorld world;
    final IntegratedServer server;
    private final ClientConnection connection;
    private final RegistryKey<World> dimension;
    final UUID owner;
    private volatile boolean revoked;

    LocalWorld(MinecraftClient mc) {
        player=mc.player;world=mc.world;server=mc.getServer();
        connection=mc.getNetworkHandler().getConnection();dimension=world.getRegistryKey();owner=player.getUuid();
    }

    private static boolean privateServer(IntegratedServer server,PlayerEntity player) {
        return server!=null && SoloRules.server(server.isRunning(),server.isStopping() || server.isStopped(),
                server.isSingleplayer(),server.isRemote(),server.isHost(player.getGameProfile()),server.getCurrentPlayerCount());
    }

    static boolean allowed(MinecraftClient mc) {
        if(mc==null || mc.world==null || mc.player==null || mc.getServer()==null || !mc.isInSingleplayer())return false;
        var player=mc.player;var handler=mc.getNetworkHandler();
        if(handler==null || handler!=player.networkHandler || !player.isAlive() || player.isRemoved() || player.isSpectator())return false;
        var link=handler.getConnection();
        return link!=null && SoloRules.client(mc.isIntegratedServerRunning(),mc.isConnectedToLocalServer(),
                mc.getCurrentServerEntry()!=null,mc.world==player.getWorld() && handler.getWorld()==mc.world,
                link.isOpen(),link.isLocal(),privateServer(mc.getServer(),player));
    }

    boolean valid(MinecraftClient mc) {
        return !revoked && mc.getServer()==server && mc.player==player && mc.world==world && allowed(mc)
                && mc.getNetworkHandler().getConnection()==connection;
    }

    boolean valid(ServerPlayerEntity p) {
        return !revoked && p!=null && p.getServer()==server && server.isOnThread() && p.isAlive() && !p.isSpectator()
                && !p.isRemoved() && p.getWorld().getRegistryKey()==dimension && p.getUuid().equals(owner)
                && connection.isLocal() && connection.isOpen() && privateServer(server,p);
    }

    void revoke(){revoked=true;}

    /** Do not load chunks, cross a border, land in liquid, or materialise inside another entity. */
    static boolean safe(PlayerEntity player,Vec3d here,int reach) {
        if(here==null || !SoloRules.inRange(player.getPos().squaredDistanceTo(here),reach))return false;
        var world=player.getWorld();var pos=BlockPos.ofFloored(here);
        var body=new Box(here.x-0.31,here.y+0.002,here.z-0.31,here.x+0.31,here.y+1.83,here.z+0.31);
        if(!world.isInBuildLimit(pos.down()) || !world.isInBuildLimit(pos.up())
                || !world.isRegionLoaded(pos.add(-1,-1,-1),pos.add(1,2,1)) || !world.getWorldBorder().contains(body))return false;
        for(int dy=-1;dy<=1;dy++){
            var b=world.getBlockState(pos.up(dy));
            if(b.isIn(BlockTags.FIRE) || b.isIn(BlockTags.CAMPFIRES) || b.isOf(Blocks.MAGMA_BLOCK)
                    || b.isOf(Blocks.CACTUS) || b.isOf(Blocks.POWDER_SNOW) || b.isOf(Blocks.SWEET_BERRY_BUSH)
                    || b.isOf(Blocks.WITHER_ROSE) || b.isOf(Blocks.LAVA) || b.isOf(Blocks.POINTED_DRIPSTONE))return false;
        }
        return world.isSpaceEmpty(player,body) && !world.containsFluid(body)
                && world.getBlockCollisions(player,body.offset(0,-0.0625,0)).iterator().hasNext();
    }

    void transfer(Vec3d target,int reach,Runnable success,Runnable reject) {
        server.execute(()->{
            var host=server.getPlayerManager().getPlayer(owner);
            if(!valid(host) || host.hasVehicle() || host.isSleeping() || !safe(host,target,reach) || !valid(host)) {
                MinecraftClient.getInstance().execute(reject);return;
            }
            host.requestTeleport(target.x,target.y,target.z);host.onLanding();
            MinecraftClient.getInstance().execute(success);
        });
    }
}

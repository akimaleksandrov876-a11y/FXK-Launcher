package com.fxk.orbit.voxel;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.ui.Catalog.*;
import com.fxk.orbit.ui.Wardrobe;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Items;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import java.util.List;

import static com.fxk.orbit.bridge.OrbitSettings.*;
import static org.lwjgl.glfw.GLFW.*;

/** Client and integrated server share an explicitly activated session. Never persisted across worlds. */
public final class SkinDeep {
    enum Form { SWARM, CUBE, SLIME, BLOCK, WATER, MOB, BOAT }
    private static final EntityDimensions CUBE=dimensions(0.96f,0.96f), SLIME=dimensions(0.84f,0.55f),
            WATER=dimensions(0.93f,0.19f),BOAT=dimensions(0.98f,0.60f);
    private static volatile SkinDeep active;
    private static boolean drawingWorld;
    private static ServerPlayerEntity resized;
    private static EntityDimensions lastShape;

    final LocalWorld local;
    final VoxelScene scene=new VoxelScene();
    volatile EntityDimensions shape;
    volatile Form form=Form.SWARM;
    VoxelModel.Pixel[] disguise;
    int age,changed,impact=-100,arrival=-100;
    Vec3d target,departure;
    boolean aiming,pending;
    private boolean airborne;
    private double maxDrop;
    private int waterDelay;

    private SkinDeep(MinecraftClient mc){local=new LocalWorld(mc);}
    private static EntityDimensions dimensions(float w,float h){return EntityDimensions.changing(w,h).withEyeHeight(h*0.8f);}

    public static Feature feature(){
        return new Feature("orbit:skin-deep","Skin Deep",Category.RENDER,
                "Только закрытый одиночный мир. Рой из скина, формы и перенос. Приседание — куб, ПКМ — облик моба.",
                SkinDeep::enabled,SkinDeep::togglePower,binding("Рой","voxel.power",GLFW_KEY_V),List.of(
                status("Доступ",()->LocalWorld.allowed(MinecraftClient.getInstance())?"Закрытый одиночный мир":"Недоступно"),
                binding("Прицел / перенос","voxel.move",GLFW_KEY_J),binding("Слизень","voxel.slime",GLFW_KEY_G),
                binding("Блок / вода","voxel.block",GLFW_KEY_B),slider("Дальность переноса","voxel.range",50,3,50,ALWAYS),
                slider("Разлёт частиц","voxel.spread",55,0,100,ALWAYS),toggle("Лодка на воде","voxel.boat",true,ALWAYS),
                toggle("Облик моба по ПКМ","voxel.copy",true,ALWAYS),toggle("Подсказки","voxel.tips",true,ALWAYS)));
    }
    public static void register(){
        ClientTickEvents.START_CLIENT_TICK.register(mc->{if(active!=null && !active.local.valid(mc))shutdown();});
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            var s=active;if(s==null)return;
            if(!s.local.valid(mc) || s.local.player.hasVehicle() || s.local.player.isSleeping() || s.local.player.isGliding())shutdown();
            else if(!mc.isPaused() && !(mc.currentScreen instanceof Wardrobe))s.tick(mc);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->shutdown());
        ClientPlayConnectionEvents.JOIN.register((handler,sender,mc)->shutdown());
        ServerTickEvents.START_SERVER_TICK.register(server->{if(server instanceof IntegratedServer integrated)serverTick(integrated);});
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{
            if(resized!=null && resized.getServer()==server){resized=null;lastShape=null;}
        });
        WorldRenderEvents.START.register(ctx->drawingWorld=true);
        WorldRenderEvents.LAST.register(ctx->{
            var s=active;
            if(s==null || !s.local.valid(MinecraftClient.getInstance()) || ctx.world()!=s.local.world || inWardrobe())return;
            try{s.scene.draw(s,ctx);}catch(RuntimeException|LinkageError failure){
                OrbitClient.LOG.error("Orbit: could not draw voxel form",failure);shutdown();
            }
        });
        WorldRenderEvents.END.register(ctx->drawingWorld=false);
    }

    private static boolean inWardrobe(){return MinecraftClient.getInstance().currentScreen instanceof Wardrobe;}
    public static boolean enabled(){var s=active;return s!=null && s.local.valid(MinecraftClient.getInstance());}
    public static boolean available(){return LocalWorld.allowed(MinecraftClient.getInstance());}
    public static boolean hidePlayer(int id){
        return drawingWorld && enabled() && active.local.player.getId()==id && !inWardrobe()
                && MinecraftClient.getInstance().gameRenderer.getCamera().isThirdPerson();
    }
    public static boolean still(){return enabled() && (active.form==Form.BLOCK || active.form==Form.WATER);}
    public static void shutdown(){
        var s=active;if(s==null)return;
        s.local.revoke();active=null;
        if(s.shape!=null && !s.local.player.isRemoved())s.local.player.calculateDimensions();
        s.scene.close();
    }
    public static void publishing(IntegratedServer server){
        var s=active;if(s==null || s.local.server!=server)return;
        s.local.revoke();
        var mc=MinecraftClient.getInstance();mc.execute(()->{if(active==s)shutdown();});
    }
    public static EntityDimensions size(PlayerEntity player){
        var s=active;if(s==null || s.shape==null)return null;
        if(player instanceof ServerPlayerEntity sp)return s.local.valid(sp)?s.shape:null;
        return player==s.local.player && s.local.valid(MinecraftClient.getInstance())?s.shape:null;
    }
    private static void serverTick(IntegratedServer server){
        var s=active;
        if(s==null && resized==null)return;
        ServerPlayerEntity p=null;
        if(s!=null && s.local.server==server){
            p=server.getPlayerManager().getPlayer(s.local.owner);
            if(!s.local.valid(p))p=null;
        }
        EntityDimensions next=p==null?null:s.shape;
        if(resized!=null && (resized!=p || next==null)){
            if(!resized.isRemoved() && resized.getServer()==server)resized.calculateDimensions();
            resized=null;lastShape=null;
        }
        if(p!=null && next!=null && lastShape!=next){p.calculateDimensions();resized=p;lastShape=next;}
        if(p!=null && (s.form==Form.SLIME || s.form==Form.BOAT))p.onLanding();
    }

    private static void tip(String message){
        var mc=MinecraftClient.getInstance();
        if(mc.player!=null && flag("voxel.tips",true))mc.player.sendMessage(Text.literal("Skin Deep  ·  "+message),true);
    }
    private static void togglePower(){
        if(active!=null){shutdown();return;}
        var mc=MinecraftClient.getInstance();
        if(!LocalWorld.allowed(mc) || mc.player.hasVehicle() || mc.player.isSleeping() || mc.player.isGliding())return;
        active=new SkinDeep(mc);tip("Рой включён  ·  F5 — вид со стороны");
    }
    public static boolean press(int key){
        var mc=MinecraftClient.getInstance();
        if(key<0 || mc.currentScreen!=null || mc.getOverlay()!=null || !LocalWorld.allowed(mc))return false;
        if(key==number("voxel.power",GLFW_KEY_V,-1,348)){
            if(enabled() && active.form!=Form.SWARM)active.stand();else togglePower();return true;
        }
        if(!enabled())return false;
        var s=active;
        if(key==number("voxel.move",GLFW_KEY_J,-1,348))s.move();
        else if(key==number("voxel.slime",GLFW_KEY_G,-1,348)){
            if(s.form==Form.SLIME)s.stand();else s.change(Form.SLIME,SLIME);
        }else if(key==number("voxel.block",GLFW_KEY_B,-1,348))s.block();
        else return false;
        return true;
    }
    public static boolean cancelAim(){
        if(!enabled() || !active.aiming || active.pending)return false;
        active.aiming=false;active.target=null;tip("Перенос отменён");return true;
    }
    public static boolean interact(){
        var mc=MinecraftClient.getInstance();
        if(mc.currentScreen!=null || !LocalWorld.allowed(mc))return false;
        if(enabled() && active.form!=Form.BOAT && flag("voxel.boat",true) && mc.player.isTouchingWater() && mc.player.isSneaking()){
            active.waterDelay=14;return active.change(Form.BOAT,BOAT);
        }
        if(!enabled() || !flag("voxel.copy",true) || !(mc.crosshairTarget instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof MobEntity mob) || !mob.isAlive() || mob.isInvisible()
                || mob.getWorld()!=mc.world || mob instanceof net.minecraft.entity.boss.dragon.EnderDragonEntity)return false;
        var voxels=VoxelModel.mob(mob);
        if(voxels.length==0){tip("Нет доступной модели");return false;}
        var body=dimensions(Math.clamp(mob.getWidth(),0.25f,3f),Math.clamp(mob.getHeight(),0.3f,4f));
        if(active.change(Form.MOB,body)){active.disguise=voxels;tip(mob.getName().getString());}
        return true;
    }
    private void block(){
        if(form==Form.BLOCK || form==Form.WATER){stand();return;}
        var p=local.player;var held=p.getMainHandStack();
        if(!p.isOnGround()){tip("Сначала встаньте на землю");return;}
        if(held.isOf(Items.WATER_BUCKET)){
            if(local.world.getRegistryKey()==World.NETHER)tip("В Нижнем мире вода испаряется");
            else change(Form.WATER,WATER);
        }else if(held.getItem() instanceof BlockItem item){
            var state=item.getBlock().getDefaultState();
            if(state.hasBlockEntity()){tip("Нужен обычный блок");return;}
            var voxels=VoxelModel.block(p,state);
            if(voxels.length==0){tip("Модель блока недоступна");return;}
            var outline=state.getOutlineShape(local.world,p.getBlockPos());
            float height=outline.isEmpty()?1f:Math.clamp((float)outline.getBoundingBox().maxY,0.14f,1f);
            if(change(Form.BLOCK,dimensions(0.96f,height)))disguise=voxels;
        }else tip("Возьмите блок или ведро воды");
    }
    private void stand(){if(!change(Form.SWARM,null))tip("Недостаточно места, чтобы встать");}
    private boolean change(Form next,EntityDimensions dimensions){
        if(pending || !local.valid(MinecraftClient.getInstance()))return false;
        var p=local.player;float w=dimensions==null?0.6f:dimensions.width(),h=dimensions==null?1.8f:dimensions.height();
        var body=Box.of(p.getPos().add(0,h*0.5,0),w,h,w).contract(0.001);
        if(!local.world.isSpaceEmpty(p,body))return false;
        target=null;aiming=false;disguise=null;form=next;shape=dimensions;changed=age;
        p.calculateDimensions();
        return true;
    }
    private int reach(){return number("voxel.range",50,3,50);}
    private Vec3d aim(){
        var p=local.player;int limit=reach();var hit=p.raycast(limit,1,false);
        if(!(hit instanceof BlockHitResult block) || hit.getType()!=HitResult.Type.BLOCK)return null;
        var side=block.getSide();var pos=block.getBlockPos();
        Vec3d goal=side==net.minecraft.util.math.Direction.UP?new Vec3d(pos.getX()+0.5,hit.getPos().y,pos.getZ()+0.5):
                Vec3d.ofBottomCenter(pos.offset(side));
        return LocalWorld.safe(p,goal,limit)?goal:null;
    }
    private void move(){
        if(form!=Form.SWARM || pending || !local.player.isOnGround()){tip("Нужен рой на земле");return;}
        target=aim();
        if(!aiming){aiming=true;tip("Повторите для переноса  ·  ЛКМ — отмена");return;}
        if(target==null){tip("Выберите свободную площадку в пределах "+reach()+" блоков");return;}
        pending=true;aiming=false;var origin=local.player.getPos();
        local.transfer(target,reach(),()->{
            if(active!=this || !local.valid(MinecraftClient.getInstance()))return;
            pending=false;target=null;arrival=age;departure=origin;
        },()->{if(active==this){pending=false;target=null;tip("Точка назначения недоступна");}});
    }
    private void tick(MinecraftClient mc){
        age++;var p=local.player;
        if(aiming)target=aim();
        if(!p.isOnGround()){airborne=true;maxDrop=Math.max(maxDrop,p.fallDistance);}
        else if(airborne){if(maxDrop>1.4)impact=age;airborne=false;maxDrop=0;}
        if(p.hurtTime>0 && age-impact>8)impact=age;
        if(waterDelay>0)waterDelay--;
        var v=p.getVelocity();boolean sneak=mc.options.sneakKey.isPressed();
        boolean wet=p.isTouchingWater() || local.world.isWater(BlockPos.ofFloored(p.getPos().add(0,-0.16,0)));
        switch(form){
            case SWARM -> {
                if(sneak)change(Form.CUBE,CUBE);
                else if(wet && flag("voxel.boat",true))change(Form.BOAT,BOAT);
            }
            case CUBE -> {if(!sneak)change(Form.SWARM,null);}
            case SLIME -> {
                p.onLanding();boolean forward=mc.options.forwardKey.isPressed();
                if(!sneak && p.horizontalCollision)p.setVelocity(v.x,forward?0.26:0.05,v.z);
                else if(!sneak && !p.isOnGround() && (p.verticalCollision || !local.world.isSpaceEmpty(p,p.getBoundingBox().offset(0,0.11,0))))
                    p.setVelocity(v.x,0.11,v.z);
            }
            case WATER,BLOCK -> p.setVelocity(0,Math.min(0,v.y),0);
            case BOAT -> {
                if(sneak && waterDelay==0){shutdown();return;}
                if(!wet || !flag("voxel.boat",true)){change(Form.SWARM,null);return;}
                p.onLanding();var water=BlockPos.ofFloored(p.getPos().add(0,-0.16,0));
                double surface=water.getY()+local.world.getFluidState(water).getHeight(local.world,water);
                double lift=Math.clamp((surface-p.getY())*0.5+0.04,-0.14,0.24);
                if(p.horizontalCollision)lift=0.33;
                var direction=Vec3d.fromPolar(0,p.getYaw());
                double thrust=mc.options.forwardKey.isPressed()?0.064:0;
                p.setVelocity(Math.clamp(v.x+direction.x*thrust,-0.36,0.36),lift,Math.clamp(v.z+direction.z*thrust,-0.36,0.36));
            }
            default -> {}
        }
    }
}

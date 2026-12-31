package com.fxk.orbit.effects;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.gpu.SceneBatch;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.SplittableRandom;

import static com.fxk.orbit.bridge.OrbitSettings.*;
import static com.fxk.orbit.gpu.SceneBatch.*;
import static net.minecraft.util.math.MathHelper.*;

/** The three original Fabric callbacks feed one world-space, depth-tested translucent pass. */
public final class FxScene {
    private static final ParticlePool air=new ParticlePool(180),shards=new ParticlePool(512);
    private static final Burst[] bursts=new Burst[16];
    private static final SplittableRandom random=new SplittableRandom();
    private static final org.joml.FrustumIntersection visible=new org.joml.FrustumIntersection();
    private static final org.joml.Matrix4f matrix=new org.joml.Matrix4f();
    private static final BlockPos.Mutable check=new BlockPos.Mutable();
    private static final int[] LEAVES={0xa9d957,0xfabe4a,0xbcda82,0x5fa951,0xe46d32};
    private static final int[] LIGHTS={0xffd566,0xfff49d,0xbaff6e,0xfcbd54};
    private static final int[] BLOOM={0xff86b5,0xffb8d5,0xffdbdc,0xf977ad,0xfde7ff};
    private static final int[] STARS={0xafebff,0xddd0ff,0x9ac4ff,0xf9fdff};
    private static final int[] SHARDS={0xf6f2dd,0xc6bba8,0x997468,0xe69f77,0xffddab};
    private static final int BUG=20,DUST=21,SHARD=22;
    private static ClientWorld world;
    private static SceneBatch batch;
    private static int burstCount,ambient=-1,clock;
    private static float size=1;
    private static boolean failed;

    private FxScene(){}
    public static boolean usable(){return !failed;}
    private static boolean ready(MinecraftClient mc){
        if(world!=mc.world){air.clear();shards.clear();burstCount=clock=0;ambient=-1;world=mc.world;}
        return world!=null && mc.player!=null;
    }
    private static float rnd(){return random.nextFloat();}
    private static int pick(int[] palette){return palette[random.nextInt(palette.length)];}
    static int rgba(int rgb,float alpha){return Math.round(Math.clamp(alpha,0,1)*255)<<24|(rgb&0xffffff);}

    public static void ambient(MinecraftClient mc,boolean enabled,int mode,int density,float speed,float scale){
        if(!ready(mc) || !enabled){air.clear();return;}
        if(mc.isPaused())return;
        size=scale;
        if(ambient!=mode){air.clear();ambient=mode;}
        var player=mc.player.getPos();clock++;
        while(air.size>density)air.remove(air.size-1);
        for(int i=air.size-1;i>=0;i--){
            var p=air.get(i);
            if(++p.age>=p.life || player.squaredDistanceTo(p.x,p.y,p.z)>360){air.remove(i);continue;}
            if(p.landed)continue;
            float phase=p.phase+p.age*speed*0.063f;
            boolean flutter=p.kind==LEAF || p.kind==PETAL;
            float drift=flutter?0.034f:0.015f;
            p.vx=(drift*sin(phase)+0.009f*cos(clock*0.012f))*speed;
            p.vz=drift*cos(phase*0.76f)*speed;
            p.vy=speed*switch(p.kind){
                case LEAF,PETAL -> -0.047f+0.025f*sin(phase*1.2f);
                case FLAKE -> -0.036f+0.009f*sin(phase);
                case BUG -> 0.024f*cos(phase*0.63f);
                default -> 0.009f+0.012f*sin(phase);
            };
            p.move();
            if(!world.isAir(check.set(p.x,p.y,p.z))){
                p.x=p.oldX;p.y=p.oldY;p.z=p.oldZ;
                p.landed=true;p.life=Math.min(p.age+15,p.life);
            }
        }
        for(int n=0;n<Math.max(4,density/9) && air.size<density;n++){
            int kind=switch(mode){case 1->FLAKE;case 2->PETAL;case 3->BUG;case 4->STAR;case 5->DUST;default->LEAF;};
            boolean down=kind==LEAF || kind==FLAKE || kind==PETAL;
            float angle=rnd()*TAU,range=1.2f+12*rnd();
            double x=player.x+cos(angle)*range,z=player.z+sin(angle)*range;
            double y=player.y+(down?0.5f+8*rnd():0.13f+rnd()*(kind==BUG?3:5));
            if(!world.isAir(check.set(x,y,z)))continue;
            int rgb=switch(kind){case LEAF->pick(LEAVES);case PETAL->pick(BLOOM);case BUG,DUST->pick(LIGHTS);default->pick(STARS);};
            air.add().start(x,y,z,0,0,0,kind,rgb,90+random.nextInt(145),rnd()*TAU,0.023f+rnd()*0.078f,0.073f+rnd()*0.067f);
        }
    }

    public static void hit(Entity target,Vec3d player,Vec3d origin,int count,boolean petals){
        if(!ready(MinecraftClient.getInstance()) || target.getWorld()!=world)return;
        Vec3d away=origin.subtract(player).multiply(1,0,1).normalize();
        for(int i=0;i<count;i++){
            float a=i*2.39996f+rnd()*0.37f,s=sin(a),c=cos(a),v=0.07f+0.14f*rnd();
            float radius=target.getWidth()*(0.13f+0.28f*rnd());
            int type=petals?PETAL:i%4==0?STAR:SHARD;
            shards.add().start(origin.x+c*radius,origin.y+(rnd()-0.5f)*target.getHeight()*0.38f,origin.z+s*radius,
                    c*v+(float)away.x*0.026f,0.06f+0.15f*rnd(),s*v+(float)away.z*0.026f,
                    type,petals?pick(BLOOM):pick(SHARDS),19+random.nextInt(16),a,rnd()*0.51f,0.042f+rnd()*0.06f);
        }
    }

    public static void debris(MinecraftClient mc,boolean enabled,boolean petals,float gravity){
        if(!ready(mc) || !enabled){shards.clear();return;}
        if(mc.isPaused())return;
        for(int i=shards.size-1;i>=0;i--){
            var p=shards.get(i);
            if(++p.age>=p.life || petals!=(p.kind==PETAL)){shards.remove(i);continue;}
            p.vx*=0.92f;p.vz*=0.92f;p.vy=Math.max(petals?-0.061f:-0.55f,p.vy-gravity*(petals?0.52f:1));
            if(petals)p.vx+=sin(p.phase+p.age*0.28f)*0.014f;
            p.move();
            if(!world.isAir(check.set(p.x,p.y,p.z)) && !world.getBlockState(check).getCollisionShape(world,check).isEmpty()){
                p.x=p.oldX;p.y=p.oldY;p.z=p.oldZ;p.vy=Math.abs(p.vy)*0.38f;p.vx*=0.5f;p.vz*=0.5f;
                p.life=Math.min(p.age+9,p.life);
            }
        }
    }

    public static void burst(Vec3d center,int mode){
        if(center==null || !ready(MinecraftClient.getInstance()))return;
        if(burstCount==bursts.length)System.arraycopy(bursts,1,bursts,0,--burstCount);
        bursts[burstCount++]=new Burst(center,mode==0?random.nextInt(6):mode-1);
    }
    public static void tickBursts(MinecraftClient mc,boolean enabled){
        if(!ready(mc) || !enabled){burstCount=0;return;}
        if(mc.isPaused())return;
        for(int i=burstCount-1;i>=0;i--)if(bursts[i].expired())bursts[i]=bursts[--burstCount];
    }

    public static void render(WorldRenderContext ctx){
        if(failed || world==null || world!=ctx.world() || air.size+shards.size+burstCount==0)return;
        try{
            if(batch==null)batch=new SceneBatch();
            var cam=ctx.camera();var eye=cam.getPos();float partial=ctx.tickCounter().getTickDelta(false);
            batch.begin(ctx.projectionMatrix(),ctx.positionMatrix(),cam.getRotation());
            visible.set(ctx.projectionMatrix().mul(ctx.positionMatrix(),matrix));
            boolean trails=flag("particles.trails",true);
            particles(air,eye,partial,size,trails);
            particles(shards,eye,partial,1,trails);
            for(int i=0;i<burstCount;i++)bursts[i].draw(batch,eye,partial);
            batch.transparent((clock+partial)*0.05f);
        }catch(RuntimeException|LinkageError e){
            failed=true;OrbitClient.LOG.error("Orbit: switching to FXK particles",e);shutdown();
        }
    }

    private static void particles(ParticlePool pool,Vec3d eye,float dt,float scale,boolean trails){
        int count=pool.sort(eye.x,eye.y,eye.z,50);
        for(int i=0;i<count;i++){
            var p=pool.visible(i);
            float x=(float)(lerp(dt,p.oldX,p.x)-eye.x),y=(float)(lerp(dt,p.oldY,p.y)-eye.y),z=(float)(lerp(dt,p.oldZ,p.z)-eye.z);
            float r=Math.min(p.radius*scale,0.060f*(float)Math.sqrt(p.dist));
            if(!visible.testSphere(x,y,z,r*4+(pool==shards?1:0)))continue;
            float fade=p.fade(dt)*Math.min(1,(float)p.dist*0.47f);
            float spin=p.phase+(p.age+dt)*p.spin;
            switch(p.kind){
                case PETAL,LEAF,FLAKE -> {
                    if(p.kind==PETAL)batch.sprite(GLOW,x,y,z,r*2.4f,0,rgba(p.color,fade*0.27f));
                    batch.sprite(p.kind,x,y,z,r,spin,rgba(p.color,fade*0.98f));
                }
                case SHARD -> {
                    if(trails)batch.beam(x,y,z,x-p.vx*2,y-p.vy*2,z-p.vz*2,r*0.55f,rgba(p.color,fade),rgba(p.color,0));
                    batch.sprite(SPLINTER,x,y,z,r,spin,rgba(p.color,fade));
                }
                default -> {
                    float pulse=fade*(0.65f+0.35f*sin(spin*1.8f));
                    if(p.kind==DUST)r*=0.48f;
                    if(trails && (p.kind==BUG || pool==shards))batch.beam(x,y,z,x-p.vx*4,y-p.vy*4,z-p.vz*4,r*0.43f,rgba(p.color,pulse*0.92f),rgba(p.color,0));
                    batch.sprite(GLOW,x,y,z,r*3.6f,0,rgba(p.color,pulse*0.54f));
                    batch.sprite(p.kind==STAR?STAR:EMBER,x,y,z,p.kind==STAR?r*1.75f:r*0.58f,spin,rgba(0xfffff3,fade));
                }
            }
        }
    }
    public static void shutdown(){
        world=null;air.clear();shards.clear();burstCount=0;
        if(batch!=null)batch.close();batch=null;
    }
}

package com.fxk.orbit.weather;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.gpu.SceneBatch;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Fog;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Random;
import java.util.UUID;

import static com.fxk.orbit.bridge.OrbitSettings.*;
import static com.fxk.orbit.gpu.SceneBatch.*;
import static com.fxk.orbit.weather.Weather.*;

/** The original module owns the settings and Fabric callbacks; one pass owns the visible weather. */
public final class WeatherScene {
    private static final Random random=new Random();
    private static final BlockPos.Mutable pos=new BlockPos.Mutable();
    private static final class Column {
        int x,z,refresh=-1;
        float y;
        boolean flat,water;
    }
    private static final Column[] heights=new Column[64*64];
    private record Mark(double x,double y,double z,float yaw,int tick) {}
    private static final HashMap<UUID,Mark> previous=new HashMap<>();
    private static final ArrayDeque<Mark> steps=new ArrayDeque<>();
    private static SceneBatch batch;
    private static ClientWorld world;
    private static Weather mode;
    private static volatile boolean autumn;
    private static boolean failed;
    private static float strength,daylight;
    private static int ticks,soundIn,thunderIn,flash,boltSeed;
    private static Vec3d strike;

    private WeatherScene() {}
    public static boolean active(World w){return !failed && world!=null && world==w;}
    public static boolean autumn(){return autumn;}

    static int hash(int x,int z){
        int n=x*0x6d2b79f5+z*0x1b873593;
        n=(n^(n>>>16))*0x7feb352d;
        n=(n^(n>>>15))*0x846ca68b;
        return n^(n>>>16);
    }
    static float unit(int n){return (n&65535)/65536f;}
    private static float sin(double a){return (float)Math.sin(a);}
    private static float sat(float n){return Math.clamp(n,0f,1f);}
    private static int color(int rgb,float alpha){return (rgb&0xffffff)|(Math.round(sat(alpha)*255)<<24);}
    private static int dim(int rgb,float light){
        return Math.round(((rgb>>16)&255)*light)<<16 | Math.round(((rgb>>8)&255)*light)<<8 | Math.round((rgb&255)*light);
    }
    public static int leaves(BlockPos p){return leafColor(unit(hash(p.getX()>>2,p.getZ()>>2)));}
    private static int leafColor(float t){return t<0.25f?0xfda83b:t<0.50f?0xdd5522:t<0.8f?0xf17e23:0xf9cf58;}

    private static Column column(int x,int z){
        int slot=(x&63)+((z&63)<<6);
        Column c=heights[slot];
        if(c==null) heights[slot]=c=new Column();
        if(c.x==x && c.z==z && c.refresh>ticks) return c;
        c.refresh=ticks+5+(slot%5);c.x=x;c.z=z;c.flat=c.water=false;
        c.y=Float.POSITIVE_INFINITY;
        if(!world.isChunkLoaded(x>>4,z>>4)) return c;
        int top=world.getTopY(Heightmap.Type.MOTION_BLOCKING,x,z);
        pos.set(x,top-1,z);
        var state=world.getBlockState(pos);
        var fluid=state.getFluidState();
        c.y=top;
        if(!fluid.isEmpty()) {
            c.water=fluid.isIn(FluidTags.WATER);
            c.y=top-1+fluid.getHeight(world,pos);
        } else {
            var shape=state.getCollisionShape(world,pos);
            if(!shape.isEmpty()) {
                double max=shape.getMax(Direction.Axis.Y);
                c.y=(float)(top-1+max);
                c.flat=shape.getMin(Direction.Axis.X)==0 && shape.getMax(Direction.Axis.X)==1
                        && shape.getMin(Direction.Axis.Z)==0 && shape.getMax(Direction.Axis.Z)==1
                        && shape.getBoundingBoxes().size()==1 && (mode.frozen() || !state.isIn(BlockTags.LEAVES));
            }
        }
        return c;
    }

    public static boolean tick(MinecraftClient client,boolean enabled,Weather next,float amount){
        ClientWorld w=enabled && !failed && client.player!=null ? client.world : null;
        if(w!=world || (w!=null && next!=mode)) {
            boolean reload=autumn;
            world=w;mode=next;autumn=w!=null && next==AUTUMN;
            previous.clear();steps.clear();java.util.Arrays.fill(heights,null);
            strike=null;flash=0;soundIn=0;thunderIn=20;
            if (reload!=autumn && client.world!=null) client.worldRenderer.reload();
        }
        if(failed || w==null || client.isPaused()) return !failed;
        ticks++;strength=amount;
        daylight=0.30f+0.70f*sat(w.getSkyBrightness(1)*1.32f);
        if(strength<=0){flash=0;return true;}
        var camera=client.gameRenderer.getCamera();
        var eye=camera.getPos();
        boolean sheltered=eye.y<column(MathHelper.floor(eye.x),MathHelper.floor(eye.z)).y;
        float volume=number("weather.volume",65,0,100)*0.01f*strength*(sheltered?0.26f:1f);
        if(--soundIn<=0){
            soundIn=switch(mode){case RAIN,STORM->4+random.nextInt(6);case BLIZZARD->29;case HALLOWEEN->123;default->46;};
            if(volume>0) {
                var effect=switch(mode){
                    case RAIN,STORM -> sheltered? SoundEvents.WEATHER_RAIN_ABOVE:SoundEvents.WEATHER_RAIN;
                    case SNOW -> SoundEvents.BLOCK_POWDER_SNOW_STEP;
                    case BLIZZARD -> SoundEvents.ENTITY_BREEZE_WIND_BURST.value();
                    case AUTUMN -> SoundEvents.BLOCK_CHERRY_LEAVES_STEP;
                    case HALLOWEEN -> SoundEvents.ENTITY_PHANTOM_AMBIENT;
                };
                w.playSound(eye.x+random.nextGaussian()*2,eye.y+1,eye.z+random.nextGaussian()*2,effect,
                        SoundCategory.WEATHER,volume*(mode.wet()?0.45f:0.28f),0.61f+random.nextFloat()*0.25f,false);
            }
        }
        if(flash>0)flash--;
        int frequency=number("weather.lightning",42,0,100);
        if(mode==STORM && frequency>0 && --thunderIn<=0) {
            double a=Math.toRadians(camera.getYaw())+random.nextDouble(-0.61,0.61), distance=13+random.nextFloat()*11;
            double x=eye.x-Math.sin(a)*distance,z=eye.z+Math.cos(a)*distance;
            float y=column(MathHelper.floor(x),MathHelper.floor(z)).y;
            thunderIn=28+(100-frequency)*2+random.nextInt(90);
            if(Float.isFinite(y)) {
                strike=new Vec3d(x,y,z);flash=13;boltSeed=random.nextInt();
                if(!client.options.getHideLightningFlashes().getValue()) w.setLightningTicksLeft(2);
                if(volume>0) w.playSound(x,y,z,SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER,SoundCategory.WEATHER,volume*4,0.86f,true);
            }
        }
        int lifetime=mode.frozen()?420:17;
        while(!steps.isEmpty() && ticks-steps.getFirst().tick>=lifetime)steps.removeFirst();
        if(mode.frozen() || mode.wet()) {
            if(ticks%80==0) previous.values().removeIf(v->ticks-v.tick>500);
            for(var player:w.getPlayers()) {
                if(!player.isOnGround() || player.isSpectator() || player.isInvisible() || player.squaredDistanceTo(eye)>400)continue;
                var point=player.getPos();var last=previous.get(player.getUuid());
                double dx=last==null?0:point.x-last.x, dz=last==null?0:point.z-last.z;
                if(last!=null && dx*dx+dz*dz<0.19) continue;
                float heading=(float)Math.atan2(-dx,dz);
                var mark=new Mark(point.x,point.y,point.z,heading,ticks);
                previous.put(player.getUuid(),mark);
                if(last==null || dx*dx+dz*dz>4) continue;
                var c=column(MathHelper.floor(point.x),MathHelper.floor(point.z));
                if(c.flat && Math.abs(point.y-c.y)<0.11f){
                    double side=steps.size()%2==0?0.115:-0.115;
                    steps.add(new Mark(point.x+Math.cos(heading)*side,c.y,point.z+Math.sin(heading)*side,heading,ticks));
                    if(steps.size()>128) steps.removeFirst();
                }
            }
        }
        return true;
    }

    public static Fog fog(Fog original,float density) {
        float amount=density*(0.36f+0.64f*strength);
        if(mode==BLIZZARD) amount=Math.max(amount,strength*0.98f);
        if(amount<0.001f) return original;
        float range=switch(mode){case STORM->23;case BLIZZARD->10;case HALLOWEEN->24;case AUTUMN->60;default->36;};
        float end=Math.min(original.end(),MathHelper.lerp(amount,Math.min(152,original.end()),range));
        float start=Math.min(original.start(),MathHelper.lerp(amount,0.64f,0.09f)*end);
        int rgb=dim(mode.haze,daylight);
        float mix=Math.min(1,amount*(mode==HALLOWEEN?1.84f:1.11f));
        return new Fog(start,end,original.shape(),MathHelper.lerp(mix,original.red(),(rgb>>16&255)/255f),
                MathHelper.lerp(mix,original.green(),(rgb>>8&255)/255f),MathHelper.lerp(mix,original.blue(),(rgb&255)/255f),original.alpha());
    }

    public static boolean render(WorldRenderContext context,float wind,boolean pools,boolean reflections) {
        if(strength==0 || context.camera().getSubmersionType()!=CameraSubmersionType.NONE) return true;
        try {
            if(batch==null) batch=new SceneBatch();
            float partial=context.tickCounter().getTickDelta(false);
            float time=(ticks+partial)*0.05f;
            Vec3d eye=context.camera().getPos();
            batch.begin(context.projectionMatrix(),context.positionMatrix(),context.camera().getRotation());
            if(flag("weather.clouds",true)) {
                batch.quad(CLOUDS,0,0,0,1,0,0,0,1,0,color(dim(mode.cloud,daylight),mode==AUTUMN?0.57f:0.99f));
            }
            boolean ripple=flag("weather.ripples",true);
            int cx=MathHelper.floor(eye.x),cz=MathHelper.floor(eye.z);
            int radius=19;
            for(int dz=-radius;dz<=radius;dz++)for(int dx=-radius;dx<=radius;dx++) {
                if(dx*dx+dz*dz>radius*radius)continue;
                int x=cx+dx,z=cz+dz;
                float u=(float)(x-eye.x)+0.5f,v=(float)(z-eye.z)+0.5f;
                float fade=sat((radius-(float)Math.sqrt(u*u+v*v))/5);
                if(fade<=0)continue;
                Column c=column(x,z);
                float y=(float)(c.y-eye.y);
                int seed=hash(x,z);
                if(y<0 && y>-22 && (c.flat || c.water)) surface(c,u,y+0.005f,v,seed,fade,time,pools,ripple);
                precipitation(eye,x,z,seed,fade,time,wind);
            }
            if((mode.frozen() && flag("weather.tracks",true)) || (mode.wet() && pools && ripple)) {
                for(Mark m:steps) {
                    float x=(float)(m.x-eye.x),y=(float)(m.y-eye.y)+0.009f,z=(float)(m.z-eye.z);
                    if(mode.frozen()) batch.ground(PRINT,x,y,z,0.124f,0.205f,m.yaw,color(0x54667c,(1-(ticks-m.tick+partial)/420f)*0.88f));
                    else {
                        float age=(ticks-m.tick+partial)/17f;
                        batch.ground(RING,x,y,z,age*0.62f,age*0.62f,0,color(0xc3e3ff,(1-age)*0.77f));
                    }
                }
            }
            if(mode==STORM && flash>0 && strike!=null) bolt(eye);
            batch.draw(time,strength,wind,mode.ordinal(),(float)(eye.x%65536),(float)(eye.z%65536),dim(mode.haze,daylight),mode.wet() && pools && reflections);
            return true;
        } catch(RuntimeException | LinkageError ex) {
            failed=true;OrbitClient.LOG.error("Orbit: switching to FXK weather",ex);return false;
        }
    }

    private static void surface(Column c,float x,float y,float z,int seed,float fade,float time,boolean pools,boolean ripples){
        if(mode.frozen() && c.flat) {
            batch.ground(SceneBatch.SNOW,x,y,z,0.5f,0.5f,0,color(dim(0xe3f1ff,daylight),fade*0.94f));
        } else if(mode.wet()) {
            if(pools && c.flat)batch.ground(PUDDLE,x,y,z,0.5f,0.5f,0,color(0xffffff,fade*sat(strength*3)));
            float a=unit(seed),b=unit(seed>>>16);
            float life=time*(0.82f+0.77f*b)+a*111;
            life-=Math.floor(life);
            if(ripples && (c.water || pools) && a<strength*0.86f && life<0.74f) {
                float r=0.045f+life*0.28f;
                batch.ground(RING,x+b*0.55f-0.275f,y+0.004f,z+(unit(seed>>7)-0.5f)*0.56f,r,r,0,
                        color(0xc6e9ff,(0.74f-life)*0.64f*fade));
            }
        } else if(mode==AUTUMN && unit(seed)<strength*0.9f) {
            float a=unit(seed>>10),b=unit(seed>>>16);
            batch.ground(LEAF,x+0.6f*(a-0.5f),y,z+0.6f*(b-0.5f),0.13f,0.18f,6*a,color(dim(leafColor(b),daylight),fade));
        }
    }

    private static void precipitation(Vec3d eye,int x,int z,int seed,float fade,float time,float wind) {
        boolean rain=mode.wet(),blizzard=mode==BLIZZARD;
        float amount=strength*(rain?5.5f:blizzard?7.2f:mode==AUTUMN?1.25f:mode==HALLOWEEN?1.7f:2.9f);
        float gust=wind*(0.86f+0.14f*sin(time*1.23));
        for(int i=0;i<amount;i++) {
            int key=hash(seed,i+55);
            float a=unit(key),b=unit(key>>>16),s=unit(hash(key,13));
            if(i+s>=amount) continue;
            float speed=rain?13+6*a:blizzard?4.5f+2*a:1.05f+1.54f*a;
            float t=s*18f-time*speed;
            float phase=t-18f*(float)Math.floor((t-(eye.y-6))/18f);
            float y=(float)(phase-eye.y);
            float alpha=fade*sat((12-y)*0.4f)*sat((y+6)*0.55f);
            float slant=rain?gust*0.32f:blizzard?0.46f+gust*0.8f:gust*0.47f;
            float height=phase-column(x,z).y;
            if (!Float.isFinite(height))continue;
            float drift=height*slant/(1+Math.abs(height)*0.13f);
            float xo=a-drift,zo=b-drift*0.45f;
            if(!rain) {xo+=sin(time*1.54+s*62)*0.45f;zo+=sin(time+a*48)*0.38f;}
            // Wrap the emission plane, then query the column actually occupied by the particle.
            int bx=x+MathHelper.floor(xo),bz=z+MathHelper.floor(zo);
            float u=(float)(x-eye.x)+xo,v=(float)(z-eye.z)+zo;
            float floor=(float)(column(bx,bz).y-eye.y);
            float d=(float)Math.sqrt(u*u+v*v+y*y);
            if(d>19 || d<0.36f)continue;
            alpha*=sat((d-0.36f)*1.66f)*sat((19-d)*0.18f);
            if(rain) {
                float top=y+0.33f+a*0.43f;
                if(top<=floor)continue;
                float bottom=Math.max(y,floor),len=top-bottom;
                float width=0.007f+Math.min(d,15)*0.0015f;
                int rgb=mode==STORM?0xb7d7ff:0xd0e6ff;
                batch.beam(u,bottom,v,u-len*slant,top,v-len*slant*0.45f,width,
                        color(rgb,alpha*(0.36f+0.35f*b)),color(rgb,0));
                if(y<=floor && len>0.10f)batch.sprite(EMBER,u,bottom+0.045f,v,0.045f,0,color(rgb,0.6f*alpha));
            } else if(y>floor+0.024f) {
                float angle=time*(a-0.44f)*2.2f+s*6.28f;
                if(mode==AUTUMN) batch.sprite(LEAF,u,y,v,0.064f+0.106f*b,angle,color(leafColor(b),alpha*0.96f));
                else if(mode==HALLOWEEN) {
                    int rgb=b<0.78f?0xff772e:0xe780ff;
                    batch.sprite(GLOW,u,y,v,0.24f,angle,color(rgb,alpha*0.61f));
                    batch.sprite(EMBER,u,y,v,0.038f+0.048f*a,angle,color(rgb,alpha));
                } else {
                    float size=0.029f+b*0.068f;
                    batch.sprite(i%3==0?FLAKE:EMBER,u,y,v,size,angle,color(0xf3fbff,alpha*0.95f));
                    if(b>0.72f)batch.sprite(GLOW,u,y,v,size*1.65f,angle,color(0xc9edff,alpha*0.28f));
                }
            }
        }
    }

    private static void bolt(Vec3d eye){
        float x=(float)(strike.x-eye.x),y=(float)(strike.y-eye.y),z=(float)(strike.z-eye.z);
        float intensity=sat(flash/6f)*(flash==10?0.36f:1);
        int beam=color(0xf3faff,intensity),glow=color(0x93aeff,intensity*0.58f);
        for(int i=0;i<43;i++){
            int h=hash(boltSeed,i);
            float nx=x+unit(h)*1.66f-0.83f,ny=y+1,nz=z+unit(h>>>16)*1.48f-0.74f;
            batch.beam(x,y,z,nx,ny,nz,0.59f,glow,glow);
            batch.beam(x,y,z,nx,ny,nz,0.135f,beam,beam);
            batch.sprite(GLOW,x,y,z,1.85f,0,color(0xa4b4ff,0.20f*intensity));
            if(i%5==4)batch.beam(x,y,z,x+unit(h)*10-5,y-4.5f,z+1,0.058f,beam,0x00b7dfff);
            x=nx;y=ny;z=nz;
        }
    }

    public static void shutdown(){if(batch!=null)batch.close();batch=null;world=null;}
}

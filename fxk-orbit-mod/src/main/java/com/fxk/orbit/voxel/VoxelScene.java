package com.fxk.orbit.voxel;

import com.fxk.orbit.gpu.SceneBatch;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import static com.fxk.orbit.bridge.OrbitSettings.number;
import static com.fxk.orbit.gpu.SceneBatch.*;
import static com.fxk.orbit.voxel.SkinDeep.Form.*;

/** Poses are interpolated in player space, then emitted relative to the active camera. */
final class VoxelScene {
    private VoxelModel.Pixel[] skin;
    private Identifier texture;
    private int gear;
    private SceneBatch batch;
    private float x,y,z,r;
    private int color;

    void draw(SkinDeep s, WorldRenderContext ctx) {
        var p=s.local.player;var cam=ctx.camera();
        if(cam.getFocusedEntity()!=p || p.isInvisible())return;
        float sub=ctx.tickCounter().getTickDelta(false);
        float time=s.age+sub;
        if(!cam.isThirdPerson() && s.target==null && time-s.arrival>15)return;
        if(batch==null)batch=new SceneBatch();
        var id=p.getSkinTextures().texture();
        if(skin==null || !id.equals(texture) || (s.age%8==0 && gear!=VoxelModel.gear(p))){
            skin=VoxelModel.body(p);texture=id;gear=VoxelModel.gear(p);
        }
        var eye=cam.getPos();var origin=p.getLerpedPos(sub).subtract(eye);
        float yaw=s.form==BLOCK?0:MathHelper.lerpAngleDegrees(sub,p.prevBodyYaw,p.bodyYaw)*MathHelper.RADIANS_PER_DEGREE;
        float c=MathHelper.cos(yaw),d=MathHelper.sin(yaw);
        float head=(MathHelper.lerpAngleDegrees(sub,p.prevHeadYaw,p.headYaw)*MathHelper.RADIANS_PER_DEGREE-yaw);
        float hc=MathHelper.cos(head),hd=MathHelper.sin(head);
        float walk=Math.min(1,(float)p.getVelocity().horizontalLength()*6);
        float stride=walk*MathHelper.sin(time*0.68f);
        float burst=Math.max(0,1-(time-s.impact)/14);
        float wave=Math.max(0,1-(time-s.changed)/14);
        float scatter=number("voxel.spread",55,0,100)*0.01f;
        float flight=Math.clamp((time-s.arrival)/12,0,1);
        var from=s.departure==null?origin:s.departure.subtract(eye);
        int light=141+Math.min(115,s.local.world.getLightLevel(p.getBlockPos().up())*8);
        batch.begin(ctx.projectionMatrix(),ctx.positionMatrix(),cam.getRotation());
        var points=s.disguise==null?skin:s.disguise;
        if(cam.isThirdPerson() || flight<1)for(int i=0;i<points.length;i++){
            var pixel=points[i];var source=skin[i%skin.length];
            x=pixel.x();y=pixel.y();z=pixel.z();color=pixel.color();r=0.0296f;
            float phase=time*0.12f+2.39996f*i;
            float a=MathHelper.sin(phase),b=MathHelper.cos(phase),e=MathHelper.sin(phase*1.371f);
            switch(s.form){
                case SWARM -> {
                    int part=pixel.part()&7;
                    if(part==0){float old=x;x=hc*x-hd*z;z=hd*old+hc*z;}
                    if(part>=2){
                        float pivot=part<=3?1.32f:0.70f;
                        float swing=stride*(part==2 || part==5?0.69f:-0.69f);
                        if(part==2)swing-=MathHelper.sin(p.getHandSwingProgress(sub)*(float)Math.PI)*1.45f;
                        float cosine=MathHelper.cos(swing),sine=MathHelper.sin(swing),dy=y-pivot;
                        y=pivot+dy*cosine-z*sine;z=dy*sine+z*cosine;
                    }
                    float speed=walk*(i%11==0?0.74f:0.02f);
                    float drift=(0.019f+0.041f*MathHelper.sin(phase*0.344f)+speed*0.24f)*scatter;
                    if(i%13==0)drift+=0.14f*scatter;
                    x+=a*drift;z+=b*drift-speed;y+=e*drift;
                    if(!p.isOnGround())y+=Math.clamp((float)p.getVelocity().y,-0.35f,0.35f)*(y-0.85f)*0.48f;
                    if((pixel.part()&8)!=0 && e>0.45f)color=0xffd9a5ff;
                }
                case CUBE -> cube(i);
                case SLIME -> {
                    cube(i);
                    float round=0.95f-0.26f*(x*x+y*y+z*z);
                    x*=round;z*=round;y*=0.50f+0.055f*MathHelper.sin(time*0.36f);
                    if(z>0.29f && y>0.20f && y<0.32f && Math.abs(Math.abs(x)-0.155f)<0.066f)color=0xff212138;
                    else if(z>0.31f && y>0.11f && y<0.17f && Math.abs(x)<0.06f)color=0xff21596b;
                    else color=tint(i%7==0?0xff96f5d0:0xff76eac3,Math.min(255,188+(int)(y*128)));
                }
                case BOAT -> {
                    // Closed contour with rounded bow and stern. Keep the oars separate from the rail.
                    int ring=i/96;
                    if(ring<8){
                        float theta=i*(MathHelper.TAU/96),width=0.43f+ring*0.012f;
                        float sn=MathHelper.sin(theta),cs=MathHelper.cos(theta);
                        x=width*sn*(1+0.31f*cs*cs);z=0.86f*cs;
                        y=0.015f+ring*0.058f+z*z*0.094f;
                        color=ring==7?0xffffcc8e:tint(color,ring<2?188:240);
                        r=0.037f;
                    }else if(i<864){
                        int o=(i-768)%48;float side=i<816?1:-1;
                        int step=Math.min(24,o);float blade=o>24?0.028f:0;
                        x=side*(0.35f+step*0.038f);z=0.12f+step*stride*0.021f+blade;
                        y=0.44f-step*0.016f-(o>24?0.05f:0);r=step>18?0.045f:0.026f;
                        color=step>18?0xffffcc8e:0xffbb8158;
                    }else{
                        float angle=i*2.39996f,rad=(float)Math.sqrt((i-864f)/(skin.length-864));
                        x=0.47f*MathHelper.sin(angle)*rad;z=0.86f*MathHelper.cos(angle)*rad;
                        y=0.026f+z*z*0.094f;r=0.034f;
                    }
                }
                case WATER -> {
                    float radius=0.59f*(float)Math.sqrt(i/(float)skin.length);
                    x=MathHelper.sin(2.39996f*i)*radius;z=MathHelper.cos(2.39996f*i)*radius;
                    y=0.055f+0.025f*MathHelper.sin(phase*0.46f)+0.017f*MathHelper.sin(radius*24-time*0.26f);
                    color=i%13==0?0xff9ae5ff:i%3==0?0xff3284e9:0xff365ecb;r=0.025f;
                }
                case BLOCK -> r=0.0314f;
                case MOB -> {r=0.031f;y+=0.045f*Math.abs(stride);}
            }
            if(wave>0 && s.form!=SWARM){
                float w=wave*wave*(3-2*wave);
                x+=(source.x()-x)*w;y+=(source.y()-y)*w;z+=(source.z()-z)*w;
            }
            float strength=burst*burst*(y<0.74f?0.63f:0.12f)+wave*(1-wave)*1.66f;
            x+=strength*a;z+=strength*b;y=Math.max(0.017f,y+strength*e);
            float wx=(float)origin.x+c*x-d*z,wy=(float)origin.y+y,wz=(float)origin.z+d*x+c*z;
            if(flight<1){
                float t=Math.clamp((flight-0.22f*(i%37)/37f)/0.78f,0,1);t=1-t*t*(3-2*t);
                wx+=(float)(from.x-origin.x)*t;wz+=(float)(from.z-origin.z)*t;wy+=(float)(from.y-origin.y)*t+t*(1-t)*(2+a);
                float distance=wx*wx+wy*wy+wz*wz;
                if(distance<0.81f)continue;
                r*=Math.min(1,(distance-0.81f)*0.47f);
            }
            batch.box(wx,wy,wz,r,r,r,tint(color,light));
        }
        batch.solid();
        if(s.target!=null){
            batch.begin(ctx.projectionMatrix(),ctx.positionMatrix(),cam.getRotation());
            ghost(s.target.subtract(eye),time);batch.transparent(time/20);
        }
    }

    private void cube(int index){
        int k=(index*499)%1536;
        float u=((k%16)-7.5f)*0.059f,v=(((k/16)%16)-7.5f)*0.059f,w=k>=768?-0.4425f:0.4425f;
        switch(k/256%3){
            case 0->{x=u;y=v+0.48f;z=w;}
            case 1->{x=w;y=u+0.48f;z=v;}
            default->{x=u;y=w+0.48f;z=v;}
        }
    }
    private void ghost(Vec3d target,float time){
        float x=(float)target.x,y=(float)target.y,z=(float)target.z;
        batch.ground(RING,x,y+0.012f,z,0.77f,0.77f,0,0xee9cfcff);
        batch.sprite(GLOW,x,y+0.9f,z,1.6f,0,0x764ae7ff);
        for(int i=0;i<skin.length;i+=3){
            var v=skin[i];float phase=time*0.13f+i*0.15f;
            batch.box(x+v.x(),y+v.y()+0.025f*MathHelper.sin(phase),z+v.z(),0.038f,0.038f,0.038f,
                    ((int)(132+60*MathHelper.sin(phase))<<24)|0x65faff);
        }
    }
    void close(){if(batch!=null)batch.close();batch=null;skin=null;}
}

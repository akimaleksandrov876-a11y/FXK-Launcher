package com.fxk.orbit.effects;

import com.fxk.orbit.gpu.SceneBatch;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import static com.fxk.orbit.effects.FxScene.rgba;
import static com.fxk.orbit.gpu.SceneBatch.*;
import static net.minecraft.util.math.MathHelper.*;

/** Bounded parametric animations for the six FXK totem modes. */
final class Burst {
    private static final float PHI=1.618034f;
    private static final Vector3f[] ICOSA=new Vector3f[12];
    static {
        int i=0;
        for(float s:new float[]{1,-1})for(float t:new float[]{PHI,-PHI}){
            ICOSA[i++]=new Vector3f(s,t,0);ICOSA[i++]=new Vector3f(0,s,t);ICOSA[i++]=new Vector3f(t,0,s);
        }
    }
    private final Vec3d position;
    private final int mode;
    private int age;
    private final Vector3f a=new Vector3f(),b=new Vector3f();

    Burst(Vec3d center,int mode){position=center;this.mode=mode;}
    boolean expired(){return ++age>=39;}
    void draw(SceneBatch out,Vec3d eye,float partial){
        if(position.squaredDistanceTo(eye)>4096)return;
        float t=(age+partial)/39,f=Math.clamp((1-t)*1.7f,0,1),growth=1-(1-t)*(1-t)*(1-t);
        float x=(float)(position.x-eye.x),y=(float)(position.y-eye.y),z=(float)(position.z-eye.z);
        int main=switch(mode){case 1->0x54ffd9;case 2->0x5fbfff;case 3->0xbc74ff;case 5->0xff86bc;default->0xffbc39;};
        out.sprite(GLOW,x,y,z,2,0,rgba(main,0.59f*f*(1-t)));
        out.ground(RING,x,y-0.87f,z,2.8f*growth,2.8f*growth,0,rgba(main,0.75f*f*f));
        if(mode==3){
            for(int i=0;i<ICOSA.length;i++){
                pose(a,ICOSA[i],t,growth,x,y,z);
                out.sprite(STAR,a.x,a.y,a.z,0.21f,t*6,rgba(0xfff4fb,f));
                for(int j=0;j<i;j++)if(ICOSA[i].distanceSquared(ICOSA[j])<4.01f){
                    pose(b,ICOSA[j],t,growth,x,y,z);
                    beam(out,a,b,0.054f,main,f);
                }
            }
        }
        if(mode==1 || mode==2 || mode==0){
            for(int i=0;i<3;i++)for(int j=0;j<=64;j++){
                float v=j/64f,arc=v*TAU+i*TAU/3;
                if(mode==1){
                    arc+=t*8+v*7;
                    b.set(cos(arc),0,sin(arc)).mul((0.12f+v*1.5f)*growth).add(x,y+v*4.2f-0.91f,z);
                }else{
                    b.set(cos(arc),0,sin(arc)).mul((mode==2?2f:2.8f)*growth);
                    b.rotateX(mode==0?i*PI/3:t*5+i*PI/3).rotateY(t*5).add(x,y,z);
                }
                if(j>0)beam(out,a,b,0.04f,main,f);
                a.set(b);
            }
        }
        if(mode==4)for(int i=0;i<12;i++){
            float px=x+cos(i*TAU/12)*growth,pz=z+sin(i*TAU/12)*growth;
            out.beam(px,y-0.86f,pz,px,y+7*growth,pz,0.17f,rgba(main,f),rgba(main,0));
        }
        for(int i=0;i<112;i++){
            float angle=i*2.39996f+t*2,u=(i+0.5f)/56-1f;
            float v=sqrt(1-u*u)*growth*(1.6f+(i%7)*0.21f);
            float px=x+cos(angle)*v,pz=z+sin(angle)*v;
            float py=y+growth*(mode==4?(u+1)*2.8f:1.3f*u+0.82f)-t*t*1.2f;
            int rgb=i%4==0?0xfff6d6:main;
            out.sprite(GLOW,px,py,pz,0.21f,0,rgba(rgb,f*0.6f));
            out.sprite(mode==5?PETAL:STAR,px,py,pz,0.1f+0.03f*cos(i*3f),angle+t*6,rgba(rgb,f));
        }
    }
    private static void pose(Vector3f p,Vector3f v,float t,float growth,float x,float y,float z){
        p.set(v).mul(growth*1.16f).rotateX(t*2).rotateY(t*5).add(x,y+0.36f,z);
    }
    private static void beam(SceneBatch out,Vector3f a,Vector3f b,float r,int main,float f){
        int rgb=rgba(main,f*0.56f),core=rgba(0xfffae8,f);
        out.beam(a.x,a.y,a.z,b.x,b.y,b.z,r*2.9f,rgb,rgb);
        out.beam(a.x,a.y,a.z,b.x,b.y,b.z,r*0.6f,core,core);
    }
}

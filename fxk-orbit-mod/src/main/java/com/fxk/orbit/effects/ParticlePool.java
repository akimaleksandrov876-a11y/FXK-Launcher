package com.fxk.orbit.effects;

import java.util.Arrays;
import java.util.Comparator;

/** Fixed capacity. Recycling changes the oldest particle; sorting never changes simulation order. */
final class ParticlePool {
    static final class Particle {
        double x,y,z,oldX,oldY,oldZ,dist;
        float vx,vy,vz,spin,phase,radius;
        int life,age,kind,color;
        boolean landed;

        void start(double x,double y,double z,float vx,float vy,float vz,int kind,int color,int life,float phase,float spin,float radius){
            this.x=oldX=x;this.y=oldY=y;this.z=oldZ=z;
            this.vx=vx;this.vy=vy;this.vz=vz;
            this.kind=kind;this.color=color;this.phase=phase;this.spin=spin;this.radius=radius;
            this.life=life;age=0;landed=false;
        }
        void move(){oldX=x;oldY=y;oldZ=z;x+=vx;y+=vy;z+=vz;}
        float fade(float partial){
            float t=age+partial;
            return smooth(t/Math.min(8f,life*0.12f))*smooth((life-t)/Math.min(27f,life*0.39f));
        }
        private static float smooth(float x){x=Math.clamp(x,0,1);return x*x*(3-2*x);}
    }

    private static final Comparator<Particle> DISTANCE=(a,b)->Double.compare(b.dist,a.dist);
    private final Particle[] data,visible;
    private int cursor;
    int size;

    ParticlePool(int cap){
        data=new Particle[cap];visible=new Particle[cap];
        Arrays.setAll(data,i->new Particle());
    }
    Particle add(){
        if(size<data.length)return data[size++];
        int replace=cursor;cursor=(cursor+1)%data.length;return data[replace];
    }
    Particle get(int i){return data[i];}
    void remove(int i){var p=data[i];data[i]=data[--size];data[size]=p;}
    void clear(){size=cursor=0;}
    int sort(double x,double y,double z,double far){
        int count=0;
        for(int i=0;i<size;i++){
            var p=data[i];double dx=p.x-x,dy=p.y-y,dz=p.z-z;
            p.dist=dx*dx+dy*dy+dz*dz;
            if(p.dist<far*far && p.dist>0.09)visible[count++]=p;
        }
        Arrays.sort(visible,0,count,DISTANCE);
        return count;
    }
    Particle visible(int index){return visible[index];}
}

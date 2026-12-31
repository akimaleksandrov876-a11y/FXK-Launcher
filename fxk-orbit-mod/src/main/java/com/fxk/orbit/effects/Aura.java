package com.fxk.orbit.effects;

import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The silhouette of a projected ellipsoid is an ellipse. Factor the 2x2 covariance into two axes. */
public final class Aura {
    private static final int SIDES=18;
    private static final float[] X=new float[SIDES+1],Y=new float[SIDES+1];
    static {
        for(int i=0;i<=SIDES;i++){
            X[i]=(float)Math.cos(i*Math.TAU/SIDES);Y[i]=(float)Math.sin(i*Math.TAU/SIDES);
        }
    }
    private static final float[] RADII={0,0.43f,0.75f,1.0f};
    private static final float[] POWER={1f,0.68f,0.19f,0};
    private static final Aura renderer=new Aura();
    private final Vector3f center=new Vector3f(),right=new Vector3f(),up=new Vector3f();
    private final Vector3f a=new Vector3f(),b=new Vector3f(),c=new Vector3f(),d=new Vector3f();
    private Aura(){}

    public static void emit(VertexConsumer out,Matrix4f matrix,Vector3f origin,Vector3f half,float thickness,float alpha,int rgb){
        renderer.draw(out,matrix,origin,half,thickness,alpha,rgb);
    }
    private void draw(VertexConsumer out,Matrix4f m,Vector3f origin,Vector3f half,float thickness,float alpha,int rgb){
        m.transformPosition(origin,center);
        if(!center.isFinite() || center.lengthSquared()<1e-8f)return;
        float min=0.09f+thickness*0.9f,pad=0.04f+thickness*1.6f;
        float rx=Math.max(min,half.x)+pad,ry=Math.max(min,half.y)+pad,rz=Math.max(min,half.z)+pad;
        float small=Math.max(rx,Math.max(ry,rz))*0.32f;
        rx=Math.max(small,rx);ry=Math.max(small,ry);rz=Math.max(small,rz);
        if(Math.abs(center.y)>0.95f*center.length())right.set(1,0,0);else right.set(0,1,0);
        right.cross(center).normalize();up.set(center).cross(right).normalize();
        a.set(m.m00(),m.m01(),m.m02()).mul(rx);b.set(m.m10(),m.m11(),m.m12()).mul(ry);c.set(m.m20(),m.m21(),m.m22()).mul(rz);
        float xx=right.dot(a),xy=right.dot(b),xz=right.dot(c),yx=up.dot(a),yy=up.dot(b),yz=up.dot(c);
        float width=(float)Math.sqrt(xx*xx+xy*xy+xz*xz);
        if(!(width>1e-7f))return;
        float shear=(xx*yx+xy*yy+xz*yz)/width;
        float height=(float)Math.sqrt(Math.max(0,yx*yx+yy*yy+yz*yz-shear*shear));
        right.mul(width).fma(shear,up);up.mul(height);
        for(int k=1;k<RADII.length;k++){
            int inner=FxScene.rgba(rgb,alpha*1.85f*POWER[k-1]),outer=FxScene.rgba(rgb,alpha*1.85f*POWER[k]);
            for(int i=0;i<SIDES;i++){
                point(a,i,k-1);point(b,i,k);point(c,i+1,k);
                vertex(out,a,inner);vertex(out,b,outer);vertex(out,c,outer);
                if(k>1){point(d,i+1,k-1);vertex(out,c,outer);vertex(out,d,inner);vertex(out,a,inner);}
            }
        }
    }
    private void point(Vector3f p,int i,int k){p.set(center).fma(X[i]*RADII[k],right).fma(Y[i]*RADII[k],up);}
    private static void vertex(VertexConsumer out,Vector3f p,int color){out.vertex(p.x,p.y,p.z).color(color);}
}

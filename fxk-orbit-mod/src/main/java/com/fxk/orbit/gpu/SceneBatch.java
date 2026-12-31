package com.fxk.orbit.gpu;

import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL32C.*;

/** Camera-relative geometry. All positions are small even at the world border. */
public final class SceneBatch implements AutoCloseable {
    public static final int FLAT=0, GLOW=1, STREAK=2, FLAKE=3, LEAF=4, RING=5, STAR=6,
            PUDDLE=7, SNOW=8, PRINT=9, CLOUDS=10, EMBER=11, PETAL=12, WING=13, SPLINTER=14;
    private static final int STRIDE=28;
    private final Program program = new Program("scene", "", "Position", "UV", "Shape", "Color");
    private final MeshStream stream = new MeshStream(STRIDE,
            new MeshStream.Attribute(3,GL_FLOAT,0,false,false),new MeshStream.Attribute(2,GL_FLOAT,12,false,false),
            new MeshStream.Attribute(1,GL_FLOAT,20,false,false),new MeshStream.Attribute(4,GL_UNSIGNED_BYTE,24,true,false));
    private final int transform=program.uniform("Transform"), inverse=program.uniform("Inverse"),
            params=program.uniform("Params"), origin=program.uniform("Origin"), sky=program.uniform("Sky"),
            scene=program.uniform("Scene"), depth=program.uniform("Depth"), reflect=program.uniform("Reflections");
    private ByteBuffer data=MemoryUtil.memAlloc(128*1024);
    private final Vector3f right=new Vector3f(), up=new Vector3f();
    private final Matrix4f matrix=new Matrix4f(), inverted=new Matrix4f();
    private int colorImage, depthImage, width, height;

    public void begin(Matrix4f projection, Matrix4f view, Quaternionfc rotation) {
        data.clear();
        matrix.set(projection).mul(view);
        right.set(1,0,0).rotate(rotation);
        up.set(0,1,0).rotate(rotation);
    }

    private void vertex(float x,float y,float z,float u,float v,int type,int color) {
        if (data.remaining()<STRIDE) data=MemoryUtil.memRealloc(data,data.capacity()*2);
        data.putFloat(x).putFloat(y).putFloat(z).putFloat(u).putFloat(v).putFloat(type)
                .put((byte)(color>>16)).put((byte)(color>>8)).put((byte)color).put((byte)(color>>>24));
    }

    public void quad(int type, float x,float y,float z, float ax,float ay,float az, float bx,float by,float bz, int color) {
        vertex(x-ax-bx,y-ay-by,z-az-bz,-1,-1,type,color);
        vertex(x+ax-bx,y+ay-by,z+az-bz, 1,-1,type,color);
        vertex(x+ax+bx,y+ay+by,z+az+bz, 1, 1,type,color);
        vertex(x-ax+bx,y-ay+by,z-az+bz,-1, 1,type,color);
    }

    public void ground(int type,float x,float y,float z,float rx,float rz,float angle,int color) {
        float a=(float)Math.cos(angle), b=(float)Math.sin(angle);
        quad(type,x,y,z,a*rx,0,b*rx,-b*rz,0,a*rz,color);
    }

    public void sprite(int type,float x,float y,float z,float size,float angle,int color) {
        float a=(float)Math.cos(angle)*size, b=(float)Math.sin(angle)*size;
        quad(type,x,y,z,right.x*a+up.x*b,right.y*a+up.y*b,right.z*a+up.z*b,
                up.x*a-right.x*b,up.y*a-right.y*b,up.z*a-right.z*b,color);
    }

    public void beam(float x,float y,float z,float ex,float ey,float ez,float radius,int start,int end) {
        float vx=ex-x, vy=ey-y, vz=ez-z;
        float ax=vy*z-vz*y, ay=vz*x-vx*z, az=vx*y-vy*x;
        float mag=ax*ax+ay*ay+az*az;
        if (mag<1e-10f) return;
        float k=radius/(float)Math.sqrt(mag);
        ax*=k;ay*=k;az*=k;
        vertex(x-ax,y-ay,z-az,-1,-1,STREAK,start);
        vertex(x+ax,y+ay,z+az,1,-1,STREAK,start);
        vertex(ex+ax,ey+ay,ez+az,1,1,STREAK,end);
        vertex(ex-ax,ey-ay,ez-az,-1,1,STREAK,end);
    }

    public void face(int type,Vector3f a,Vector3f b,Vector3f c,Vector3f d,int ca,int cb,int cc,int cd) {
        vertex(a.x,a.y,a.z,-1,-1,type,ca); vertex(b.x,b.y,b.z,1,-1,type,cb);
        vertex(c.x,c.y,c.z,1,1,type,cc); vertex(d.x,d.y,d.z,-1,1,type,cd);
    }

    public static int tint(int color,int light) {
        return (color&0xff000000) | ((((color&0xff00ff)*light)>>>8)&0xff00ff) | ((((color&0xff00)*light)>>>8)&0xff00);
    }

    /** Emits only the camera-facing sides of an axis-aligned solid, shaded in linear order. */
    public void box(float x,float y,float z,float hx,float hy,float hz,int color) {
        float dx=x>0?-hx:hx,dy=y>0?-hy:hy,dz=z>0?-hz:hz;
        quad(FLAT,x+dx,y,z,0,hy,0,0,0,hz,tint(color,185));
        quad(FLAT,x,y+dy,z,hx,0,0,0,0,hz,dy<0?tint(color,145):color);
        quad(FLAT,x,y,z+dz,hx,0,0,0,hy,0,tint(color,227));
    }

    public void solid() { draw(0,0,0,-1,0,0,0,false); }

    public void transparent(float seconds) { draw(seconds,0,0,0,0,0,0,false); }

    private static void snapshot(int image, int format, int w, int h, boolean resize) {
        glBindTexture(GL_TEXTURE_2D,image);
        if (resize) {
            int filter=format==GL_RGBA8 ? GL_LINEAR : GL_NEAREST;
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,filter);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,filter);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
            glCopyTexImage2D(GL_TEXTURE_2D,0,format,0,0,w,h,0);
        } else glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,0,0,w,h);
    }

    /** Capture the frame only for reflected puddles. Never sample a live draw attachment. */
    public void draw(float seconds,float strength,float wind,float mode,float x,float z,int tint,boolean reflections) {
        int count=data.position()/(STRIDE*4);
        if (count==0) return;
        int shader=glGetInteger(GL_CURRENT_PROGRAM),unit=glGetInteger(GL_ACTIVE_TEXTURE);
        int src=glGetInteger(GL_BLEND_SRC_RGB),dst=glGetInteger(GL_BLEND_DST_RGB);
        int srcA=glGetInteger(GL_BLEND_SRC_ALPHA),dstA=glGetInteger(GL_BLEND_DST_ALPHA);
        int eq=glGetInteger(GL_BLEND_EQUATION_RGB),eqA=glGetInteger(GL_BLEND_EQUATION_ALPHA);
        int function=glGetInteger(GL_DEPTH_FUNC);
        boolean wasDepth=glIsEnabled(GL_DEPTH_TEST),write=glGetBoolean(GL_DEPTH_WRITEMASK);
        boolean blend=glIsEnabled(GL_BLEND),cull=glIsEnabled(GL_CULL_FACE);
        glActiveTexture(GL_TEXTURE0);int old0=glGetInteger(GL_TEXTURE_BINDING_2D);
        glActiveTexture(GL_TEXTURE1);int old1=glGetInteger(GL_TEXTURE_BINDING_2D);
        try (var stack=MemoryStack.stackPush()) {
            if (reflections) {
                var box=stack.mallocInt(4);
                glGetIntegerv(GL_VIEWPORT,box);
                int w=box.get(2),h=box.get(3);
                reflections=w>0 && h>0 && box.get(0)==0 && box.get(1)==0 && glGetInteger(GL_SAMPLES)==0
                        && glGetInteger(GL_READ_FRAMEBUFFER_BINDING)==glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
                if (reflections) {
                    if (colorImage==0) { colorImage=glGenTextures(); depthImage=glGenTextures(); }
                    snapshot(depthImage,GL_DEPTH_COMPONENT24,w,h,w!=width || h!=height);
                    glActiveTexture(GL_TEXTURE0);
                    snapshot(colorImage,GL_RGBA8,w,h,w!=width || h!=height);
                    width=w;height=h;
                }
            }
            glEnable(GL_BLEND); glBlendEquation(GL_FUNC_ADD);
            glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA,GL_ONE,GL_ONE_MINUS_SRC_ALPHA);
            glDisable(GL_CULL_FACE);glEnable(GL_DEPTH_TEST);glDepthFunc(GL_LEQUAL);glDepthMask(mode<0);
            program.bind();
            var f=stack.mallocFloat(16);
            glUniformMatrix4fv(transform,false,matrix.get(f));
            glUniformMatrix4fv(inverse,false,matrix.invert(inverted).get(f));
            glUniform4f(params,seconds,strength,wind,mode);
            glUniform2f(origin,x,z);
            glUniform3f(sky,((tint>>16)&255)/255f,((tint>>8)&255)/255f,(tint&255)/255f);
            glUniform1i(scene,0);glUniform1i(depth,1);glUniform1i(reflect,reflections?1:0);
            stream.draw(data.flip(),GL_TRIANGLES,count*6,MeshStream.Indexing.QUADS,null,0);
        } finally {
            glUseProgram(shader);
            glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,old0);
            glActiveTexture(GL_TEXTURE1);glBindTexture(GL_TEXTURE_2D,old1);glActiveTexture(unit);
            glDepthFunc(function);glDepthMask(write);glBlendFuncSeparate(src,dst,srcA,dstA);glBlendEquationSeparate(eq,eqA);
            if (cull) glEnable(GL_CULL_FACE);
            if (!blend) glDisable(GL_BLEND);
            if (!wasDepth) glDisable(GL_DEPTH_TEST);
        }
    }

    @Override public void close() {
        program.close();stream.close();MemoryUtil.memFree(data);
        if (colorImage!=0) {glDeleteTextures(colorImage);glDeleteTextures(depthImage);}
    }
}

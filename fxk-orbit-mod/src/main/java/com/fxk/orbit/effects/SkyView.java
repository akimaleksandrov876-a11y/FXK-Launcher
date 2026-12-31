package com.fxk.orbit.effects;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.gpu.Program;
import com.fxk.orbit.weather.WeatherScene;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import static com.fxk.orbit.bridge.OrbitSettings.*;
import static org.lwjgl.opengl.GL32C.*;

/** Screen-space sky. Nebula and aurora can use a smaller buffer; stars always use the native pixel grid. */
public final class SkyView implements AutoCloseable {
    public static final List<String> QUALITY=List.of("Баланс","Экономия","Высокое");
    private static final Matrix4f matrix=new Matrix4f(),inverse=new Matrix4f();
    private static SkyView instance;
    private static ClientWorld frame;
    private static boolean failed;
    private static float delta;
    private static Method preset;
    private static Field texture;
    private final Program program=new Program("sky","");
    private final int vao=glGenVertexArrays();
    private final int view=program.uniform("Inverse"),params=program.uniform("Params"),image=program.uniform("Image"),
            mode=program.uniform("Mode"),brightness=program.uniform("Brightness"),pass=program.uniform("Pass");
    private int target,background,width,height;
    private boolean reducedUnavailable;
    private SkyView(){}

    public static void start(WorldRenderContext ctx){
        frame=ctx.world();delta=ctx.tickCounter().getTickDelta(false);
        ctx.projectionMatrix().mul(ctx.positionMatrix(),matrix);
    }
    public static void end(){frame=null;}
    public static boolean usable(){return !failed;}
    private static Identifier panorama() throws ReflectiveOperationException {
        if(preset==null)preset=Class.forName("com.fxk.clickgui.CustomSkyModule").getMethod("preset");
        var value=preset.invoke(null);
        if(texture==null)texture=value.getClass().getField("texture");
        return (Identifier)texture.get(value);
    }

    public static boolean render(VertexConsumerProvider.Immediate consumers,String name){
        if(failed)return false;
        // Joining a world with sky enabled can precede the first valid camera projection.
        // Skip this pass only. A missing transform says nothing about shader support.
        if(frame==null || !matrix.invert(inverse).isFinite())return true;
        if(name!=null && frame.getRegistryKey()!=World.OVERWORLD)return true;
        if(name!=null && WeatherScene.active(frame) && name.equals("thunderstorm") && flag("weather.clouds",true))return true;
        try{
            int kind=name==null?-1:switch(name){
                case "clear_sky"->1;case "starry_night"->2;case "thunderstorm"->3;case "aurora"->4;
                case "crimson_eclipse"->5;case "void_nebula"->6;case "sakura"->7;default->0;
            };
            consumers.draw();
            int id=kind==-1?MinecraftClient.getInstance().getTextureManager().getTexture(panorama()).getGlId():0;
            if(instance==null)instance=new SkyView();
            instance.draw(kind,id);return true;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ex){
            failed=true;OrbitClient.LOG.error("Orbit: switching to FXK sky",ex);return false;
        }
    }
    private void draw(int kind,int tex){
        int oldVao=glGetInteger(GL_VERTEX_ARRAY_BINDING),oldProgram=glGetInteger(GL_CURRENT_PROGRAM);
        int unit=glGetInteger(GL_ACTIVE_TEXTURE);glActiveTexture(GL_TEXTURE0);int oldTexture=glGetInteger(GL_TEXTURE_BINDING_2D);
        int src=glGetInteger(GL_BLEND_SRC_RGB),dst=glGetInteger(GL_BLEND_DST_RGB),srcA=glGetInteger(GL_BLEND_SRC_ALPHA),dstA=glGetInteger(GL_BLEND_DST_ALPHA);
        int eq=glGetInteger(GL_BLEND_EQUATION_RGB),eqA=glGetInteger(GL_BLEND_EQUATION_ALPHA);
        boolean depth=glIsEnabled(GL_DEPTH_TEST),write=glGetBoolean(GL_DEPTH_WRITEMASK),blend=glIsEnabled(GL_BLEND),cull=glIsEnabled(GL_CULL_FACE);
        try(var stack=MemoryStack.stackPush()){
            glDisable(GL_DEPTH_TEST);glDepthMask(false);glDisable(GL_CULL_FACE);
            glEnable(GL_BLEND);glBlendEquation(GL_FUNC_ADD);
            glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA,GL_ONE,GL_ONE_MINUS_SRC_ALPHA);
            glBindVertexArray(vao);program.bind();
            glUniformMatrix4fv(view,false,inverse.get(stack.mallocFloat(16)));
            glUniform4f(params,(frame.getTime()%144000+delta)*0.05f,frame.getStarBrightness(delta)*2,
                    flag("sky.meteor",true)?1:0,MinecraftClient.getInstance().options.getHideLightningFlashes().getValue()?0:1);
            glUniform1f(brightness,number("sky.brightness",100,40,145)*0.01f);
            glUniform1i(mode,kind);glUniform1i(image,0);
            boolean low=(kind==0 || kind==2 || kind==4 || kind==6) && backdrop(stack);
            glBindTexture(GL_TEXTURE_2D,low?background:tex);
            glUniform1i(pass,low?2:0);
            glDrawArrays(GL_TRIANGLES,0,3);
        }finally{
            glBindVertexArray(oldVao);glUseProgram(oldProgram);glBindTexture(GL_TEXTURE_2D,oldTexture);glActiveTexture(unit);
            glDepthMask(write);glBlendEquationSeparate(eq,eqA);glBlendFuncSeparate(src,dst,srcA,dstA);
            if(depth)glEnable(GL_DEPTH_TEST);if(!blend)glDisable(GL_BLEND);if(cull)glEnable(GL_CULL_FACE);
        }
    }
    private boolean backdrop(MemoryStack stack){
        if(reducedUnavailable || glIsEnabled(GL_SCISSOR_TEST))return false;
        int quality=QUALITY.indexOf(choice("sky.quality",QUALITY));
        if(quality==2)return false;
        var viewport=stack.mallocInt(4);glGetIntegerv(GL_VIEWPORT,viewport);
        int w=viewport.get(2),h=viewport.get(3);
        if(w<4 || h<4)return false;
        int scale=quality==1?3:2;
        int tw=Math.max(1,(w+scale-1)/scale),th=Math.max(1,(h+scale-1)/scale);
        int previous=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        try{
            if(target==0){target=glGenFramebuffers();background=glGenTextures();}
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,target);
            if(width!=tw || height!=th){
                glBindTexture(GL_TEXTURE_2D,background);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,tw,th,0,GL_RGBA,GL_UNSIGNED_BYTE,0L);
                glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,background,0);
                if(glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE){
                    reducedUnavailable=true;return false;
                }
                width=tw;height=th;
            }
            glBindTexture(GL_TEXTURE_2D,0);glDisable(GL_BLEND);glViewport(0,0,tw,th);
            glUniform1i(pass,1);glDrawArrays(GL_TRIANGLES,0,3);return true;
        }finally{
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,previous);
            glViewport(viewport.get(0),viewport.get(1),w,h);glEnable(GL_BLEND);
        }
    }
    public static void shutdown(){if(instance!=null)instance.close();instance=null;frame=null;}
    @Override public void close(){
        program.close();glDeleteVertexArrays(vao);
        if(target!=0){glDeleteFramebuffers(target);glDeleteTextures(background);}
    }
}

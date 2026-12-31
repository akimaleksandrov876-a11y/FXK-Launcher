package com.fxk.orbit.look;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.gpu.SceneBatch;
import com.fxk.orbit.mixin.CosmeticsAccess;
import com.fxk.orbit.ui.Catalog.Option;
import com.fxk.orbit.ui.Wardrobe;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.BooleanSupplier;

import static com.fxk.orbit.bridge.OrbitSettings.*;
import static com.fxk.orbit.gpu.SceneBatch.*;

/** A local outfit can replace the conventional FXK layers without altering the user's individual slots. */
public final class Outfit {
    public static final List<String> SETS=List.of("Мои настройки","Сияние","Жар-птица","Лунная моль","Затмение","Сакура");
    public static final List<String> PARTS=List.of("Крылья","Корона","Плащ","Спутник","Искры");
    private static final int[] A={0xbdbace,0x5fffe4,0xffca59,0xf9edff,0xff3c68,0xffb1d8};
    private static final int[] B={0x9580b9,0x6454ff,0xff4726,0xae68ff,0x5225b9,0xef4a81};
    private static final int[] MASK={0,27,27,31,23,31};
    public static int main(int i){return 0xff000000|A[i];}
    public static int edge(int i){return 0xff000000|B[i];}
    public static int parts(int i){return number("outfit.parts."+i,MASK[i],0,31);}
    public static int current(){return SETS.indexOf(choice("outfit.set",SETS));}
    public static void apply(int set,int mask){
        save("outfit.set",SETS.get(set));
        if(set!=0)save("outfit.parts."+set,mask);
        if(!CosmeticsAccess.orbit$enabled()) CosmeticsAccess.orbit$toggle();
    }
    private static boolean failed;
    private static Outfit instance;
    private final SceneBatch batch=new SceneBatch();
    private final Vector3f base=new Vector3f(),a=new Vector3f(),b=new Vector3f(),c=new Vector3f(),d=new Vector3f();
    private float right,turn,clock,speed,flap,size,sway;
    private int primary,secondary,set,parts;

    public static void controls(List<Option> options) {
        options.replaceAll(o->visibleWhen(o,()->current()==0));
        BooleanSupplier custom=()->current()!=0;
        options.addFirst(slider("Размах крыльев","outfit.size",100,50,150,custom));
        options.addFirst(slider("Скорость анимации","outfit.speed",100,0,200,custom));
        options.addFirst(color("Цвет свечения","outfit.color",0xffa488ff,()->current()!=0 && flag("outfit.custom",false)));
        options.addFirst(toggle("Свой цвет","outfit.custom",false,custom));
        options.addFirst(select("Комплект","outfit.set",SETS,ALWAYS));
        options.addFirst(action("Примерочная","Открыть",Wardrobe::open,()->MinecraftClient.getInstance().player!=null));
    }

    public static boolean replaceOriginal(){
        if(failed)return false;
        var client=MinecraftClient.getInstance();
        return client!=null && (client.currentScreen instanceof Wardrobe w ? w.preview()!=0 : current()!=0 || com.fxk.orbit.voxel.SkinDeep.enabled());
    }

    public static void render(WorldRenderContext ctx) {
        if(failed || !ctx.camera().isThirdPerson())return;
        var mc=MinecraftClient.getInstance();var p=mc.player;
        if(p==null || p.isInvisible() || p.isSpectator() || p.isSleeping() || p.isInSwimmingPose())return;
        try {
            Wardrobe view=mc.currentScreen instanceof Wardrobe w?w:null;
            if(view==null && com.fxk.orbit.voxel.SkinDeep.enabled())return;
            int selected=view==null?current():view.preview();
            if(selected==0 || (view==null && !CosmeticsAccess.orbit$enabled()))return;
            if(instance==null)instance=new Outfit();
            instance.draw(ctx,selected,view==null?parts(selected):view.mask());
        } catch(RuntimeException|LinkageError e){failed=true;OrbitClient.LOG.error("Orbit: switching to classic cosmetics",e);}
    }

    private void draw(WorldRenderContext ctx,int look,int mask){
        var p=MinecraftClient.getInstance().player;
        float delta=ctx.tickCounter().getTickDelta(false);
        var pos=p.getLerpedPos(delta).subtract(ctx.camera().getPos());
        base.set((float)pos.x,(float)pos.y,(float)pos.z);
        float yaw=MathHelper.lerpAngleDegrees(delta,p.prevBodyYaw,p.bodyYaw)*0.017453293f;
        right=cos(yaw);turn=sin(yaw);
        set=look;parts=mask;primary=main(look);secondary=edge(look);
        if(flag("outfit.custom",false))primary=number("outfit.color",0xffa488ff,Integer.MIN_VALUE,Integer.MAX_VALUE);
        size=number("outfit.size",100,50,150)*0.01f;
        speed=(float)Math.min(1,p.getVelocity().horizontalLength()*4);
        clock=(p.age+delta)*number("outfit.speed",100,0,200)*0.0005f;
        boolean crouch=p.isInSneakingPose();
        flap=sin(clock*(p.isOnGround()?2.73f:5.2f));
        sway=(crouch?0.62f:0.30f)+flap*(p.isOnGround()?0.17f:0.34f);
        if(crouch)base.y-=0.24f;
        if(p.isGliding())base.y-=0.85f;
        batch.begin(ctx.projectionMatrix(),ctx.positionMatrix(),ctx.camera().getRotation());
        if((parts&4)!=0)cape();
        if((parts&1)!=0)for(int side=-1;side<=1;side+=2)wing(side);
        if((parts&2)!=0)halo();
        if((parts&8)!=0)companion();
        if((parts&16)!=0)sparks();
        batch.transparent(clock);
    }

    private static float sin(float t){return (float)Math.sin(t);}
    private static float cos(float t){return (float)Math.cos(t);}
    private static int rgb(int color,int alpha){return color&0xffffff|alpha<<24;}
    private static int blend(int from,int to,float t){
        t=Math.clamp(t,0f,1f);
        int r=Math.round((from>>16&255)*(1-t)+(to>>16&255)*t);
        int g=Math.round((from>>8&255)*(1-t)+(to>>8&255)*t);
        int b=Math.round((from&255)*(1-t)+(to&255)*t);
        return 0xff000000|r<<16|g<<8|b;
    }
    private Vector3f at(Vector3f v,float side,float y,float back){
        return v.set(base.x+right*side+turn*back,base.y+y,base.z+turn*side-right*back);
    }
    private void light(Vector3f pos,float radius,int tint){
        batch.sprite(GLOW,pos.x,pos.y,pos.z,radius*2.9f,0,rgb(tint,96));
        batch.sprite(STAR,pos.x,pos.y,pos.z,radius,clock*0.43f,tint);
    }
    private void thread(Vector3f p,Vector3f q,float r,int tint){
        batch.beam(p.x,p.y,p.z,q.x,q.y,q.z,r*3,rgb(tint,65),rgb(tint,65));
        batch.beam(p.x,p.y,p.z,q.x,q.y,q.z,r,tint,tint);
    }
    private void point(Vector3f v,int side,float x,float y,float z){
        at(v,side*(0.10f+x*size*cos(sway)),1.30f+size*(y+0.085f*flap*x),0.21f+size*(x*sin(sway)+z));
    }
    private void wing(int side){
        boolean moth=set==3 || set==5;
        int count=moth?19:set==4?7:12;
        for(int i=count-1;i>=0;i--){
            float f=i/(float)(count-1),s=sin(f*3.14159f);
            float y=0.88f-1.31f*f,x=1.22f-0.85f*f+s*0.20f;
            if(moth){
                float curve=f<0.58f?sin(f*5.41f):sin((f-0.58f)*7.48f);
                x=0.71f+0.55f*curve+0.16f*cos(f*4);
                y+=0.11f*cos(f*5.3f);
            }
            if(set==2){x+=0.07f*sin(i*17)+0.04f*sin(clock*4+f*4);y+=0.11f*sin(i*15);}
            if(set==4){x*=i%2==0?1.08f:0.78f;y+=0.24f*cos(f*3.2f);}
            float h=moth?0.112f:0.148f;
            int tone=blend(primary,secondary,0.15f+f*0.86f);
            point(a,side,0.0f,0.14f-0.29f*f,0);
            point(b,side,x*0.60f,y*0.57f+h,0.075f);
            point(c,side,x,y,0.13f+0.12f*s);
            point(d,side,x*0.68f,y*0.60f-h,0.085f);
            batch.face(WING,a,b,c,d,rgb(secondary,197),rgb(tone,196),rgb(primary,237),rgb(secondary,175));
            thread(a,c,0.013f*size,blend(tone,0xffffff,0.41f));
            thread(b,c,0.009f*size,primary);
            thread(c,d,0.010f*size,tone);
            if(moth || i%3==0){
                light(c,(0.042f+0.013f*sin(clock*4+i))*size,blend(primary,0xffffff,0.72f));
                if(moth && i%3==0) {
                    a.lerp(c,0.81f);batch.sprite(EMBER,a.x,a.y,a.z,0.085f*size,0,0xd928183e);
                    light(a,0.047f*size,primary);
                }
            }
        }
    }

    private void capePoint(Vector3f v,float side,float t) {
        float wave=sin(clock*3.6f-6*t+side*0.45f)*0.049f;
        at(v,side*(0.315f+t*0.051f)+t*wave,1.41f-t*(0.98f-0.18f*speed),
                0.167f+t*(0.155f+speed*0.49f+wave)+0.038f*side*side);
    }
    private void cape(){
        for(int i=0;i<22;i++){
            float t=i/22f,end=(i+1)/22f;
            capePoint(a,-1,t);capePoint(b,1,t);capePoint(c,1,end);capePoint(d,-1,end);
            int shade=rgb(blend(0x15102e,secondary,t*t*0.85f),237);
            batch.face(FLAT,a,b,c,d,shade,shade,shade,shade);thread(a,d,0.018f,primary);thread(b,c,0.018f,primary);
            if(i==21)thread(c,d,0.024f,primary);
            if(i>=4 && i<16){
                float x=0.52f*(1-Math.abs(i-10)/6f),u=0.52f*(1-Math.abs(i-9)/6f);
                for(int s=-1;s<=1;s+=2){capePoint(a,s*x,t);capePoint(b,s*u,end);thread(a,b,0.018f,primary);}
            }
        }
        capePoint(a,0,0.465f);light(a,0.117f,0xffffffff);
    }
    private void halo(){
        float height=2.075f+0.038f*sin(clock*1.85f);
        for(int i=0;i<64;i++) {
            float angle=clock*0.28f+i*0.09817477f;
            at(a,0.365f*cos(angle),height+0.061f*cos(angle),0.365f*sin(angle));
            at(b,0.365f*cos(angle+0.098175f),height+0.061f*cos(angle+0.098175f),0.365f*sin(angle+0.098175f));
            thread(a,b,0.017f,blend(primary,secondary,(1+cos(angle*2))/2));
            if(i%8==0){
                float peak=(set==4 || set==2?0.22f:0.12f)*(i%16==0?1:0.73f);
                at(c,0.388f*cos(angle),height+0.061f*cos(angle)+peak,0.388f*sin(angle));
                at(d,0.365f*cos(angle-0.26f),height+0.061f*cos(angle),0.365f*sin(angle-0.26f));
                thread(d,c,0.011f,primary);thread(c,b,0.011f,primary);light(c,0.064f,primary);
            }
        }
    }
    private void companion(){
        float x=1.00f+0.16f*sin(clock),y=0.83f+0.15f*sin(clock*2.33f);
        at(a,x,y,-0.19f);
        batch.sprite(GLOW,a.x,a.y,a.z,0.50f,0,rgb(primary,110));
        batch.box(a.x,a.y,a.z,0.135f,0.129f,0.135f,blend(primary,0xffffff,0.55f));
        for(int side=-1;side<=1;side+=2){
            batch.box(a.x+side*0.084f,a.y+0.152f,a.z,0.044f,0.055f,0.061f,secondary);
            float u=0.167f*side;
            batch.box(a.x+u,a.y-0.044f+0.055f*sin(clock*7.12f),a.z,0.051f,0.048f,0.082f,primary);
            batch.box(a.x+side*0.062f,a.y+0.01f,a.z+Math.copySign(0.136f,-a.z),0.019f,0.032f,0.006f,0xff1a1028);
        }
        for(int i=1;i<=6;i++){
            at(b,x+sin(clock*3-i*0.71f)*i*0.029f,y-0.17f-i*0.054f,-0.15f+i*0.022f);
            batch.sprite(EMBER,b.x,b.y,b.z,0.101f-i*0.011f,0,rgb(secondary,225-i*26));
        }
    }
    private void sparks(){
        for(int i=0;i<44;i++) {
            float phase=(clock*0.27f+i*0.3141f)%1f,angle=i*2.41f+clock*0.54f;
            at(a,(0.94f+sin(i*16)*0.46f)*cos(angle),0.21f+phase*1.89f,sin(angle)*0.72f);
            float sz=(0.038f+i%3*0.012f)*sin(phase*3.14f);
            light(a,sz,blend(primary,secondary,phase));
        }
    }
    public static void shutdown(){if(instance!=null)instance.batch.close();instance=null;}
}

package com.fxk.orbit.ui;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.bridge.ScreenSession;
import com.fxk.orbit.bridge.VisualCatalog;
import com.fxk.orbit.gpu.Canvas;
import com.fxk.orbit.look.Outfit;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.Perspective;
import net.minecraft.text.Text;

import static com.fxk.orbit.ui.Style.*;
import static org.lwjgl.glfw.GLFW.*;

/** Try on an outfit in the actual world. Only Apply writes settings. */
public final class Wardrobe extends Screen {
    private static final Icon[] PART_ICONS={Icon.WINGS,Icon.STAR,Icon.PERSON,Icon.HEART,Icon.SPARK};
    private final Screen parent;
    private final Perspective original;
    private final boolean hud;
    private final VisualCatalog catalog;
    private final Controls ui=new Controls();
    private final int[] masks=new int[Outfit.SETS.size()];
    private int set;
    private float scale,ox,oy,yaw=18,pitch=6,distance=2.86f;
    private boolean rotating;
    private final long start=System.nanoTime();

    public static void open(){
        var mc=MinecraftClient.getInstance();
        if(mc.player!=null && mc.world!=null && !(mc.currentScreen instanceof Wardrobe))mc.setScreen(new Wardrobe(mc));
    }

    private Wardrobe(MinecraftClient mc){
        super(Text.literal("FXK · Примерочная"));
        parent=mc.currentScreen;catalog=new VisualCatalog(parent);
        original=mc.options.getPerspective();hud=mc.options.hudHidden;
        for(int i=0;i<masks.length;i++)masks[i]=Outfit.parts(i);
        set=Math.max(1,Outfit.current());
    }
    @Override protected void init(){
        client.options.setPerspective(Perspective.THIRD_PERSON_BACK);client.options.hudHidden=true;
        ui.cancel();rotating=false;
    }
    @Override public void removed(){
        client.options.setPerspective(original);client.options.hudHidden=hud;
    }
    @Override public boolean shouldPause(){return false;}
    @Override public void close(){client.setScreen(client.player==null?null:parent);}
    public int preview(){return set;}
    public int mask(){return masks[set];}
    public float yaw(){return yaw;}
    public float pitch(){return pitch;}
    public float distance(){return distance;}
    private float px(double x){return ((float)x-ox)/scale;}
    private float py(double y){return ((float)y-oy)/scale;}

    private void choose(int i){set=Math.floorMod(i,masks.length);catalog.sound(Catalog.Sound.NAVIGATE);}
    private void apply(){
        Outfit.apply(set,mask());catalog.save();catalog.sound(Catalog.Sound.ADJUST);close();
    }
    @Override public void render(DrawContext ctx,int mx,int my,float partial){
        if(client.player==null || client.world==null){close();return;}
        try {
            ctx.draw();var c=ScreenSession.canvas();
            scale=Math.min(width/1116f,height/652f);
            ox=(width-1080*scale)*0.5f;oy=(height-620*scale)*0.5f;
            float t=(System.nanoTime()-start)*1e-9f;
            ui.begin(px(mx),py(my));c.begin();
            int accent=Outfit.main(set);
            panel(c,0,104,220,412);panel(c,860,104,220,412);
            Icon.WINGS.draw(c,30,137,24,accent);
            c.text("Коллекция",54,137,19,true,WHITE);
            c.text("Примерочная",880,137,19,true,WHITE);
            Icon.CLOSE.draw(c,1050,137,20,ui.over(1028,116,44,42)?WHITE:MUTED);
            ui.button(1028,116,44,42,this::close);
            for(int i=0;i<masks.length;i++){
                int idx=i,y=169+i*56,color=Outfit.main(i);
                boolean on=i==set;
                c.rect(12,y,196,49,12,on?alpha(color,0.146f):ui.over(12,y,196,49)?HOVER:FIELD);
                if(on)c.stroke(12,y,196,49,12,1.3f,alpha(color,0.73f));
                c.gradient(24,y+11,27,27,9,color,Outfit.edge(i),false);
                if(i==Outfit.current())Icon.CHECK.draw(c,37.5f,y+24,19,0xff110d1c);
                c.text(Outfit.SETS.get(i),63,y+24,15,on,on?WHITE:TEXT);
                ui.button(12,y,196,49,()->choose(idx));
            }
            if(set>0)for(int j=0;j<PART_ICONS.length;j++){
                int bit=1<<j,y=169+j*52;boolean on=(mask()&bit)!=0;
                if(ui.over(872,y,196,46))c.rect(872,y,196,46,10,HOVER);
                PART_ICONS[j].draw(c,890,y+23,19,on?accent:MUTED);
                c.text(Outfit.PARTS.get(j),911,y+23,15,false,on?WHITE:MUTED);
                c.rect(1013,y+12,42,22,11,on?accent:0xff3e3a4c);
                c.dot(on?1044:1024,y+23,8,on?0xff201930:WHITE);
                ui.button(872,y,196,46,()->{masks[set]^=bit;catalog.sound(Catalog.Sound.ADJUST);});
            }else{
                Icon.SLIDERS.draw(c,970,235,42,accent);
                c.center("Ваши настройки",970,293,17,true,WHITE);
                c.center("из модуля Cosmetics",970,320,15,false,MUTED);
            }
            c.tile(878,435,184,1,DIVIDER);
            c.rect(875,451,190,48,13,ui.over(875,451,190,48)?mix(accent,WHITE,0.3f):accent);
            c.center("Применить",970,475,16,true,0xff120e1a);
            ui.button(875,451,190,48,this::apply);
            panel(c,327,561,426,48);
            c.center("Перетащите для поворота   ·   Колесо для масштаба",540,585,14,false,WHITE);
            c.end(width,height,ox,oy,scale,Math.min(1,t*8),t);
        }catch(RuntimeException | LinkageError e){OrbitClient.LOG.warn("Orbit: wardrobe closed",e);close();}
    }
    private static void panel(Canvas c,int x,int y,int w,int h){
        c.shadow(x,y+8,w,h,19,27,0x7404000a);
        c.gradient(x,y,w,h,19,0xf71c1928,0xf410101a,false);c.stroke(x,y,w,h,19,1,0x38f1eeff);
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        ui.press(px(x),py(y),button);rotating=button==0 && !ui.busy();return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button){
        rotating=false;ui.release(px(x),py(y),button);return true;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(rotating){yaw+=(float)dx*0.5f/scale;pitch=Math.clamp(pitch+(float)dy*0.34f/scale,-45,55);}
        else ui.drag(px(x),py(y));return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){distance=Math.clamp(distance-(float)dy*0.19f,1.5f,5f);return true;}
    @Override public boolean keyPressed(int key,int scan,int mods){
        switch(key){
            case GLFW_KEY_ESCAPE->close();case GLFW_KEY_ENTER->apply();
            case GLFW_KEY_UP->choose(set-1);case GLFW_KEY_DOWN->choose(set+1);
            case GLFW_KEY_LEFT->yaw-=15;case GLFW_KEY_RIGHT->yaw+=15;
        }
        return true;
    }
}

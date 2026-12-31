package com.fxk.orbit.ui;

import com.fxk.orbit.gpu.Canvas;
import com.fxk.skins.SkinTextures;
import com.fxk.skins.SkinsRegistry;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;

import static com.fxk.orbit.ui.Style.*;
import static org.lwjgl.glfw.GLFW.*;

final class SkinStudio {
    private static final List<String> TARGETS=List.of("talismans","swords","weapons","items");
    private static final int X=195,Y=126,CELL=26,SIZE=CELL*16;
    private final Dialogs.ColorPicker picker=new Dialogs.ColorPicker();
    private final PixelGrid grid=new PixelGrid();
    private final TextInput name=new TextInput("",24);
    private String target,status="",overwrite="";
    private int tool,paint;
    private boolean focus,stroke,mirror;

    SkinStudio(String category,SkinArt.Card card,SkinArt art) {
        target=category;picker.set(0xffb298ff);
        if(card!=null && art.pixels(card).length==256)System.arraycopy(art.pixels(card),0,grid.pixels,0,256);
        name.set(card!=null && card.custom()?card.id().substring(7):"my_"+category);
    }

    private void save(BiConsumer<String,String> done) {
        String id=SkinTextures.sanitizeName(name.value());
        if(id.isEmpty()){status="Имя: a–z, цифры, _";return;}
        if(Arrays.stream(grid.pixels).noneMatch(p->(p>>>24)>0)){status="Нарисуйте хотя бы один пиксель";return;}
        if(Files.exists(SkinTextures.customFile(id)) && !id.equals(overwrite)){
            overwrite=id;status="Повторите для замены "+id+".png";return;
        }
        var saved=SkinTextures.saveCustom(id,grid.pixels);
        if(saved==null || !SkinTextures.hasCustom(saved)){status="Не удалось сохранить PNG";return;}
        done.accept(target,saved);
    }

    void draw(Canvas c,Controls ui,Style style,float time,Runnable back,BiConsumer<String,String> done){
        Icon.PALETTE.draw(c,38,38,29,style.light);
        c.text("Студия",65,38,23,true,WHITE);
        c.text("16 × 16",178,38,16,false,MUTED);
        c.text("Имя PNG",337,38,15,false,MUTED);
        c.rect(427,18,238,40,10,FIELD);c.stroke(427,18,238,40,10,1,focus?style.accent:DIVIDER);
        if(focus)name.draw(c,440,38,214,15,time,style);else c.text(c.fit(name.value(),15,false,214),440,38,15,false,WHITE);
        ui.button(427,18,238,40,()->{focus=true;name.select();});
        button(c,ui,style,684,18,194,40,SkinsRegistry.category(target).display+"  →",false,()->target=TARGETS.get((TARGETS.indexOf(target)+1)%4));
        button(c,ui,style,908,18,150,40,"К коллекции",false,back);
        c.text("ИНСТРУМЕНТЫ",23,108,12,true,FAINT);
        String[] tools={"Карандаш","Ластик","Заливка","Пипетка"};
        for(int i=0;i<4;i++){
            int index=i;button(c,ui,style,20,128+i*48,147,40,tools[i],tool==i,()->tool=index);
        }
        button(c,ui,style,20,337,147,40,"Симметрия",mirror,()->mirror=!mirror);
        button(c,ui,style,20,410,147,38,"Отменить",false,()->grid.undo(false));
        button(c,ui,style,20,456,147,38,"Повторить",false,()->grid.undo(true));
        button(c,ui,style,20,502,147,38,"Очистить",false,()->{grid.begin();Arrays.fill(grid.pixels,0);grid.end();});
        c.stroke(X-6,Y-6,SIZE+12,SIZE+12,9,1.4f,DIVIDER);
        for(int i=0;i<256;i++) {
            int x=X+i%16*CELL,y=Y+i/16*CELL;
            c.tile(x,y,CELL,CELL,(i+i/16)%2==0?0xff262635:0xff333445);
            c.tile(x,y,CELL,CELL,grid.pixels[i]);
            if(ui.over(x,y,CELL,CELL))c.stroke(x,y,CELL,CELL,1,1.5f,WHITE);
        }
        if(mirror)c.tile(X+SIZE/2-1,Y,2,SIZE,0xb4ffffff);
        c.center("ЛКМ — рисовать    ·    ПКМ — стереть    ·    Ctrl + Z — отменить",X+SIZE/2,582,14,false,MUTED);
        c.tile(638,78,1,542,DIVIDER);
        c.text("ЦВЕТ",663,108,12,true,FAINT);
        picker.draw(c,ui,663,126,388);
        for(int i=0;i<12;i++) {
            int color=i==10?WHITE:i==11?0xff090a0f:hsv(i/10f,0.68f,1f);
            c.rect(663+i*33,406,25,25,6,color);
            ui.button(660+i*33,402,31,33,()->{picker.set(color);tool=0;});
        }
        c.rect(663,455,143,143,14,FIELD);
        SkinArt.image(c,grid.pixels,734,526,113);
        c.text("Предпросмотр",826,472,16,true,WHITE);
        c.text(c.fit(SkinTextures.sanitizeName(name.value())+".png",14,false,226),826,500,14,false,MUTED);
        c.text(c.fit(status,13,false,231),826,528,13,false,GOLD);
        button(c,ui,style,826,553,226,45,"Сохранить и применить",true,()->save(done));
    }

    private void button(Canvas c,Controls ui,Style style,int x,int y,int w,int h,String label,boolean on,Runnable action){
        c.rect(x,y,w,h,11,on?style.accent:ui.over(x,y,w,h)?HOVER:FIELD);
        c.center(label,x+w/2f,y+h/2f,15,on,on?0xff110f19:TEXT);ui.button(x,y,w,h,action);
    }
    private static int cell(float x,float y){
        if(x<X || x>=X+SIZE || y<Y || y>=Y+SIZE)return -1;
        return (int)(x-X)/CELL+16*((int)(y-Y)/CELL);
    }
    boolean press(float x,float y,int button){
        focus=false;int at=cell(x,y);if(at<0)return false;
        if(button==2 || (button==0 && tool==3)) {
            picker.set(grid.pixels[at]);tool=0;return true;
        }
        grid.begin();paint=button==1 || tool==1?0:picker.rgb();
        if(tool==2 && button==0){grid.fill(at,paint);grid.end();}
        else {stroke=true;drag(x,y);}
        return true;
    }
    void endStroke(){if(stroke)grid.end();stroke=false;}
    void drag(float x,float y){if(stroke)grid.line(cell(x,y),paint,mirror);}
    void type(char ch){if(focus){name.type(String.valueOf(ch));overwrite="";status="";}}
    boolean key(int key,int mods,Menu.Host clipboard){
        if(focus){
            if(key==GLFW_KEY_ENTER || key==GLFW_KEY_ESCAPE)focus=false;
            else name.key(key,mods,clipboard);
            return true;
        }
        if((mods&GLFW_MOD_CONTROL)!=0 && (key==GLFW_KEY_Z || key==GLFW_KEY_Y)){
            grid.undo(key==GLFW_KEY_Y || (mods&GLFW_MOD_SHIFT)!=0);return true;
        }
        return false;
    }
}

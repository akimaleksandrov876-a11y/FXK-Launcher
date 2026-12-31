package com.fxk.orbit.ui;

import com.fxk.orbit.gpu.Canvas;
import com.fxk.orbit.ui.Catalog.Appearance;
import com.fxk.orbit.ui.Catalog.Feature;
import com.fxk.orbit.weather.Weather;
import com.fxk.orbit.look.Outfit;

import java.util.Locale;

import static com.fxk.orbit.ui.Style.*;

/** Procedural previews read the same settings as the world effects without changing game state. */
final class Preview {
    private static final String[] MODES = {"Обзор", "Эффект", "Затухание"};
    private int mode;
    private float phase;

    void draw(Canvas c, Controls ui, Style style, Appearance decor, Feature feature,
              float x, float y, float w, float h, float time, float dt) {
        String id = feature.id();
        float cx = x+w/2, cy = y+h*0.49f;
        float power = mode == 1 ? 1.4f : mode == 2 ? 0.42f : 1f;
        int color = tint(feature, style);
        c.sky(x,y,w,h,15,color);
        c.clip(x+3,y+3,w-6,h-6);
        for (int i=0; i<(id.equals("local:weather") ? 0 : 67); i++) {
            float px = x + 8 + ((i*307.72f) % (w-16));
            float py = y + 6 + ((i*i*13.1f) % (h*0.51f));
            float light = 0.62f + 0.34f*sin(time*1.3f+i*2.9);
            sparkle(c,px,py,i%8 == 0 ? 2.8f : 0.72f,alpha(WHITE,light));
        }
        phase += dt * number(feature,"Speed",1) * power;
        switch (id) {
            case "local:cosmetics" -> wings(c,feature,cx,cy,phase,color);
            case "orbit:skin-deep" -> {
                float drift=number(feature,"Разлёт частиц",55)*0.45f*(1+sin(phase*1.6f));
                for(int i=0;i<180;i++){
                    int k=i/12,j=i%12;
                    if(k<4 && (j<4 || j>7) || k>9 && (j<3 || j>8))continue;
                    float u=cx+(j-5.5f)*6+sin(i*2.41f+phase)*drift;
                    float v=cy+(k-7)*6+cos(i*0.71f+phase)*drift*0.44f;
                    c.rect(u-2.8f,v-2.8f,5.6f,5.6f,1,mix(k<4?GOLD:k<10?style.light:style.bright,WHITE,0.22f+0.18f*sin(i)));
                }
            }
            case "local:weather" -> weather(c,feature,x,y,w,h,phase);
            case "local:custom-sky", "local:world-tweaks" -> {
                float hour = number(feature,"Time (hours)",16);
                float angle = (hour-6)*(float)Math.PI/12;
                float px = cx - cos(angle)*94, py = cy - Math.abs(sin(angle))*32;
                String preset=label(feature,id.equals("local:custom-sky")?"Preset":"Mode");
                int moon = hour < 6 || hour > 18 ? 0xffd4efff : 0xffffedca;
                if(preset.contains("Aurora"))for(int i=0;i<110;i++){
                    float ty=y+34+10*sin(i*0.095+phase*0.43)+4*cos(i*0.28+phase*0.6);
                    c.gradient(x+i*w/110,ty-20,w/110+0.3f,26+7*cos(i*0.04+phase),1,0x0043ffe7,alpha(color,0.52f+0.16f*cos(i*1.5)),false);
                }
                c.shadow(px-15,py-15,30,30,15,35,alpha(moon,number(feature,"Яркость неба",100)*0.0045f));
                c.dot(px,py,15,moon);
                if(preset.equals("Crimson Eclipse")){c.dot(px-0.9f,py,14.3f,0xff210d26);c.ring(px,py,16,1,0xdfff8843);}
            }
            case "local:totem-pop-animation" -> {
                String kind=label(feature,"Animation");
                float t=phase*0.62f%1,radius=(1-(1-t)*(1-t))*58;
                int tint=kind.equals("Sakura")?0xffff8abe:kind.equals("Helix Tornado")?0xff4effc8:0xffffcf58;
                for(int i=0;i<68;i++){
                    float a=i*2.39996f+phase,k=i/67f;
                    float radiusX=radius*(0.5f+k*0.57f);
                    float px=cx+cos(a)*radiusX,py=cy+sin(a)*radiusX;
                    if(kind.equals("Helix Tornado")){px=cx+cos(k*16+phase)*radiusX;py=cy+(0.5f-k)*100;}
                    sparkle(c,px,py,3.1f,alpha(tint,1-t*t));
                }
                if(kind.equals("Gyro Rings") || kind.equals("Random"))for(int i=0;i<3;i++)Icon.ellipse(c,cx,cy,radius,14,t*4+i,2,alpha(tint,1-t*t));
            }
            case "local:item-glow" -> {
                float blur = number(feature,"Thickness",0.07f) * 150;
                c.shadow(cx-18,cy-18,36,36,12,blur,alpha(color,0.94f));
                Icon.CUBE.draw(c,cx,cy,48,color);
            }
            case "local:future-particles", "local:hit-particles" -> {
                planet(c,cx,cy-4,0.85f,phase,color);
                particles(c,feature,x,y,w,h,phase,power,color);
            }
            default -> {
                if (Icon.module(feature) == Icon.CROSSHAIR) {
                    Icon.CROSSHAIR.draw(c,cx,cy,50+sin(phase*3)*5,WHITE);
                    Icon.ellipse(c,cx,cy+24,35,7,0,2,color);
                } else {
                    float zoom = id.equals("local:zoom") ? 0.6f + number(feature,"Strength",4)*0.09f : 1;
                    planet(c,cx,cy-4,zoom,phase,color);
                }
            }
        }
        if (decor.vines()) {
            vine(c,x+2,y+h-6,1,decor,time);
            vine(c,x+w-2,y+h-6,-1,decor,time);
        }
        c.unclip();
        c.stroke(x,y,w,h,15,1,0x25dddfff);
        float bx = x+12, by = y+12, bw = c.width(MODES[mode],12,true)+50;
        c.rect(bx,by,bw,26,9,ui.over(x,y,w,h) ? 0xdd161723 : 0x99111322);
        c.dot(bx+13,by+13,3.1f,feature.enabled() ? GREEN : style.light);
        c.text(MODES[mode],bx+23,by+13,12,true,WHITE);
        Icon.NEXT.draw(c,bx+bw-12,by+13,11,WHITE);
        for (int i=0; i<3; i++) c.dot(x+w-38+10*i,y+h-14,i==mode?3:2,i==mode?WHITE:0x64ffffff);
        ui.click(x,y,w,h,button -> mode = Math.floorMod(mode + (button==1 ? -1 : 1),3));
    }

    private static void vine(Canvas c, float x, float y, int side, Appearance decor, float t) {
        float px = x, py = y;
        for (int i=1; i<=11; i++) {
            float wind = sin(i*0.7f + t*decor.vineSpeed()) * decor.vineScale();
            float nx = x + side*(6*i + 3*wind), ny = y - (11 + i*2 + 8*wind)*decor.vineScale();
            int color = alpha(decor.leaves(),0.42f-i*0.022f);
            c.line(px,py,nx,ny,1.3f,color);
            float tip = ny + (i%2==0 ? 9 : -9)*decor.vineScale();
            c.triangle(nx-3*side,ny+1,nx+4*side,ny,nx+5*side,tip,color);
            px = nx;
            py = ny;
        }
    }

    static void planet(Canvas c, float x, float y, float scale, float time, int color) {
        float r = 32*scale;
        float tilt = -0.29f + 0.045f*sin(time*0.55f);
        c.shadow(x-r,y-r,r*2,r*2,r,26,alpha(color,0.65f));
        Icon.ellipse(c,x,y,2.46f*r,0.57f*r,tilt,1.1f,alpha(WHITE,0.19f));
        c.gradient(x-r,y-r,r*2,r*2,r,mix(WHITE,color,0.17f),mix(color,0xff1d2049,0.76f),false);
        c.ring(x,y,r,1.1f,alpha(WHITE,0.64f));
        c.dot(x-r*0.33f,y-r*0.49f,r*0.14f,0x24ffffff);
        c.dot(x-r*0.55f,y-r*0.20f,r*0.07f,0x2affffff);
        // Front of the ring crosses the planet; the rear vanishes behind it.
        float px = 0, py = 0;
        for (int i=0; i<=80; i++) {
            float u = cos(i*Math.PI/40)*r*1.95f, v = sin(i*Math.PI/40)*r*0.40f;
            float nx = x+u*cos(tilt)-v*sin(tilt), ny = y+u*sin(tilt)+v*cos(tilt);
            if (i>0 && (v>=0 || u*u+v*v > r*r)) c.line(px,py,nx,ny,2.3f*scale,mix(WHITE,color,0.28f));
            px = nx;
            py = ny;
        }
        float u = cos(time*0.9f)*r*2.46f, v = sin(time*0.9f)*r*0.57f;
        float sx = x+u*cos(tilt)-v*sin(tilt), sy = y+u*sin(tilt)+v*cos(tilt);
        c.shadow(sx-2,sy-2,4,4,2,8,0xb6fefaff);
        c.dot(sx,sy,3.5f*scale,WHITE);
    }

    private static void wings(Canvas c, Feature f, float x, float y, float time, int color) {
        String wings = label(f,"Wings");
        int tint = switch (wings) {
            case "Demon", "Demon 3D", "Phoenix" -> 0xffff6b80;
            case "Angel", "Angel 3D" -> 0xffffefce;
            case "Black" -> 0xff35344c;
            case "Crystal", "Fairy" -> 0xff78eaff;
            default -> color;
        };
        float flap = sin(time*3*number(f,"Flap speed",1)) * number(f,"Flap amount",1);
        float scale = number(f,"Wing scale",1);
        int look=Outfit.SETS.indexOf(label(f,"Комплект"));
        if(look>0){
            tint=Outfit.main(look);scale=number(f,"Размах крыльев",100)*0.01f;
            wings=(Outfit.parts(look)&1)!=0?"Orbit":"None";
            if((Outfit.parts(look)&2)!=0)c.ring(x,y-33,8,2,tint);
            if((Outfit.parts(look)&8)!=0)c.rect(x+49,y+17+sin(time*3)*4,14,14,3,tint);
        }
        if (!wings.equalsIgnoreCase("none") && !wings.equalsIgnoreCase("off")) {
            for (int side=-1; side<=1; side+=2) {
                for (int i=0; i<7; i++) {
                    float tipX = x + side*(60 - i*6 + 5*flap)*scale;
                    float tipY = y + (i*9 - 40 - 8*flap)*scale;
                    int shade = mix(tint,WHITE,0.6f-i*0.08f);
                    c.triangle(x+side*3,y+11,x+side*26*scale,tipY+9,tipX,tipY,shade);
                    c.line(x+side*6,y+9,tipX,tipY,1.4f,shade);
                }
            }
        }
        c.rect(x-9,y-23,18,18,3,WHITE);
        c.rect(x-9,y-3,18,24,3,WHITE);
        for (int side=-1; side<=1; side+=2) {
            c.rect(x+side*14-3.5f,y-3,7,22,2,0xffd2d4ef);
            c.rect(x+side*5-4,y+22,8,17,2,0xffc1c3ea);
        }
    }

    private static void particles(Canvas c, Feature feature, float x, float y, float w, float h, float t, float power, int accent) {
        int count = (int)(number(feature,"Density",number(feature,"Count",20)*2)*power);
        float speed = number(feature,"Fall speed",0.035f)*800;
        float radius = number(feature,"Size",1);
        String mode = label(feature,"Mode").toLowerCase(Locale.ROOT);
        int paint = switch(mode){
            case "sakura","сакура"->0xffffbada;
            case "листья"->0xffc8f389;
            case "пыльца","светлячки"->GOLD;
            case "черепки"->0xffffbd8e;
            default->mix(accent,WHITE,0.72f);
        };
        for (int i=0; i<Math.min(count,220); i++) {
            float px = x+8+((i*137.81f)%(w-16))+sin(i*2.34f+t)*6;
            float py = y+8+(i*49.12f+t*speed*(0.5f+(i%5)*0.19f))%(h-16);
            float r = radius * (1.1f+0.65f*sin(i*1.67f+t));
            int color = alpha(paint,0.51f + 0.36f*sin(t*2+i));
            if(mode.equals("светлячки"))c.shadow(px-r,py-r,r*2,r*2,r,8,alpha(paint,0.64f));
            if(mode.equals("листья") || mode.contains("сакур") || mode.equals("sakura"))c.line(px,py,px+3*r*cos(i+t),py+2*r,2*r,color);
            else if (i%6 == 0) sparkle(c,px,py,r*2.8f,color);
            else c.dot(px,py,r,color);
        }
    }

    private static void weather(Canvas c, Feature f, float x, float y, float w, float h, float time) {
        Weather sky=Weather.of(label(f,"Погода"));
        boolean snow=sky.frozen(), gust=sky==Weather.BLIZZARD;
        float wind = number(f,"Ветер",30)*0.082f+(gust?11:0);
        int count = (int)(number(f,"Сила осадков",60)*(gust?2:1));
        float mist=number(f,"Плотность дымки",50)*0.0034f;
        c.gradient(x,y,w,h-13,13,alpha(sky.cloud,0.27f),alpha(sky.haze,mist),false);
        int moon=sky==Weather.HALLOWEEN?0xffff954d:sky==Weather.AUTUMN?0xffffd98b:0xffdceaff;
        c.shadow(x+w-101,y+31,32,32,16,23,alpha(moon,0.55f));
        c.dot(x+w-85,y+47,16,alpha(moon,0.93f));
        if(sky==Weather.STORM && number(f,"Частота молний",42)>0) {
            float px=x+w*0.58f,py=y;
            for(int i=0;i<8;i++) {
                float nx=px+sin(i*4.8f)*16-4,ny=py+12;
                c.line(px,py,nx,ny,5,0x4288afff);c.line(px,py,nx,ny,1.6f,0xf1d6efff);px=nx;py=ny;
            }
        }
        for(int j=0;j<22;j++) {
            float px=x+12+j*19.6f,py=y+h-17,sz=8+22*Math.abs(sin(j*1.59f))*Math.abs(j-11)/11f;
            int tree=sky==Weather.AUTUMN?(j%2==0?0xffbe541d:0xffdb9936):0xff101525;
            for(int k=0;k<3;k++)c.triangle(px-sz*0.42f,py-k*sz*0.31f,px,py-(0.83f+k*0.31f)*sz,px+sz*0.42f,py-k*sz*0.31f,tree);
        }
        for (int i=0; i<count; i++) {
            float speed=0.8f+0.23f*cos(i*3.46f);
            float px=x+5+((1+sin(i*78.24+2))*839.41f+wind*time*6*speed)%(w-10);
            float py=y+4+((1+cos(i*49.63))*329.34f+time*speed*(sky.wet()?150:gust?60:29))%(h-12);
            if(snow) sparkle(c,px,py,i%6==0?3.3f:1+i%3*0.2f,0xdfffffff);
            else if(sky.wet()) c.line(px,py,px+wind*0.65f,py+10,1.15f,0x99c1e3ff);
            else if(sky==Weather.AUTUMN) c.line(px,py,px+cos(time+i)*5,py+3,2.8f,i%2==0?0xffff812b:0xffffcc55);
            else {c.shadow(px-1,py-1,2,2,1,5,0x92ff7021);c.dot(px,py,1.4f,0xffffae4b);}
        }
    }

    private static void sparkle(Canvas c, float x, float y, float r, int color) {
        if (r < 1.5f) c.dot(x,y,r,color);
        else {
            c.line(x-r,y,x+r,y,1,color);
            c.line(x,y-r,x,y+r,1,color);
            c.dot(x,y,r*0.43f,color);
        }
    }

    private static String label(Feature f, String name) {
        for (var option : f.options()) if (option.name().equalsIgnoreCase(name)) return option.label();
        return "";
    }

    private static float number(Feature f, String name, float fallback) {
        for (var option : f.options()) {
            if (option.name().equalsIgnoreCase(name) && option.value() instanceof Number n && Float.isFinite(n.floatValue())) {
                return n.floatValue();
            }
        }
        return fallback;
    }

    private static int tint(Feature f, Style style) {
        if (f.id().equals("local:weather")) return 0xff000000|Weather.of(label(f,"Погода")).haze;
        if(f.id().equals("local:world-tweaks"))return switch(label(f,"Mode")){
            case "Aurora"->0xff50ffbf;case "Starry Night"->0xff5e7aff;case "Crimson Eclipse"->0xffe3572e;
            case "Thunderstorm"->0xff7289bc;case "Sakura"->0xffff82c1;case "Void Nebula"->0xffc788ff;default->0xff74ccff;
        };
        if (f.id().equals("local:custom-sky")) return switch (label(f,"Preset")) {
            case "Aurora", "Emerald Cosmos" -> 0xff43e9ad;
            case "Cyan Aurora", "Ice Teal" -> 0xff61deff;
            case "Deep Blue Nebula" -> 0xff508aff;
            case "Magenta Rose" -> 0xffff81d5;
            case "Crimson Nebula" -> 0xffff5d7d;
            case "Golden Dust" -> 0xffffbc61;
            case "Void Minimal" -> 0xff505573;
            default -> style.accent;
        };
        for (var option : f.options()) {
            if (option.visible() && option.kind() == Catalog.Kind.COLOR && option.value() instanceof Number color) {
                return 0xff000000 | color.intValue();
            }
        }
        return style.accent;
    }
}

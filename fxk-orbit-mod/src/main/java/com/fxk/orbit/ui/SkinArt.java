package com.fxk.orbit.ui;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.gpu.Canvas;
import com.fxk.skins.SkinTextures;
import com.fxk.skins.SkinsRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static com.fxk.orbit.ui.Style.*;

/** Resolve the same resources used on the held item, including the user's resource packs. */
final class SkinArt {
    private final Map<String,int[]> cache=new HashMap<>();
    private static final int[] EMPTY=new int[0];

    record Card(String category,String id,String title,String image,int color) {
        String key() { return category+"/"+id; }
        boolean off() {return id.equals("none");}
        boolean custom() {return id.startsWith("custom:");}
    }

    static Card card(String cat,SkinsRegistry.Option o) {
        String art=o.id.equals("none") ? "" : switch(cat) {
            case "talismans" -> "item/"+(o.tex!=null?o.tex:"talisman_krushitel");
            case "armor" -> "entity/equipment/humanoid/"+o.tex;
            case "swords" -> "item/"+o.tex;
            case "weapons" -> "item/weapon_"+o.style+"_mace";
            case "items" -> "art_food".equals(o.style)?"item/art_food_golden_apple":
                    "art_debris".equals(o.style)?"item/art_debris_nether_star":"";
            default -> "";
        };
        int accent=o.color3!=0?o.color3:o.color;
        if (accent==0) accent=switch(o.id.substring(o.id.lastIndexOf('_')+1)) {
            case "tiran","gold","auto","food" -> 0xffffc65c;
            case "blood","red","yarost","ruby","nether","demon" -> 0xffff6170;
            case "blue","frost","vihr","karatel" -> 0xff62cafc;
            case "neon","krushitel" -> 0xff4cebd4;
            case "emerald","green" -> 0xff65ee95;
            case "white","debris" -> WHITE;
            case "none" -> MUTED;
            default -> 0xffc085ff;
        };
        return new Card(cat,o.id,o.id.equals("none")?"Оригинал":o.id.equals("auto")?"По названию":o.display,art,accent);
    }

    void clear() { cache.clear(); }

    int[] pixels(Card card) {
        if (card.image.isEmpty()) return EMPTY;
        return cache.computeIfAbsent(card.image,this::read);
    }

    private int[] read(String path) {
        if(path.startsWith("custom:")) {
            var image=SkinTextures.loadPixels(path.substring(7));
            return image==null?EMPTY:image;
        }
        try(var input=MinecraftClient.getInstance().getResourceManager().open(SkinTextures.tex(path));
            var img=NativeImage.read(input)) {
            int[] p=new int[256];
            int w=img.getWidth(),h=img.getHeight();
            if(path.startsWith("entity/") && w>=64 && h>=32) {
                for(int y=0;y<12;y++)for(int x=0;x<16;x++) {
                    int u=x<4?44+x:x>=12?59-x:x+16;
                    p[(y+2)*16+x]=img.getColorArgb(u*w/64,(20+y)*h/32);
                }
            } else for(int y=0;y<16;y++) for(int x=0;x<16;x++) p[y*16+x]=img.getColorArgb(x*w/16,y*h/16);
            return p;
        } catch(IOException | RuntimeException ex) {
            OrbitClient.LOG.warn("Could not preview skin {}",path,ex);
            return EMPTY;
        }
    }

    static void image(Canvas c,int[] p,float x,float y,float size) {
        float unit=size/16;
        for (int i=0;i<p.length;) {
            int start=i, color=p[i++];
            while(i%16!=0 && i<p.length && p[i]==color)i++;
            if(color>>>24!=0)c.tile(x+(start%16-8)*unit,y+(start/16-8)*unit,unit*(i-start),unit,color);
        }
    }

    static Icon icon(String category) {
        return switch(category) {
            case "swords" -> Icon.SWORD;
            case "armor" -> Icon.PERSON;
            case "weapons" -> Icon.BOLT;
            case "items" -> Icon.CUBE;
            case "sky" -> Icon.MOON;
            case "grass" -> Icon.CLOUD;
            case "fire" -> Icon.SUN;
            case "hud" -> Icon.CROSSHAIR;
            case "optimizer" -> Icon.SLIDERS;
            case "themes" -> Icon.PALETTE;
            default -> Icon.SPARK;
        };
    }

    void draw(Canvas c,Card card,float x,float y,float size,float time) {
        int tint=card.id.endsWith("rainbow") ? hsv(time*0.13f,0.7f,1):card.color;
        c.shadow(x-size*0.24f,y-size*0.24f,size*0.48f,size*0.48f,size,0.45f*size,alpha(tint,card.off()?0.08f:0.23f));
        if(card.id.equals("auto")) {
            for(int k=0;k<3;k++) {
                String key=SkinsRegistry.TALISMAN_ORDER[(k*3+(int)(time/2))%8];
                image(c,cache.computeIfAbsent("item/talisman_"+key,this::read),x+(k==2?0:k==0?-1:1)*size*0.35f,
                        y+(k==2?0.08f:-0.12f)*size,size*(k==2?0.77f:0.59f));
            }
        } else if(!card.image.isEmpty()) {
            if(card.category.equals("weapons") && !card.custom()) {
                image(c,cache.computeIfAbsent(card.image.replace("_mace","_trident"),this::read),x+size*0.22f,y,size*0.77f);
                x-=size*0.21f; size*=0.85f;
            }
            image(c,pixels(card),x,y,size);
        } else if(card.off()) {
            c.ring(x,y,size*0.265f,2.2f,FAINT);
            c.line(x-size*0.18f,y+size*0.18f,x+size*0.18f,y-size*0.18f,2.2f,FAINT);
        } else if(card.category.equals("sky")) {
            c.sky(x-size*0.72f,y-size*0.42f,size*1.44f,size*0.84f,10,tint);
        } else if(card.category.equals("themes") && !card.id.equals("theme_off")) {
            var preset=SkinsRegistry.themeById(card.id);
            int i=0;
            for(String cat:new String[]{"armor","swords","weapons"}) {
                var p=card(cat,SkinsRegistry.findOption(cat,preset.active.get(cat)));
                image(c,pixels(p),x+size*(i-1)*0.395f,y+size*(i==1?-0.12f:0.14f),size*0.63f);i++;
            }
        } else icon(card.category).draw(c,x,y,size*0.58f,tint);
    }
}

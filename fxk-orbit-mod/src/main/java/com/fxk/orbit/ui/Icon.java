package com.fxk.orbit.ui;

import com.fxk.orbit.gpu.Canvas;

import java.util.Locale;

import static com.fxk.orbit.ui.Style.*;

/** Small vector icons on a 24-unit grid, independent of the installed system fonts. */
enum Icon {
    EYE, SWORD, BOLT, PERSON, GRID, SLIDERS, STAR, ON, ORBIT, SEARCH, CLOSE, UP, DOWN, NEXT,
    CHECK, KEY, SUN, MOON, SPARK, WINGS, CLOUD, CROSSHAIR, CUBE, MUSIC, HEART, CLOCK, PALETTE;

    static Icon category(Catalog.Category category) {
        return switch (category) {
            case RENDER -> EYE;
            case COMBAT -> SWORD;
            case MOVEMENT -> BOLT;
            case PLAYER -> PERSON;
            case MISC -> GRID;
            case CLIENT -> SLIDERS;
        };
    }

    static Icon module(Catalog.Feature feature) {
        String key = feature.name().toLowerCase(Locale.ROOT).replace(" ", "");
        if (key.contains("sky")) return MOON;
        if (key.contains("weather") || key.contains("fog")) return CLOUD;
        if (key.contains("cosmetic") || key.contains("elytra")) return WINGS;
        if (key.contains("glow") || key.contains("bright") || key.contains("light")) return SUN;
        if (key.contains("particle") || key.contains("effect") || key.contains("future")) return SPARK;
        if (key.contains("target") || key.contains("crosshair") || key.contains("aim")) return CROSSHAIR;
        if (key.contains("sound") || key.contains("lyrics") || key.contains("music")) return MUSIC;
        if (key.contains("timer") || key.contains("world") || key.contains("time")) return CLOCK;
        if (key.contains("model") || key.contains("block") || key.contains("item") || key.equals("skindeep")) return CUBE;
        if (key.contains("skin") || key.contains("color") || key.contains("theme")) return PALETTE;
        if (key.contains("health") || key.contains("damage")) return HEART;
        if (key.contains("zoom")) return SEARCH;
        if (key.contains("animat") || key.contains("player")) return PERSON;
        if (key.contains("overlay") || key.contains("hud") || key.contains("inventory")) return GRID;
        if (key.contains("bind") || key.contains("key")) return KEY;
        return category(feature.category());
    }

    void draw(Canvas c, float x, float y, float size, int color) {
        float s = size / 24, w = 1.9f * s;
        switch (this) {
            case EYE -> {
                path(c,x,y,s,color, -11,0,-8,-4,-4,-6,0,-7,4,-6,8,-4,11,0,8,4,4,6,0,7,-4,6,-8,4,-11,0);
                c.ring(x,y,3.9f*s,w,color);
            }
            case SWORD -> {
                path(c,x,y,s,color, -5,1,5,-9,10,-10,9,-5,-1,5);
                path(c,x,y,s,color, -8,-2,2,8);
                path(c,x,y,s,color, -3,3,-9,9);
                path(c,x,y,s,color, -10,8,-8,10);
            }
            case BOLT -> path(c,x,y,s,color, 2,-11,-9,2,-1,2,-2,11,9,-2,1,-2,2,-11);
            case PERSON -> {
                c.ring(x,y-5*s,5*s,w,color);
                path(c,x,y,s,color, -9,9,-9,7,-7,4,-4,3,4,3,7,4,9,7,9,9);
            }
            case GRID -> {
                for (int i=0; i<4; i++) c.stroke(x+(i%2*11-9)*s,y+(i/2*11-9)*s,7*s,7*s,2*s,w,color);
            }
            case SLIDERS -> {
                for (int i=-1; i<=1; i++) {
                    float py = y+i*7*s, px = x+(i==0 ? -4 : 4)*s;
                    c.line(x-9*s,py,px-2.5f*s,py,w,color);
                    c.line(px+2.5f*s,py,x+9*s,py,w,color);
                    c.ring(px,py,3.4f*s,w,color);
                }
            }
            case STAR -> star(c,x,y,size,color,false);
            case ON -> {
                path(c,x,y,s,color, -5,-8,-8,-5,-9,-1,-8,4,-5,8,0,9,5,8,8,4,9,-1,8,-5,5,-8);
                path(c,x,y,s,color, 0,-10,0,0);
            }
            case ORBIT -> {
                c.ring(x,y,7.5f*s,w,color);
                ellipse(c,x,y,12*s,3.4f*s,-0.52f,1.5f*s,color);
                c.dot(x+8*s,y-8*s,1.5f*s,color);
            }
            case SEARCH -> {
                c.ring(x-s*1.8f,y-s*1.8f,8.2f*s,w,color);
                path(c,x,y,s,color, 4,4,10,10);
            }
            case CLOSE -> {
                path(c,x,y,s,color, -7,-7,7,7);
                path(c,x,y,s,color, -7,7,7,-7);
            }
            case UP -> path(c,x,y,s,color, -7,3,0,-4,7,3);
            case DOWN -> path(c,x,y,s,color, -7,-3,0,4,7,-3);
            case NEXT -> path(c,x,y,s,color, -3,-7,4,0,-3,7);
            case CHECK -> path(c,x,y,s,color, -9,0,-3,6,9,-6);
            case KEY -> {
                c.stroke(x-11*s,y-7.5f*s,22*s,15*s,3*s,w,color);
                for (int i=-1; i<=1; i++) c.dot(x+5*i*s,y-2*s,1.3f*s,color);
                path(c,x,y,s,color, -5,3,5,3);
            }
            case SUN -> {
                c.ring(x,y,5.8f*s,w,color);
                for (int i=0; i<8; i++) {
                    float u = cos(i*Math.PI/4)*s, v = sin(i*Math.PI/4)*s;
                    c.line(x+8*u,y+8*v,x+10*u,y+10*v,w,color);
                }
            }
            case MOON -> path(c,x,y,s,color, -1,-9,-6,-7,-9,-3,-9,2,-7,6,-3,9,2,9,7,6,9,1,5,2,1,1,-2,-2,-2,-6,-1,-9);
            case SPARK -> {
                path(c,x,y,s,color, -2,-8,0,-1,6,1,0,3,-2,10,-4,3,-10,1,-4,-1,-2,-8);
                path(c,x,y,s,color, 7,-10,7,-4);
                path(c,x,y,s,color, 4,-7,10,-7);
            }
            case WINGS -> {
                for (int side : new int[]{-1,1}) {
                    path(c,x,y,s,color, 0,6,side*3,-2,side*10,-7,side*9,0,side*5,5,0,6);
                    path(c,x,y,s,color, side*2,4,side*6,0);
                }
            }
            case CLOUD -> path(c,x,y,s,color, -6,6,-10,4,-11,0,-9,-3,-6,-4,-4,-7,0,-8,4,-6,6,-2,9,-1,11,2,9,5,6,6,-6,6);
            case CROSSHAIR -> {
                c.ring(x,y,8.6f*s,w,color);
                for (int i : new int[]{-1,1}) {
                    c.line(x+6*i*s,y,x+11*i*s,y,w,color);
                    c.line(x,y+6*i*s,x,y+11*i*s,w,color);
                }
                c.dot(x,y,1.6f*s,color);
            }
            case CUBE -> {
                path(c,x,y,s,color, 0,-10,9,-5,9,5,0,10,-9,5,-9,-5,0,-10);
                path(c,x,y,s,color, -9,-5,0,0,9,-5);
                path(c,x,y,s,color, 0,0,0,10);
            }
            case MUSIC -> {
                path(c,x,y,s,color, -4,6,-4,-6,8,-9,8,3);
                c.ring(x-7*s,y+6*s,3.9f*s,w,color);
                c.ring(x+5*s,y+3*s,3.9f*s,w,color);
            }
            case HEART -> path(c,x,y,s,color, 0,9,-9,0,-10,-5,-7,-8,-3,-8,0,-5,3,-8,7,-8,10,-5,9,0,0,9);
            case CLOCK -> {
                c.ring(x,y,10*s,w,color);
                path(c,x,y,s,color, 0,-5,0,0,4,3);
            }
            case PALETTE -> {
                path(c,x,y,s,color, -9,4,-10,0,-8,-5,-4,-9,2,-10,7,-7,10,-3,10,1,7,4,3,4,1,6,1,9,-4,9,-9,4);
                c.dot(x-5*s,y,1.5f*s,color);
                c.dot(x-s,y-5*s,1.5f*s,color);
                c.dot(x+5*s,y-2*s,1.5f*s,color);
            }
        }
    }

    private static void path(Canvas c, float x, float y, float scale, int color, int... p) {
        for (int i=2; i<p.length; i+=2) {
            c.line(x+p[i-2]*scale,y+p[i-1]*scale,x+p[i]*scale,y+p[i+1]*scale,scale*1.9f,color);
        }
    }

    static void star(Canvas c, float x, float y, float size, int color, boolean fill) {
        float px = x, py = y - size * 0.46f;
        for (int i=1; i<=10; i++) {
            float r = size * (i%2==0 ? 0.46f : 0.236f);
            float nx = x + r*sin(i*Math.PI/5), ny = y - r*cos(i*Math.PI/5);
            c.line(px,py,nx,ny,size*0.075f,color);
            if (fill) c.triangle(px,py,nx,ny,x,y,color);
            px = nx;
            py = ny;
        }
    }

    static void ellipse(Canvas c, float x, float y, float rx, float ry, float angle, float w, int color) {
        int steps = rx > 32 ? 64 : 28;
        float u = cos(angle), v = sin(angle);
        float px = x+rx*u, py = y+rx*v;
        for (int i=1; i<=steps; i++) {
            float a = rx*cos(i*2*Math.PI/steps), b = ry*sin(i*2*Math.PI/steps);
            float nx = x+a*u-b*v, ny = y+a*v+b*u;
            c.line(px,py,nx,ny,w,color);
            px = nx;
            py = ny;
        }
    }
}

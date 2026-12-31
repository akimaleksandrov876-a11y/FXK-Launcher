package com.fxk.orbit.ui;

import com.fxk.orbit.gpu.Canvas;
import com.fxk.orbit.ui.Catalog.*;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static com.fxk.orbit.ui.Style.*;
import static org.lwjgl.glfw.GLFW.*;

/** A single modal layer. The underlying menu never receives clicks or wheel events through it. */
final class Dialogs {
    private enum Page { ORBIT, THEMES, CHOICE, TEXT, KEY, COLOR }

    private final Menu menu;
    private final Controls ui;
    private final Style style;
    private final Controls.Scroll scroll = new Controls.Scroll();
    private final TextInput input = new TextInput("", 128);
    private final ColorPicker picker = new ColorPicker();
    private Page page;
    private Option option;
    private List<String> choices;
    private List<Feature> favorites;
    private int index;
    private float opened;
    private boolean failed;

    Dialogs(Menu menu) {
        this.menu = menu;
        this.ui = menu.ui;
        this.style = menu.style;
    }

    boolean open() { return page != null; }

    private void open(Page page) {
        this.page = page;
        opened = menu.time;
        failed = false;
        scroll.reset();
        ui.cancel();
        ui.begin(-1,-1);
        menu.catalog.sound(Sound.NAVIGATE);
    }

    private void dismiss() {
        ui.cancel();
        ui.begin(-1,-1);
        page = null;
        option = null;
        choices = null;
        favorites = null;
    }

    void orbit() {
        favorites = menu.favorites();
        index = 0;
        open(Page.ORBIT);
    }

    void themes() {
        index = menu.catalog.themes().indexOf(menu.catalog.theme());
        open(Page.THEMES);
    }

    void edit(Option option) {
        this.option = option;
        switch (option.kind()) {
            case CHOICE -> {
                choices = option.choices();
                if (choices.isEmpty()) return;
                index = Math.max(0, choices.indexOf(option.label()));
                open(Page.CHOICE);
                scroll.reveal(index*44, choices.size()*44, choiceHeight());
            }
            case TEXT -> {
                input.set(Objects.toString(option.value(), ""));
                input.select();
                open(Page.TEXT);
            }
            case KEY -> open(Page.KEY);
            case COLOR -> {
                picker.set(((Number)option.value()).intValue());
                open(Page.COLOR);
            }
            default -> throw new IllegalArgumentException("No editor for " + option.kind());
        }
    }

    private void submit(Object value) {
        if (!option.set(value)) { failed = true; return; }
        dismiss();
        menu.catalog.sound(Sound.ADJUST);
    }

    void draw(Canvas c) {
        c.rect(0,0,1080,620,24,0xb4050610);
        ui.click(-65536,-65536,131072,131072,b -> dismiss());
        switch (page) {
            case ORBIT -> orbit(c);
            case THEMES -> themes(c);
            case CHOICE -> choices(c);
            case COLOR -> {
                frame(c,330,102,420,416,option.title());
                picker.draw(c,ui,354,173,372);
                confirm(c,354,453,372,"Применить",() -> submit(picker.rgb()));
            }
            case KEY -> {
                frame(c,330,192,420,236,option.title());
                Icon.KEY.draw(c,540,276,38,style.light);
                c.center("Нажмите клавишу",540,318,18,true,WHITE);
                confirm(c,354,363,372,"Убрать привязку",() -> submit(-1));
            }
            case TEXT -> {
                frame(c,302,201,476,218,option.title());
                c.rect(326,274,428,48,11,FIELD);
                c.stroke(326,274,428,48,11,1,style.accent);
                input.draw(c,340,298,400,16,menu.time,style);
                confirm(c,326,354,428,"Сохранить",() -> submit(input.value()));
            }
        }
        if (failed) c.center("FXKVisual не принял значение",540,583,15,true,0xffff9da8);
    }

    private void frame(Canvas c, float x, float y, float w, float h, String title) {
        ui.click(x,y,w,h,b -> {});
        c.shadow(x,y+10,w,h,21,35,0xa8000007);
        c.gradient(x,y,w,h,21,mix(style.surface,style.accent,0.065f),style.surface,false);
        c.stroke(x,y,w,h,21,1.25f,0x37ccd1ff);
        c.text(c.fit(title,20,true,w-96),x+24,y+34,20,true,WHITE);
        boolean hover = ui.over(x+w-58,y+12,44,44);
        c.rect(x+w-52,y+17,34,34,10,hover?HOVER:FIELD);
        Icon.CLOSE.draw(c,x+w-35,y+34,17,TEXT);
        ui.button(x+w-58,y+12,44,44,this::dismiss);
    }

    private void confirm(Canvas c, int x, int y, int w, String label, Runnable action) {
        int left = (w-12)/3, right = w-12-left;
        c.rect(x,y,left,42,11,ui.over(x,y,left,42)?HOVER:FIELD);
        c.center("Отмена",x+left/2f,y+21,15,true,TEXT);
        ui.button(x,y,left,42,this::dismiss);
        x += left + 12;
        c.rect(x,y,right,42,11,ui.over(x,y,right,42)?style.light:style.accent);
        c.center(label,x+right/2f,y+21,15,true,0xff12121d);
        ui.button(x,y,right,42,action);
    }

    private int choiceHeight() { return Math.min(9, choices.size())*44; }

    private void choices(Canvas c) {
        int h = choiceHeight(), y = (620-h-90)/2;
        frame(c,330,y,420,h+90,option.title());
        ui.pane(c,scroll,347,y+66,394,h,choices.size()*44,menu.dt);
        String current = option.label();
        for (int i=0; i<choices.size(); i++) {
            float top = y+66+44*i-scroll.offset();
            if (top+42 < y+66 || top > y+66+h) continue;
            String label = choices.get(i);
            boolean hover = ui.over(347,top,382,40);
            boolean active = label.equals(current);
            if (i==index || hover || active) c.rect(347,top,382,40,10,active?alpha(style.accent,0.16f):HOVER);
            c.text(c.fit(Labels.choice(label),15,active,322),361,top+20,15,active,active?style.light:TEXT);
            if (active) Icon.CHECK.draw(c,707,top+20,18,style.light);
            ui.button(347,top,382,40,() -> submit(label));
        }
        ui.endPane(c,style.light);
    }

    private void theme(Theme theme) {
        menu.catalog.select(theme);
        dismiss();
    }

    private void themes(Canvas c) {
        var themes = menu.catalog.themes();
        frame(c,290,82,500,456,"Тема интерфейса");
        for (int i=0; i<themes.size(); i++) {
            Theme theme = themes.get(i);
            int tone = tone(theme);
            int x = 312+(i%2)*234, y = 155+(i/2)*52;
            boolean selected = theme.equals(menu.catalog.theme());
            boolean highlight = ui.over(x,y,222,43) || i==index;
            c.gradient(x,y,222,43,11,alpha(tone,highlight?0.25f:0.13f),FIELD,true);
            c.stroke(x,y,222,43,11,1,highlight?alpha(tone,0.81f):DIVIDER);
            c.gradient(x+13,y+11,21,21,11,mix(tone,WHITE,0.5f),tone,false);
            c.text(theme.name(),x+47,y+21,15,true,selected?WHITE:TEXT);
            if (selected) Icon.CHECK.draw(c,x+201,y+21,19,tone);
            ui.button(x,y,222,43,() -> theme(theme));
        }
    }

    private void orbit(Canvas c) {
        frame(c,135,33,810,554,"Орбита");
        float enter = 1 - (float)Math.exp((opened-menu.time)*18);
        float rx = 262*(0.91f+0.09f*enter), ry = 173*(0.91f+0.09f*enter);
        c.shadow(472,260,136,106,50,92,alpha(style.bright,0.18f));
        Icon.ellipse(c,540,304,rx,ry,0,1.4f,alpha(style.accent,0.27f));
        Icon.ellipse(c,540,304,rx-18,ry-18,0,1,alpha(style.light,0.1f));
        for (int i=0; i<36; i++) {
            float angle = i*(float)Math.PI/18 + menu.time*0.09f;
            c.dot(540+cos(angle)*rx,304+sin(angle)*ry,i%9==0?3:1.2f,alpha(style.light,i%9==0?0.94f:0.46f));
        }
        Preview.planet(c,540,286,1.08f,menu.time,style.accent);
        if (favorites.isEmpty()) {
            c.center("Здесь появится избранное",540,366,17,true,WHITE);
            c.center("Нажмите звёздочку у названия модуля, чтобы добавить его на орбиту.",540,542,15,false,MUTED);
            return;
        }
        int start = index/8*8, count = Math.min(8,favorites.size()-start);
        Feature focus = favorites.get(index);
        for (int i=0; i<count; i++) {
            Feature f = favorites.get(start+i);
            float angle = (float)(Math.PI*2*i/count - Math.PI/2);
            float x = 540+cos(angle)*rx, y = 304+sin(angle)*ry;
            boolean hover = ui.over(x-81,y-30,162,60), on = f.enabled() && f.toggle()!=null;
            if (hover) focus = f;
            c.rect(x-81,y-30,162,60,15,mix(style.surface,style.accent,on?0.2f:0.075f));
            c.stroke(x-81,y-30,162,60,15,1.5f,hover||i+start==index?style.light:on?style.accent:0x39b6b2d8);
            c.text(Integer.toString(i+1),x-66,y-11,12,true,MUTED);
            Icon.module(f).draw(c,x,y-11,18,on?style.light:TEXT);
            c.dot(x+64,y-11,3.7f,on?GREEN:FAINT);
            c.center(c.fit(f.name(),14,true,145),x,y+12,14,true,WHITE);
            int target = start+i;
            ui.click(x-81,y-30,162,60,b -> activate(target,b==1));
        }
        c.center(c.fit(focus.name(),16,true,238),540,354,16,true,WHITE);
        c.rect(468,374,144,34,10,ui.over(468,374,144,34)?HOVER:FIELD);
        c.center("Настройки",540,391,14,true,style.light);
        ui.button(468,374,144,34,() -> activate(index,true));
        c.center("Нажмите на модуль или его цифру. Правый клик откроет настройки.",540,547,14,false,MUTED);
        if (favorites.size()>8) {
            int pages = (favorites.size()+7)/8;
            c.center((start/8+1)+" / "+pages,540,68,15,true,TEXT);
            for (int d : new int[]{-1,1}) {
                int x = 540+58*d;
                c.rect(x-18,50,36,36,10,ui.over(x-18,50,36,36)?HOVER:FIELD);
                (d==1?Icon.DOWN:Icon.UP).draw(c,x,68,17,style.light);
                ui.button(x-18,50,36,36,() -> index = Math.floorMod(start/8+d,pages)*8);
            }
        }
    }

    private void activate(int target, boolean settings) {
        if (target<0 || target>=favorites.size()) return;
        index = target;
        var f = favorites.get(target);
        if (settings || f.toggle()==null) {
            dismiss();
            menu.show(f);
        } else {
            if (f.shortcut()) dismiss();
            menu.toggle(f);
        }
    }

    void character(char ch) {
        if (page==Page.TEXT) input.type(String.valueOf(ch));
    }

    void key(int key, int mods) {
        if (key==GLFW_KEY_ESCAPE) { dismiss(); return; }
        boolean enter = key==GLFW_KEY_ENTER || key==GLFW_KEY_KP_ENTER;
        int dir = switch (key) {
            case GLFW_KEY_LEFT -> -1;
            case GLFW_KEY_RIGHT -> 1;
            case GLFW_KEY_UP -> page==Page.THEMES ? -2 : -1;
            case GLFW_KEY_DOWN -> page==Page.THEMES ? 2 : 1;
            default -> 0;
        };
        switch (page) {
            case KEY -> {
                if (key>0) submit(key==GLFW_KEY_DELETE || key==GLFW_KEY_BACKSPACE ? -1 : key);
            }
            case TEXT -> {
                if (enter) submit(input.value());
                else input.key(key,mods,menu.host);
            }
            case CHOICE -> {
                if (enter) submit(choices.get(index));
                else if (dir!=0) {
                    index = Math.floorMod(index+dir,choices.size());
                    scroll.reveal(index*44,choices.size()*44,choiceHeight());
                }
            }
            case THEMES -> {
                var themes = menu.catalog.themes();
                if (enter) theme(themes.get(index));
                else index = Math.floorMod(index+dir,themes.size());
            }
            case ORBIT -> {
                if (key==GLFW_KEY_SPACE) dismiss();
                else if (enter) activate(index,false);
                else if (key>=GLFW_KEY_1 && key<=GLFW_KEY_8) activate(index/8*8 + key-GLFW_KEY_1,false);
                else if (!favorites.isEmpty()) index = Math.floorMod(index+dir,favorites.size());
            }
            case COLOR -> { if (enter) submit(picker.rgb()); }
        }
    }

    static final class ColorPicker {
        private float hue, saturation, brightness;
        private int original;

        int rgb() { return hsv(hue,saturation,brightness); }

        void set(int color) {
            original = 0xff000000 | color;
            float r = (color>>16&255)/255f, g = (color>>8&255)/255f, b = (color&255)/255f;
            brightness = Math.max(r,Math.max(g,b));
            float d = brightness-Math.min(r,Math.min(g,b));
            saturation = brightness==0 ? 0 : d/brightness;
            hue = d==0 ? 0 : (brightness==r ? (g-b)/d : brightness==g ? 2+(b-r)/d : 4+(r-g)/d)/6;
            if (hue<0) hue++;
        }

        void draw(Canvas c, Controls ui, int x, int y, int w) {
            c.gradient(x,y,w,172,11,WHITE,hsv(hue,1,1),true);
            c.gradient(x,y,w,172,11,0,0xff000000,false);
            float px = x+w*saturation, py = y+172*(1-brightness);
            c.ring(px,py,8,4,0x96000000);
            c.ring(px,py,7,2.5f,WHITE);
            ui.slider(x-4,y-4,w+8,180,(a,b) -> {
                saturation = Math.clamp((a-x)/w,0,1);
                brightness = Math.clamp(1-(b-y)/172,0,1);
            });
            for (int i=0; i<6; i++) {
                c.gradient(x+i*w/6f,y+194,w/6f+0.75f,14,1,hsv(i/6f,1,1),hsv((i+1)/6f,1,1),true);
            }
            c.ring(x+w*hue,y+201,10,4,0x79000000);
            c.ring(x+w*hue,y+201,9,2.5f,WHITE);
            ui.slider(x-4,y+184,w+8,34,(a,b) -> hue = Math.clamp((a-x)/w,0,1));
            c.rect(x,y+231,38,30,8,original);
            c.stroke(x,y+231,38,30,8,1,DIVIDER);
            ui.button(x,y+227,38,38,() -> set(original));
            Icon.NEXT.draw(c,x+56,y+246,16,MUTED);
            c.rect(x+74,y+231,38,30,8,rgb());
            c.stroke(x+74,y+231,38,30,8,1,DIVIDER);
            c.right(String.format(Locale.ROOT,"#%06X",rgb() & 0xffffff),x+w,y+246,18,true,WHITE);
        }
    }
}

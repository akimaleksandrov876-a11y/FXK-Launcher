package com.fxk.orbit.ui;

import com.fxk.orbit.gpu.Canvas;
import com.fxk.orbit.ui.Catalog.*;

import java.util.*;

import static com.fxk.orbit.ui.Style.*;
import static org.lwjgl.glfw.GLFW.*;

/** The main and F9 views share this controller, but keep separate navigation histories. */
public final class Menu {
    public interface Host {
        void close();
        void alternate();
        void park();
        String parkLabel();
        String readClipboard();
        void writeClipboard(String text);
        void savePins(Set<String> ids);
    }

    private enum Filter { CATEGORY, PINNED, ACTIVE }

    public static final class Navigation {
        private Category category = Category.RENDER;
        private Filter filter = Filter.CATEGORY;
        private String selected = "local:future-particles";
        private final TextInput search = new TextInput("",64);
        private final Controls.Scroll list = new Controls.Scroll(), settings = new Controls.Scroll();
    }

    private static final int WIDTH = 1080, HEIGHT = 620, ROW = 56;
    private static final int LIST_X = 220, LIST_Y = 152, LIST_W = 342, LIST_H = 448;
    private static final int DETAIL = 606, DETAIL_W = 450;
    private static final List<String> SHOWCASE = List.of("local:future-particles", "local:cosmetics", "local:custom-sky",
            "local:weather", "local:item-glow", "local:custom-models", "local:fxk-skins", "orbit:skin-deep");
    private final Navigation nav;
    private final boolean second;
    private final Preview preview = new Preview();
    private final Dialogs dialog;
    private final List<Feature> visible = new ArrayList<>();
    private final List<Option> options = new ArrayList<>();
    private final Map<String, Float> switches = new HashMap<>();
    private final int[] counts = new int[Category.values().length];
    private List<Feature> known = List.of(), all = List.of();
    private Feature selection;
    private int active, pinned;
    private boolean searchFocused, closing, finished;
    private float scale, originX, originY, openness;

    final Set<String> pins;
    final Style style = new Style();
    final Controls ui = new Controls();
    final Catalog catalog;
    final Host host;
    float time, dt;

    public Menu(Catalog catalog, Host host, boolean second, Navigation navigation, Set<String> pins) {
        this.catalog = catalog;
        this.host = host;
        this.second = second;
        this.nav = navigation;
        this.pins = pins;
        this.dialog = new Dialogs(this);
    }

    public void draw(Canvas c, int width, int height, int mouseX, int mouseY, float delta) {
        if (finished || width <= 0 || height <= 0) return;
        dt = Math.clamp(delta, 0.001f, 0.06f);
        time += dt;
        openness = Math.clamp(openness + dt * (closing ? -7.6f : 4.8f), 0f, 1f);
        if (closing && openness == 0) {
            finished = true;
            host.close();
            return;
        }
        float ease = 1 - (float)Math.pow(1-openness, 3);
        var decor = catalog.appearance();
        if (!ui.busy() || scale == 0) {
            float fit = Math.min(width/(WIDTH+36f),height/(HEIGHT+32f));
            scale = fit * Math.clamp(0.87f + (decor.scale()-1)*0.39f,0.6f,1f) * (0.97f + ease*0.03f);
            originX = (width - WIDTH*scale)/2;
            originY = (height - HEIGHT*scale)/2 + (1-ease)*15*scale;
        }
        float mx = x(mouseX), my = y(mouseY);
        style.update(catalog.theme());
        collect();
        c.begin();
        ui.begin(dialog.open() ? -1000 : mx, dialog.open() ? -1000 : my);
        c.rect(-width/scale,-height/scale,3*width/scale,3*height/scale,0,0x70040710);
        c.shadow(0,14,WIDTH,HEIGHT,26,55,0x96000006);
        c.shadow(10,0,WIDTH-20,HEIGHT-5,22,38,alpha(decor.glow(),0.15f));
        c.gradient(0,0,WIDTH,HEIGHT,24,mix(style.surface,style.accent,0.036f),style.surface,false);
        c.rect(200,83,382,HEIGHT-83,0,0x27000008);
        c.rect(0,82,WIDTH,1,0,DIVIDER);
        c.rect(199,83,1,HEIGHT-83,0,DIVIDER);
        c.rect(582,83,1,HEIGHT-83,0,DIVIDER);
        c.stroke(0,0,WIDTH,HEIGHT,24,1.2f,0x3bcaccff);
        header(c);
        sidebar(c);
        modules(c);
        inspector(c,decor);
        if (dialog.open()) {
            ui.begin(mx,my);
            dialog.draw(c);
        }
        c.end(width,height,originX,originY,scale,ease,time);
    }

    private void collect() {
        var snapshot = catalog.features();
        if (known != snapshot) {
            known = snapshot;
            all = snapshot.stream().sorted(Comparator.comparingInt((Feature f) -> {
                int index = SHOWCASE.indexOf(f.id());
                return index < 0 ? SHOWCASE.size() : index;
            }).thenComparing(Feature::name, String.CASE_INSENSITIVE_ORDER)).toList();
        }
        visible.clear();
        Arrays.fill(counts,0);
        active = pinned = 0;
        String query = nav.search.value().strip().toLowerCase(Locale.ROOT);
        Feature match = null;
        for (Feature f : all) {
            counts[f.category().ordinal()]++;
            boolean on = f.toggle() != null && f.enabled();
            boolean pin = pins.contains(f.id());
            if (on) active++;
            if (pin) pinned++;
            boolean show = !query.isEmpty() ? f.matches(query) : switch (nav.filter) {
                case CATEGORY -> f.category() == nav.category;
                case ACTIVE -> on;
                case PINNED -> pin;
            };
            if (!show) continue;
            visible.add(f);
            if (f.id().equals(nav.selected)) match = f;
        }
        if (match == null && !visible.isEmpty()) match = visible.getFirst();
        if (match != null && !match.id().equals(nav.selected)) {
            nav.settings.reset();
            nav.selected = match.id();
        }
        selection = match;
    }

    private void header(Canvas c) {
        c.shadow(28,25,32,32,16,18,alpha(style.bright,0.35f));
        c.gradient(29,26,30,30,15,style.light,style.bright,false);
        Icon.ellipse(c,44,41,24,6,-0.51f,2.1f,WHITE);
        c.dot(58,22,2.4f,WHITE);
        c.text("FXK",79,41,24,true,WHITE);
        c.text("Visual",130,42,17,false,style.light);

        boolean empty = nav.search.value().isEmpty();
        boolean hover = ui.over(220,20,342,42);
        c.rect(220,20,342,42,12,hover || searchFocused ? HOVER : FIELD);
        c.stroke(220,20,342,42,12,1,searchFocused ? style.accent : DIVIDER);
        Icon.SEARCH.draw(c,242,41,20,searchFocused ? style.accent : MUTED);
        if (searchFocused) nav.search.draw(c,261,41,258,15,time,style);
        else if (empty) c.text("Поиск модулей",261,41,15,false,MUTED);
        else c.text(c.fit(nav.search.value(),15,false,255),261,41,15,false,WHITE);
        ui.button(220,20,342,42,() -> { searchFocused = true; catalog.sound(Sound.NAVIGATE); });
        if (!empty || searchFocused) {
            Icon.CLOSE.draw(c,541,41,16,MUTED);
            ui.button(519,20,43,42,this::clearSearch);
        } else {
            c.rect(494,29,57,24,7,FIELD);
            c.center("Ctrl  F",522,41,12,true,MUTED);
        }

        if (ui.over(581,20,115,42)) c.rect(581,20,115,42,11,FIELD);
        c.stroke(588,29,32,24,6,1,0x44caccff);
        c.center("F9",604,41,12,true,TEXT);
        c.text(second ? "Назад" : "Базовые",628,41,14,true,MUTED);
        ui.button(581,20,115,42,this::alternate);
        boolean agent=ui.over(706,20,99,42);
        c.gradient(706,20,99,42,12,agent?0x5b39cecb:0x2939cecb,alpha(style.bright,0.18f),true);
        c.stroke(706,20,99,42,12,1,0x547afbe2);
        Icon.SPARK.draw(c,727,41,21+1.3f*(float)Math.sin(time*2.4),0xff87ffdc);
        c.text(host.parkLabel(),745,41,14,true,0xffbaffea);
        ui.button(706,20,99,42,this::park);
        boolean hot = ui.over(815,20,175,42);
        c.gradient(815,20,175,42,12,alpha(style.accent,hot?0.28f:0.18f),alpha(style.bright,0.09f),true);
        c.stroke(815,20,175,42,12,1,alpha(style.accent,0.31f));
        Icon.ORBIT.draw(c,835,41,22,style.light);
        c.text("Орбита",854,41,15,true,style.light);
        c.rect(917,29,63,24,6,alpha(style.accent,0.12f));
        c.center("Пробел",948.5f,41,11.5f,true,style.light);
        ui.button(815,20,175,42,dialog::orbit);
        c.rect(1014,20,42,42,12,ui.over(1014,20,42,42) ? HOVER : FIELD);
        Icon.CLOSE.draw(c,1035,41,19,TEXT);
        ui.button(1014,20,42,42,this::close);
    }

    private void sidebar(Canvas c) {
        c.text("КАТЕГОРИИ",28,117,12,true,FAINT);
        int cy = 157;
        for (Category category : Category.values()) {
            section(c,cy,category.title,Icon.category(category),counts[category.ordinal()],Filter.CATEGORY,category);
            cy += 46;
        }
        c.rect(24,425,152,1,0,DIVIDER);
        section(c,462,"Избранное",Icon.STAR,pinned,Filter.PINNED,null);
        section(c,508,"Активные",Icon.ON,active,Filter.ACTIVE,null);
        c.rect(24,546,152,1,0,DIVIDER);
        if (ui.over(12,558,175,48)) c.rect(12,558,175,48,12,FIELD);
        c.shadow(25,570,24,24,12,8,alpha(style.bright,0.22f));
        c.gradient(24,569,26,26,13,style.light,style.bright,false);
        c.ring(37,582,13,1,0x50ffffff);
        c.text(c.fit(catalog.theme().name(),14,true,96),62,582,14,true,TEXT);
        Icon.UP.draw(c,169,582,15,MUTED);
        ui.button(12,558,175,48,dialog::themes);
    }

    private void section(Canvas c, int y, String label, Icon icon, int count, Filter filter, Category category) {
        boolean current = nav.filter == filter && (category == null || category == nav.category) && nav.search.value().isBlank();
        boolean hover = ui.over(12,y-21,175,42);
        if (current) {
            c.gradient(12,y-21,175,42,12,alpha(style.accent,0.22f),alpha(style.accent,0.085f),true);
            c.rect(12,y-10,3,20,1.5f,style.accent);
        } else if (hover) c.rect(12,y-21,175,42,12,FIELD);
        int color = current ? style.light : hover ? WHITE : MUTED;
        icon.draw(c,38,y,21,color);
        c.text(label,60,y,15,current,color);
        c.right(Integer.toString(count),172,y,13,true,current ? style.light : FAINT);
        ui.button(12,y-21,175,42,() -> {
            clearSearch();
            nav.filter = filter;
            if (category != null) nav.category = category;
            nav.settings.reset();
            catalog.sound(Sound.NAVIGATE);
        });
    }

    private void modules(Canvas c) {
        String title = !nav.search.value().isBlank() ? "Результаты" : switch (nav.filter) {
            case CATEGORY -> nav.category.title;
            case ACTIVE -> "Активные";
            case PINNED -> "Избранное";
        };
        c.text(title,LIST_X+2,118,23,true,WHITE);
        float labelX = LIST_X+14+c.width(title,23,true);
        c.rect(labelX,106,34,24,8,alpha(style.accent,0.12f));
        c.center(Integer.toString(visible.size()),labelX+17,118,13,true,style.light);
        c.right(second ? "F9" : "МОДУЛИ",LIST_X+LIST_W-3,119,11.5f,true,FAINT);
        ui.pane(c,nav.list,LIST_X,LIST_Y,LIST_W+13,LIST_H,visible.size()*ROW-6,dt);
        if (visible.isEmpty()) {
            Icon.SEARCH.draw(c,391,300,32,FAINT);
            c.center(nav.search.value().isBlank()?"Здесь пока пусто":"Ничего не найдено",391,345,16,true,MUTED);
        }
        for (int i=0; i<visible.size(); i++) {
            float y = LIST_Y + i*ROW - nav.list.offset();
            if (y+50 < LIST_Y || y > LIST_Y+LIST_H) continue;
            module(c,visible.get(i),y);
        }
        ui.endPane(c,style.light);
    }

    private void module(Canvas c, Feature f, float y) {
        int x = LIST_X, w = LIST_W;
        boolean selected = f == selection, hover = ui.over(x,y,w,50);
        boolean pin = pins.contains(f.id());
        if (selected) {
            c.gradient(x,y,w,50,12,alpha(style.accent,0.19f),alpha(style.bright,0.08f),true);
            c.stroke(x,y,w,50,12,1.25f,alpha(style.accent,0.66f));
        } else {
            c.rect(x,y,w,50,12,hover ? HOVER : FIELD);
            c.stroke(x,y,w,50,12,1,hover ? DIVIDER : 0x09ced0ff);
        }
        Icon.module(f).draw(c,x+26,y+25,21,selected || f.enabled() ? style.light : MUTED);
        String label = c.fit(f.name(),16,true,w-(pin?138:110));
        c.text(label,x+50,y+25,16,true,selected || f.enabled() ? WHITE : TEXT);
        if (pin) Icon.star(c,x+63+c.width(label,16,true),y+25,13,GOLD,true);
        ui.click(x,y,w,50,b -> {
            select(f);
            if (f.shortcut() || b==1) toggle(f);
            else if (b==2 && f.binding()!=null) dialog.edit(f.binding());
            else catalog.sound(Sound.NAVIGATE);
        });
        if (f.shortcut() || f.toggle()==null) Icon.NEXT.draw(c,x+w-26,y+25,18,MUTED);
        else {
            toggleSwitch(c,x+w-34,y+25,f.enabled(),f.id());
            ui.button(x+w-62,y,62,50,() -> toggle(f));
        }
    }

    private void inspector(Canvas c, Appearance decor) {
        Feature f = selection;
        if (f == null) {
            Preview.planet(c,831,300,1.6f,time,style.accent);
            String caption = !nav.search.value().isBlank() ? "Попробуйте другое название или параметр."
                    : nav.filter == Filter.PINNED ? "Звёздочка у названия добавит модуль на орбиту."
                    : "Выберите другую категорию.";
            c.center(caption,831,395,15,false,MUTED);
            return;
        }
        int x = DETAIL, w = DETAIL_W;
        preview.draw(c,ui,style,decor,f,x,104,w,154,time,dt);
        boolean pin = pins.contains(f.id());
        c.rect(x+w-36,272,36,36,10,ui.over(x+w-36,272,36,36) ? HOVER : FIELD);
        Icon.star(c,x+w-18,290,18,pin ? GOLD : MUTED,pin);
        ui.button(x+w-41,268,46,44,() -> pin(f));
        float right = x+w-46;
        if (f.binding()!=null) {
            String label = c.fit(f.binding().label(),12,true,92);
            float bw = 44+c.width(label,12,true);
            right -= bw;
            c.rect(right,273,bw,34,10,ui.over(right,273,bw,34)?HOVER:FIELD);
            Icon.KEY.draw(c,right+17,290,17,MUTED);
            c.text(label,right+31,290,12,true,TEXT);
            float bx = right;
            ui.button(bx,269,bw,42,() -> dialog.edit(f.binding()));
        }
        c.text(c.fit(f.name(),23,true,right-x-8),x,290,23,true,WHITE);
        description(c,f.description(),x,325,w);
        c.rect(x,364,w,1,0,DIVIDER);
        options.clear();
        int content = 0;
        for (Option option : f.options()) if (option.visible()) {
            options.add(option);
            content += rowHeight(option);
        }
        if (options.isEmpty()) {
            if (f.toggle()!=null) {
                boolean hover = ui.over(x,393,w,48);
                c.rect(x,393,w,48,12,alpha(style.accent,hover ? 0.25f : 0.12f));
                String title = f.shortcut() ? "Открыть FXK Skins" : f.enabled()?"Выключить модуль":"Включить модуль";
                c.center(title,x+w/2f,417,16,true,style.light);
                ui.button(x,393,w,48,() -> toggle(f));
            }
            return;
        }
        ui.pane(c,nav.settings,x,373,w+12,226,content,dt);
        float y = 373-nav.settings.offset();
        int index = 0;
        for (var option : options) {
            int h = rowHeight(option);
            if (y+h>=373 && y<599) setting(c,f,option,x,y,w,index);
            y += h;
            index++;
        }
        ui.endPane(c,style.light);
    }

    private void description(Canvas c, String text, float x, float y, float width) {
        if (c.width(text,14,false) <= width) {
            c.text(text,x,y,14,false,MUTED);
            return;
        }
        int cut = text.lastIndexOf(' ');
        while (cut>0 && c.width(text.substring(0,cut),14,false)>width) cut = text.lastIndexOf(' ',cut-1);
        if (cut <= 0) c.text(c.fit(text,14,false,width),x,y,14,false,MUTED);
        else {
            c.text(text.substring(0,cut),x,y,14,false,MUTED);
            c.text(c.fit(text.substring(cut+1),14,false,width),x,y+19,14,false,MUTED);
        }
    }

    private static int rowHeight(Option option) { return option.kind() == Kind.SLIDER ? 57 : 49; }

    private void setting(Canvas c, Feature f, Option option, int x, float y, int w, int index) {
        Kind type = option.kind();
        float center = y + (type==Kind.SLIDER?16:24);
        boolean hover = ui.over(x,y,w,rowHeight(option));
        if(type==Kind.STATUS){
            c.text(option.title(),x,center,15,false,TEXT);
            c.right(c.fit(option.label(),14,true,w-96),x+w-2,center,14,true,style.light);
        }else if (type == Kind.SWITCH) {
            c.text(c.fit(option.title(),15,false,w-64),x,center,15,false,hover ? WHITE : TEXT);
            toggleSwitch(c,x+w-22,center,Boolean.TRUE.equals(option.value()),f.id()+":"+index+":"+option.name());
            ui.button(x,y,w,48,() -> adjust(option,1));
        } else if (type == Kind.SLIDER) {
            var range = option.range();
            double value = ((Number)option.value()).doubleValue();
            float t = (float)Math.clamp((value-range.min())/(range.max()-range.min()),0,1);
            c.text(c.fit(option.title(),15,false,w-98),x,center,15,false,TEXT);
            c.right(c.fit(option.label(),14,true,90),x+w-2,center,14,true,style.light);
            float start = x+7, width = w-14, sy = y+39;
            c.rect(start,sy-2,width,4,2,0xff39394b);
            c.gradient(start,sy-2,width*t,4,2,style.bright,style.light,true);
            c.dot(start+width*t,sy,hover?10:8,alpha(style.accent,0.18f));
            c.dot(start+width*t,sy,6,style.light);
            c.dot(start+width*t,sy,3.4f,WHITE);
            ui.slider(x,sy-14,w,28,(px,py) -> {
                double snapped = range.snap(range.min() + (px-start)/width*(range.max()-range.min()));
                if (Math.abs(((Number)option.value()).doubleValue()-snapped) > range.step()*0.0001) option.set(snapped);
            });
        } else {
            int fill = hover ? HOVER : FIELD;
            String label = option.label();
            if (type==Kind.ACTION && (label.isBlank() || label.equals("—") || label.equals("RUN"))) label = "Запустить";
            if (type==Kind.CHOICE) label = Labels.choice(label);
            if (type==Kind.COLOR) label = String.format(Locale.ROOT,"#%06X",((Number)option.value()).intValue() & 0xffffff);
            label = c.fit(label,14,true,192);
            float rw = Math.max(88,c.width(label,14,true)+48);
            float bx = x+w-rw;
            c.text(c.fit(option.title(),15,false,w-rw-12),x,center,15,false,TEXT);
            c.rect(bx,center-17,rw,34,10,fill);
            c.stroke(bx,center-17,rw,34,10,1,DIVIDER);
            c.text(label,bx+13,center,14,true,WHITE);
            if (type==Kind.COLOR) c.dot(x+w-18,center,8,0xff000000|((Number)option.value()).intValue());
            else (type==Kind.CHOICE ? Icon.DOWN : type==Kind.KEY ? Icon.KEY : Icon.NEXT).draw(c,x+w-17,center,15,MUTED);
            ui.click(x,y,w,48,b -> {
                if (type==Kind.ACTION || (type==Kind.CHOICE && b==1)) adjust(option,b==1 ? -1 : 1);
                else dialog.edit(option);
            });
        }
    }

    private void adjust(Option option, int direction) {
        if (option.adjust(direction)) catalog.sound(Sound.ADJUST);
    }

    private void toggleSwitch(Canvas c, float cx, float cy, boolean enabled, String key) {
        float target = enabled ? 1 : 0;
        float current = switches.getOrDefault(key,target);
        float t = current + (target-current)*(1f-(float)Math.exp(-21*dt));
        switches.put(key,t);
        c.rect(cx-18,cy-10,36,20,10,mix(0xff3b3d4b,style.bright,t));
        c.stroke(cx-18,cy-10,36,20,10,1,0x22ffffff);
        c.dot(cx-8+16*t,cy,7,mix(0xffaeb0bf,WHITE,t));
    }

    private void pin(Feature f) {
        if (!pins.remove(f.id())) pins.add(f.id());
        host.savePins(pins);
        catalog.sound(Sound.ADJUST);
    }

    List<Feature> favorites() {
        List<Feature> result = new ArrayList<>();
        for (String id : pins) for (Feature f : all) if (f.id().equals(id)) result.add(f);
        return result;
    }

    void show(Feature f) {
        clearSearch();
        nav.category = f.category();
        nav.filter = Filter.CATEGORY;
        select(f);
        collect();
        // The list's old scroll bounds may be smaller than the destination category.
        nav.list.reveal(visible.indexOf(f)*ROW, visible.size()*ROW-6, LIST_H);
    }

    private void select(Feature f) {
        if (!f.id().equals(nav.selected)) nav.settings.reset();
        nav.selected = f.id();
        searchFocused = false;
    }

    void toggle(Feature f) {
        if (f.toggle()==null) { show(f); return; }
        f.toggle().run();
        catalog.sound(f.shortcut()?Sound.NAVIGATE:f.enabled()?Sound.ENABLE:Sound.DISABLE);
    }

    private void clearSearch() {
        nav.search.set("");
        searchFocused = false;
        nav.list.reset();
    }

    private void park(){catalog.sound(Sound.NAVIGATE);host.park();}

    private void alternate() {
        if (second) close();
        else host.alternate();
    }

    public void close() {
        if (closing) return;
        closing = true;
        ui.cancel();
        catalog.sound(Sound.CLOSE);
    }

    public void key(int key, int mods) {
        if (closing) return;
        if (dialog.open()) { dialog.key(key,mods); return; }
        if(key==GLFW_KEY_P && (mods & (GLFW_MOD_CONTROL | GLFW_MOD_SUPER))!=0){park();return;}
        if (key==GLFW_KEY_F && (mods & (GLFW_MOD_CONTROL | GLFW_MOD_SUPER))!=0) {
            searchFocused = true;
            nav.search.select();
        } else if (key==GLFW_KEY_ESCAPE) {
            if (searchFocused || !nav.search.value().isEmpty()) clearSearch();
            else close();
        } else if (key==GLFW_KEY_F9) alternate();
        else if (searchFocused) {
            if (key==GLFW_KEY_ENTER || key==GLFW_KEY_KP_ENTER) searchFocused = false;
            else { nav.search.key(key,mods,host); nav.list.reset(); }
        } else if (key==GLFW_KEY_SPACE) dialog.orbit();
        else if (key==GLFW_KEY_RIGHT_SHIFT) close();
        else if (selection!=null) {
            if (key==GLFW_KEY_ENTER) toggle(selection);
            else if (key==GLFW_KEY_UP || key==GLFW_KEY_DOWN) {
                int i = Math.floorMod(visible.indexOf(selection)+(key==GLFW_KEY_DOWN?1:-1),visible.size());
                select(visible.get(i));
                nav.list.reveal(i*ROW,visible.size()*ROW-6,LIST_H);
            }
        }
    }

    public void character(char ch) {
        if (closing || Character.isISOControl(ch)) return;
        if (dialog.open()) dialog.character(ch);
        else if (searchFocused) { nav.search.type(String.valueOf(ch)); nav.list.reset(); }
    }

    private float x(double raw) { return ((float)raw-originX)/scale; }
    private float y(double raw) { return ((float)raw-originY)/scale; }
    public void press(double rawX, double rawY, int button) {
        if (closing) return;
        float x = x(rawX), y = y(rawY);
        if (x<220 || y<20 || x>562 || y>62) searchFocused = false;
        ui.press(x,y,button);
    }
    public void release(double x, double y, int button) { if (!closing) ui.release(x(x),y(y),button); }
    public void drag(double x, double y) { if (!closing) ui.drag(x(x),y(y)); }
    public void wheel(double x, double y, double amount) { if (!closing) ui.wheel(x(x),y(y),(float)amount); }
}

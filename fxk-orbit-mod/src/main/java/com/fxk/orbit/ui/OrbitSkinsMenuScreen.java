package com.fxk.orbit.ui;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.bridge.ScreenSession;
import com.fxk.orbit.bridge.VisualCatalog;
import com.fxk.orbit.gpu.Canvas;
import com.fxk.orbit.ui.SkinArt.Card;
import com.fxk.skins.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.registry.Registries;

import java.util.*;

import static com.fxk.orbit.ui.Style.*;
import static org.lwjgl.glfw.GLFW.*;

/** The game screen owns focus and navigation. The gallery and the pixel editor share Orbit's canvas. */
public final class OrbitSkinsMenuScreen extends SkinsMenuScreen {
    private static final List<String> EDITABLE=List.of("talismans","swords","weapons","items");
    private final SkinsConfig cfg=SkinsConfig.get();
    private final VisualCatalog visual=new VisualCatalog(null);
    private final Menu.Host clipboard=new ScreenSession(this);
    private final Controls ui=new Controls();
    private final Controls.Scroll scroll=new Controls.Scroll();
    private final SkinArt art=new SkinArt();
    private final Style style=new Style();
    private final List<Card> library=new ArrayList<>(),cards=new ArrayList<>();
    private final TextInput search=new TextInput("",48);
    private final String[] filters={"Все","Избранное","Свои"};
    private int filter;
    private String category=cfg.lastCategory, held, message="";
    private float scale,ox,oy,time,dt,messageUntil;
    private long last;
    private boolean focus,individual;
    private Card selected;
    private SkinStudio editor;

    public static void install() {SkinsMenuScreen.install(OrbitSkinsMenuScreen::new);}
    public OrbitSkinsMenuScreen(Screen parent) {super(parent);}

    @Override protected void init() {
        ui.cancel();
        if(library.isEmpty()) buildLibrary();
    }

    private void buildLibrary() {
        library.clear();art.clear();
        SkinTextures.ensureRegistered();
        var custom=SkinTextures.knownCustomOnDisk().stream().filter(SkinTextures::hasCustom).sorted().toList();
        for (var cat:SkinsRegistry.CATEGORIES) {
            for (var option:cat.options) if(!option.id.equals("none")) library.add(SkinArt.card(cat.id,option));
            if (EDITABLE.contains(cat.id)) for (var name:custom) {
                library.add(new Card(cat.id,"custom:"+name,name,"custom:"+name,0xff82efcc));
            }
            library.add(SkinArt.card(cat.id,SkinsRegistry.findOption(cat.id,"none")));
        }
        for(var theme:SkinsRegistry.THEMES) {
            var accent=SkinArt.card("swords",SkinsRegistry.findOption("swords",theme.active.get("swords"))).color();
            library.add(new Card("themes",theme.id,theme.display,"",accent));
        }
        selected=null;refresh();
    }

    private String current() {
        if(category.equals("themes")) return cfg.theme;
        return individual?cfg.resolve(category,held):cfg.active(category);
    }

    private void refresh() {
        cards.clear();scroll.reset();
        held=null;
        if(client!=null && client.player!=null && !client.player.getMainHandStack().isEmpty()) {
            var id=Registries.ITEM.getId(client.player.getMainHandStack().getItem());
            String path=id.getPath();
            if(id.getNamespace().equals("minecraft") && switch(category) {
                case "swords" -> path.endsWith("_sword");
                case "weapons" -> path.equals("trident") || path.equals("mace");
                default -> category.equals("items");
            }) held=path;
        }
        if(held==null)individual=false;
        String query=search.value().strip().toLowerCase(Locale.ROOT);
        Card active=null;
        for(var card:library) {
            if(!card.category().equals(category))continue;
            if(filter==1 && !cfg.favorites.contains(card.key()) || filter==2 && !card.custom())continue;
            if(!card.title().toLowerCase(Locale.ROOT).contains(query) && !card.id().contains(query))continue;
            cards.add(card);
            if(current().equals(card.id()))active=card;
        }
        if(selected==null || !cards.contains(selected)) selected=active!=null?active:cards.isEmpty()?null:cards.getFirst();
    }

    @Override public void setSelectedCategory(String id) {
        if(!id.equals("themes") && SkinsRegistry.category(id)==null)return;
        category=id;selected=null;focus=false;individual=false;filter=0;search.set("");
        if(!category.equals("themes"))cfg.lastCategory=id;
        refresh();
    }

    private void favorite(Card card) {
        if(!cfg.favorites.remove(card.key()))cfg.favorites.add(card.key());
        SkinsConfig.save();if(filter==1)refresh();
    }

    private void apply(Card card) {
        selected=card;
        String grass=cfg.active("grass");
        if(category.equals("themes")) SkinsRegistry.themeById(card.id()).apply(cfg);
        else {
            cfg.theme="custom";
            if(individual)cfg.overrides.put(category+"/"+held,card.id());
            else cfg.setActive(category,card.id());
        }
        SkinsConfig.save();
        if(category.equals("optimizer") || category.equals("themes"))Optimizer.apply(Optimizer.styleOfActive());
        if(!grass.equals(cfg.active("grass")) && client.world!=null)client.worldRenderer.reload();
        message="Применено: "+card.title();messageUntil=time+1.8f;
        visual.sound(Catalog.Sound.ADJUST);
    }

    private void studio(boolean copy) {
        if(!EDITABLE.contains(category))setSelectedCategory("swords");
        editor=new SkinStudio(category,copy?selected:null,art);
        focus=false;ui.cancel();
    }

    private void saved(String target,String name) {
        editor=null;cfg.rememberCustom(name);
        boolean scope=individual && category.equals(target);
        setSelectedCategory(target);individual=scope;
        filter=2;buildLibrary();
        cards.stream().filter(card->card.id().equals("custom:"+name)).findFirst().ifPresent(this::apply);
    }

    private float px(double x){return ((float)x-ox)/scale;}
    private float py(double y){return ((float)y-oy)/scale;}

    @Override public void render(DrawContext ctx,int x,int y,float frame) {
        try {
            ctx.draw();
            var c=ScreenSession.canvas();
            long now=System.nanoTime();dt=last==0?0.016f:Math.clamp((now-last)/1e9f,0.001f,0.06f);last=now;time+=dt;
            style.update(visual.theme());
            scale=Math.min(width/1116f,height/652f)*Math.clamp(0.91f+(visual.appearance().scale()-1)*0.36f,0.67f,1f);
            ox=(width-1080*scale)*0.5f;oy=(height-620*scale)*0.5f;
            ui.begin(px(x),py(y));c.begin();
            c.tile(-ox/scale-1,-oy/scale-1,width/scale+2,height/scale+2,0x93030710);
            c.shadow(0,14,1080,620,26,48,0xb3000008);
            c.gradient(0,0,1080,620,24,mix(style.surface,style.accent,0.049f),style.surface,false);
            c.stroke(0,0,1080,620,24,1.2f,0x34caccff);
            c.tile(0,77,1080,1,DIVIDER);
            if(editor!=null) editor.draw(c,ui,style,time,()->editor=null,this::saved);
            else {header(c);categories(c);grid(c);inspect(c);}
            c.end(width,height,ox,oy,scale,Math.min(1,time*9),time);
        } catch(RuntimeException | LinkageError e) {
            OrbitClient.LOG.error("Orbit: reverting to classic FXK Skins",e);
            client.setScreen(new SkinsMenuScreen(getParentScreen()));
        }
    }

    private void header(Canvas c){
        c.rect(21,19,39,39,12,alpha(style.accent,0.18f));
        Icon.PALETTE.draw(c,40.5f,38,24,style.light);
        c.text("FXK",73,38,23,true,WHITE);c.text("Skins",124,38,23,true,style.light);
        c.rect(219,18,323,41,12,0x56060a14);
        c.stroke(219,18,323,41,12,1.2f,focus?style.accent:DIVIDER);
        Icon.SEARCH.draw(c,240,38,18,MUTED);
        if(focus)search.draw(c,260,38,237,15,time,style);
        else c.text(search.value().isEmpty()?"Поиск по категории":c.fit(search.value(),15,false,230),260,38,15,false,MUTED);
        ui.button(219,18,323,41,()->focus=true);
        if(!search.value().isEmpty()) {
            Icon.CLOSE.draw(c,522,38,15,MUTED);
            ui.button(502,18,40,41,()->{search.set("");refresh();});
        }
        int left=560;
        for(int i=0;i<3;i++) {
            int idx=i,w=i==1?113:70;
            boolean on=idx==filter;
            c.rect(left,19,w,39,12,on?alpha(style.accent,0.18f):ui.over(left,19,w,39)?HOVER:0);
            c.center(filters[i],left+w/2f,38,15,on,on?style.light:MUTED);
            ui.button(left,19,w,39,()->{filter=idx;refresh();});left+=w+4;
        }
        button(c,843,18,159,41,"Студия",Icon.PALETTE,()->studio(false),true);
        Icon.CLOSE.draw(c,1041,38,21,ui.over(1018,15,46,46)?WHITE:MUTED);
        ui.button(1018,15,46,46,this::close);
    }

    private void categories(Canvas c) {
        c.tile(196,78,1,542,DIVIDER);
        c.text("КАТЕГОРИИ",24,107,12,true,FAINT);
        int y=125;
        for(var cat:SkinsRegistry.CATEGORIES) {category(c,y,cat.id,cat.display);y+=42;}
        c.tile(22,551,155,1,DIVIDER);
        category(c,565,"themes","Наборы");
    }

    private void category(Canvas c,int y,String id,String name) {
        boolean on=category.equals(id);
        if(on || ui.over(14,y,168,38))c.rect(14,y,168,38,10,on?alpha(style.accent,0.16f):FIELD);
        SkinArt.icon(id).draw(c,34,y+19,18,on?style.light:MUTED);
        c.text(name,53,y+19,15,on,on?WHITE:TEXT);
        if(!id.equals("themes") && !cfg.active(id).equals("none"))c.dot(169,y+19,3,style.accent);
        ui.button(14,y,168,38,()->{setSelectedCategory(id);visual.sound(Catalog.Sound.NAVIGATE);});
    }

    private void grid(Canvas c){
        String title=category.equals("themes")?"Готовые наборы":SkinsRegistry.category(category).display;
        c.text(title,220,112,21,true,WHITE);
        c.right("В коллекции: "+cards.size(),790,112,14,false,MUTED);
        ui.pane(c,scroll,216,142,587,421,((cards.size()+2)/3)*143,dt);
        int i=0;
        for(var card:cards) {
            float x=220+(i%3)*194,y=144+(i/3)*143-scroll.offset();i++;
            if(y<8 || y>563)continue;
            boolean chosen=card.equals(selected),hover=ui.over(x,y,181,130),live=card.id().equals(current());
            int accent=card.color();
            c.gradient(x,y,181,130,14,alpha(accent,chosen?0.17f:hover?0.13f:0.069f),0x0cffffff,false);
            c.stroke(x,y,181,130,14,chosen?1.8f:1,chosen?style.accent:hover?0x66ffffff:DIVIDER);
            if(live){c.dot(x+19,y+19,10,GREEN);Icon.CHECK.draw(c,x+19,y+19,15,0xff172022);}
            art.draw(c,card,x+90,y+52+sin(time*2+i)*1.7f,hover?78:72,time);
            c.center(c.fit(card.title(),14,chosen,164),x+90,y+108,14,chosen,chosen?WHITE:TEXT);
            ui.click(x,y,181,130,b->{if(b==0)apply(card);else if(b==1)selected=card;});
            boolean star=cfg.favorites.contains(card.key());
            Icon.STAR.draw(c,x+161,y+19,18,star?GOLD:ui.over(x+142,y,39,37)?WHITE:0x79d5d7ec);
            ui.button(x+142,y,39,37,()->favorite(card));
        }
        if(cards.isEmpty()){
            Icon.SEARCH.draw(c,505,306,41,style.light);
            c.center("Здесь пока пусто",505,356,21,true,WHITE);
            c.center("Измените поиск или выберите другой фильтр",505,390,15,false,MUTED);
        }
        ui.endPane(c,style.accent);
        c.text(time<messageUntil?c.fit(message,14,false,565):"ЛКМ — применить     ·     ПКМ — примерить     ·     Звезда — в избранное",220,590,14,false,time<messageUntil?GREEN:MUTED);
    }

    private void inspect(Canvas c){
        c.tile(818,78,1,542,DIVIDER);
        c.text("ПРИМЕРКА",841,111,12,true,FAINT);
        if(selected==null)return;
        boolean live=selected.id().equals(current());
        int color=selected.color();
        c.gradient(840,141,220,226,18,alpha(color,0.16f),alpha(color,0.025f),false);
        c.clip(840,141,220,226);
        for(int i=0;i<38;i++)c.dot(851+(i*67.41f)%194,157+(i*73.18f)%183+sin(time+i)*5,0.8f+i%2,alpha(color,0.23f+0.2f*sin(i+time)));
        c.ring(950,253,86,1,alpha(color,0.17f));
        c.ring(950,253,105,1,alpha(color,0.1f));
        art.draw(c,selected,950,248+sin(time*1.8)*4,136,time);c.unclip();
        c.center(c.fit(selected.title(),17,true,224),950,395,17,true,WHITE);
        c.center(live?"Применено":selected.custom()?"Свой рисунок":"Предпросмотр",950,421,14,false,live?GREEN:MUTED);
        if(held!=null){
            String scope=individual?"Только "+client.player.getMainHandStack().getName().getString():"Вся категория";
            button(c,840,447,220,36,c.fit(scope,14,true,176),Icon.NEXT,()->{individual=!individual;selected=null;refresh();},false);
            String key=category+"/"+held;
            if(cfg.overrides.containsKey(key)) {
                c.center("Убрать исключение",950,497,13,false,style.light);
                ui.button(840,484,220,25,()->{cfg.overrides.remove(key);SkinsConfig.save();selected=null;refresh();});
            }
        } else if(category.equals("themes")) {
            c.center("Меняет все категории",950,458,14,false,MUTED);
            c.center("и сбрасывает исключения",950,479,14,false,MUTED);
        } else c.center(selected.id().equals("auto")?"Имена на русском и English":"Для всей категории",950,464,14,false,FAINT);
        button(c,840,514,220,40,"Применить",Icon.CHECK,()->apply(selected),true);
        if(EDITABLE.contains(category))button(c,840,563,220,37,"В студию",Icon.PALETTE,()->studio(true),false);
        else button(c,840,563,220,37,"Закрыть",Icon.CLOSE,this::close,false);
    }

    private void button(Canvas c,int x,int y,int w,int h,String label,Icon icon,Runnable action,boolean primary) {
        boolean hover=ui.over(x,y,w,h);
        c.rect(x,y,w,h,11,primary?(hover?style.light:style.accent):hover?HOVER:FIELD);
        int ink=primary?0xff100e1a:TEXT;
        float start=x+(w-c.width(label,14,true)-27)/2;
        icon.draw(c,start+9,y+h/2f,17,ink);c.text(label,start+27,y+h/2f,14,true,ink);
        ui.button(x,y,w,h,action);
    }

    @Override public boolean mouseClicked(double x,double y,int b){
        focus=false;
        if(editor==null || !editor.press(px(x),py(y),b))ui.press(px(x),py(y),b);
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int b){
        if(editor!=null)editor.endStroke();
        ui.release(px(x),py(y),b);return true;
    }
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){
        if(editor!=null)editor.drag(px(x),py(y));ui.drag(px(x),py(y));return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){ui.wheel(px(x),py(y),(float)dy);return true;}
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(editor!=null) {
            if(!editor.key(key,mods,clipboard) && (key==GLFW_KEY_ESCAPE || FxkSkinsClient.isMenuKey(key,scan)))editor=null;
            return true;
        }
        if(key==GLFW_KEY_ESCAPE || FxkSkinsClient.isMenuKey(key,scan)) {
            if(focus)focus=false;else close();
        } else if(key==GLFW_KEY_F && (mods&GLFW_MOD_CONTROL)!=0){focus=true;search.select();}
        else if(key==GLFW_KEY_ENTER && selected!=null){apply(selected);focus=false;}
        else if(focus){search.key(key,mods,clipboard);refresh();}
        else if(!cards.isEmpty()) {
            int step=switch(key){case GLFW_KEY_LEFT->-1;case GLFW_KEY_RIGHT->1;case GLFW_KEY_UP->-3;case GLFW_KEY_DOWN->3;default->0;};
            if(step!=0){int i=Math.floorMod(cards.indexOf(selected)+step,cards.size());selected=cards.get(i);scroll.reveal(i/3*143+70,((cards.size()+2)/3)*143,421);}
        }
        return true;
    }
    @Override public boolean charTyped(char ch,int mods){
        if(editor!=null)editor.type(ch);
        else if(focus){search.type(String.valueOf(ch));refresh();}return true;
    }
    @Override public void close(){SkinsConfig.save();super.close();}
    @Override public boolean shouldPause(){return false;}
}

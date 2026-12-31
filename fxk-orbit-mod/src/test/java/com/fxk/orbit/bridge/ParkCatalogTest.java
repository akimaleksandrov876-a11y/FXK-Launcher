package com.fxk.orbit.bridge;

import com.fxk.orbit.ui.Catalog;
import com.google.gson.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

final class ParkCatalogTest implements Catalog {
    private boolean enabled, solo, storm, panorama, sky, rejected;
    private double density=70;
    private int saves;
    private String mode="Automatic";
    private final List<Theme> themes=List.of(new Theme("Amethyst",1),new Theme("Nord",2));
    private Theme palette=themes.getFirst();
    private final ParkCatalog catalog=new ParkCatalog(this,()->saves++);

    private abstract static class Property implements Option {
        public boolean visible(){return true;}
        public String label(){return value().toString();}
        public boolean adjust(int direction){throw new AssertionError("unexpected adjustment");}
    }
    private final List<Feature> controls=List.of(
        new Feature("local:future-particles","Particles",Category.RENDER,"",()->enabled,()->enabled=!enabled,null,List.of(new Property(){
            public String name(){return "Density";}
            public Kind kind(){return Kind.SLIDER;}
            public Range range(){return new Range(10,180,5);}
            public Object value(){return density;}
            public boolean set(Object v){density=(double)v;return true;}
        })),
        new Feature("local:weather","Weather",Category.RENDER,"",()->storm,()->{if(!rejected)storm=!storm;},null,List.of()),
        new Feature("orbit:skin-deep","Skin Deep",Category.RENDER,"",()->solo,()->solo=!solo,null,List.of()),
        new Feature("local:custom-sky","Panorama",Category.RENDER,"",()->panorama,()->{panorama=!panorama;if(panorama)sky=false;},null,List.of()),
        new Feature("local:world-tweaks","Sky",Category.RENDER,"",()->sky,()->{sky=!sky;if(sky)panorama=false;},null,List.of(new Property(){
            public String name(){return "Mode";}
            public Kind kind(){return Kind.CHOICE;}
            public List<String> choices(){return List.of("Automatic","Aurora");}
            public Object value(){return mode;}
            public boolean set(Object value){mode=(String)value;sky=true;panorama=false;return true;}
        })),
        new Feature("other","Other",Category.MISC,"",()->true,()->fail("outside allowlist"),null,List.of())
    );
    public List<Feature> features(){return controls;}
    public List<Theme> themes(){return themes;}
    public Theme theme(){return palette;}
    public void select(Theme theme){palette=theme;}
    public Appearance appearance(){throw new AssertionError();}
    public void sound(Sound sound){throw new AssertionError();}
    private JsonObject state(boolean allow){
        var msg=new JsonObject();msg.addProperty("op","state");return catalog.reply(msg,allow);
    }
    private JsonObject execute(JsonObject state,String changes,boolean allow){
        JsonObject msg=new JsonObject();
        msg.addProperty("op",changes==null?"undo":"apply");msg.add("revision",state.get("revision"));
        if(changes!=null) msg.add("changes",JsonParser.parseString(changes));
        return catalog.reply(msg,allow);
    }

    @Test void validatesEntireSetBeforeMutatingAnything(){
        var original=state(true);
        assertFalse(original.getAsJsonObject("values").has("other"));
        for(String invalid:List.of("null","[]","{}","{\"particles\":true,\"other\":true}","{\"theme\":false}",
                "{\"weather\":1}","{\"particles.density\":\"95\"}","{\"particles.density\":181}","{\"particles.density\":1e999}",
                "{\"sky.mode\":\"Other\"}","{\"sky\":true,\"panorama\":true}","{\"weather\":true,\"deep\":{}}")){
            var result=execute(original,invalid,true);
            assertTrue(result.has("error"),invalid);
            assertEquals(original.get("values"),result.get("values"));
            assertEquals(original.get("revision"),result.get("revision"));
        }
        assertEquals(0,saves);
    }
    @Test void snapsOnceAndSupportsOneUndoAcrossSeveralProperties(){
        var original=state(true);
        var changed=execute(original,"{\"particles.density\":104,\"particles\":true,\"theme\":\"Nord\"}",true);
        assertFalse(changed.has("error"));assertTrue(enabled);assertEquals(105,density);assertEquals("Nord",palette.name());
        assertTrue(changed.get("canUndo").getAsBoolean());assertEquals(1,saves);
        assertTrue(execute(original,"{\"weather\":true}",true).has("error"));assertFalse(storm);
        var restored=execute(changed,null,true);
        assertEquals(original.get("values"),restored.get("values")); assertEquals(2,saves);
        assertTrue(execute(restored,null,true).has("error"));
    }
    @Test void rollbackIncludesImplicitSkyActivationAndRetainsEarlierUndo(){
        panorama=true;
        var before=state(true);
        var edited=execute(before,"{\"theme\":\"Nord\"}",true);
        rejected=true;
        var after=execute(edited,"{\"particles.density\":135,\"sky.mode\":\"Aurora\",\"weather\":true}",true);
        assertTrue(after.has("error"));assertEquals(edited.get("values"),after.get("values"));
        assertTrue(panorama);assertFalse(sky);assertEquals("Automatic",mode);assertEquals(70,density);assertEquals(1,saves);
        assertEquals(before.get("values"),execute(after,null,true).get("values"));
    }
    @Test void rejectsOutdatedPlanAfterManualChangesOrAccessRevocation(){
        var before=state(true); density=85;
        assertTrue(execute(before,"{\"deep\":true}",true).has("error"));
        var manual=state(true);
        assertTrue(execute(manual,"{\"deep\":true}",false).has("error"));
        var lan=state(false);
        assertTrue(execute(lan,"{\"particles\":true,\"deep\":true}",false).has("error"));
        assertFalse(enabled || solo);assertEquals(0,saves);
        var active=execute(state(true),"{\"deep\":true}",true);
        assertTrue(solo);solo=false; // The world guard tears down the active form first.
        assertTrue(execute(active,null,false).has("error"));
        assertFalse(state(true).get("canUndo").getAsBoolean());
    }
}

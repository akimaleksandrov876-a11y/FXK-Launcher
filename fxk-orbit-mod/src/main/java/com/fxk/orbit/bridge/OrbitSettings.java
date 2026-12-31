package com.fxk.orbit.bridge;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.ui.Catalog.Kind;
import com.fxk.orbit.ui.Catalog.Option;
import com.fxk.orbit.ui.Catalog.Range;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Only Orbit's extra controls live here. FXKVisual keeps ownership of its existing settings. */
public final class OrbitSettings {
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("fxkorbit.json");
    private static final com.google.gson.Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final JsonObject values = read();
    public static final BooleanSupplier ALWAYS = () -> true;

    private OrbitSettings() {}

    private static JsonObject read() {
        try {
            if (Files.isRegularFile(PATH)) {
                var data = JSON.fromJson(Files.readString(PATH), JsonObject.class);
                if (data != null) return data;
            }
        } catch (IOException | RuntimeException e) { OrbitClient.LOG.warn("Invalid Orbit settings", e); }
        return new JsonObject();
    }

    public static void save(String key, Object value) {
        values.add(key, JSON.toJsonTree(value));
        try {
            Files.createDirectories(PATH.getParent());
            var temp = PATH.resolveSibling("fxkorbit.json.tmp");
            Files.writeString(temp, JSON.toJson(values));
            Files.move(temp, PATH, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { OrbitClient.LOG.warn("Could not save Orbit settings", e); }
    }

    public static boolean flag(String key, boolean fallback) {
        var v = values.get(key);
        return v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean() ? v.getAsBoolean() : fallback;
    }

    public static int number(String key, int fallback, int min, int max) {
        var v = values.get(key);
        if (v == null || !v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber()) return fallback;
        return Math.clamp(v.getAsInt(), min, max);
    }

    public static String choice(String key, List<String> names) {
        var v = values.get(key);
        if (v == null || !v.isJsonPrimitive() || !names.contains(v.getAsString())) return names.getFirst();
        return v.getAsString();
    }

    public static Option toggle(String title, String key, boolean fallback, BooleanSupplier visible) {
        return new Control(title, Kind.SWITCH, visible, () -> flag(key,fallback), v -> save(key,v), null, List.of());
    }

    public static Option slider(String title, String key, int fallback, int min, int max, BooleanSupplier visible) {
        return new Control(title, Kind.SLIDER, visible, () -> number(key,fallback,min,max), v -> save(key,v),
                new Range(min,max,1), List.of());
    }

    public static Option select(String title, String key, List<String> names, BooleanSupplier visible) {
        return new Control(title, Kind.CHOICE, visible, () -> choice(key,names), v -> save(key,v), null, names);
    }

    public static Option action(String title,String label,Runnable command,BooleanSupplier visible) {
        return new Control(title,Kind.ACTION,visible,()->label,v->command.run(),null,List.of());
    }

    public static Option status(String title,Supplier<String> text) {
        return new Control(title,Kind.STATUS,ALWAYS,text::get,v->{},null,List.of());
    }

    public static Option color(String title,String key,int fallback,BooleanSupplier visible) {
        return new Control(title,Kind.COLOR,visible,()->number(key,fallback,Integer.MIN_VALUE,Integer.MAX_VALUE),
                v->save(key,0xff000000|((Number)v).intValue()),null,List.of());
    }

    public static Option binding(String title,String key,int fallback) {
        return new Control(title,Kind.KEY,ALWAYS,()->number(key,fallback,-1,348),v->save(key,v),null,List.of());
    }

    public static Option visibleWhen(Option original, BooleanSupplier visible) {
        return new Option(){
            public String name(){return original.name();}
            public Kind kind(){return original.kind();}
            public boolean visible(){return visible.getAsBoolean() && original.visible();}
            public String label(){return original.label();}
            public Object value(){return original.value();}
            public List<String> choices(){return original.choices();}
            public Range range(){return original.range();}
            public boolean set(Object value){return original.set(value);}
            public boolean adjust(int direction){return original.adjust(direction);}
        };
    }

    private record Control(String name, Kind kind, BooleanSupplier condition, Supplier<Object> getter,
                           Consumer<Object> setter, Range range, List<String> choices) implements Option {
        @Override public boolean visible() { return condition.getAsBoolean(); }
        @Override public Object value() { return getter.get(); }
        @Override public String label() {
            var v = value();
            if(kind==Kind.KEY && v instanceof Integer key){
                if(key<=0)return "Нет";
                if(key>=65 && key<=90)return Character.toString(key);
                return net.minecraft.client.util.InputUtil.fromKeyCode(key,0).getLocalizedText().getString();
            }
            return v instanceof Number n ? Integer.toString(n.intValue()) : v.toString();
        }
        @Override public boolean set(Object v) {
            if(kind==Kind.STATUS)return false;
            if(kind==Kind.KEY && (!(v instanceof Integer n) || n < -1 || n>348))return false;
            if (kind==Kind.CHOICE && !choices.contains(v)) return false;
            if (kind==Kind.SLIDER) {
                if (!(v instanceof Number n) || !Double.isFinite(n.doubleValue())) return false;
                v = range.snap(n.doubleValue());
            }
            if (kind==Kind.SWITCH && (!(v instanceof Boolean) || v.equals(value()))) return false;
            setter.accept(v);
            return true;
        }
        @Override public boolean adjust(int direction) {
            if (kind==Kind.ACTION) {setter.accept(null);return true;}
            if (kind==Kind.COLOR || kind==Kind.KEY || kind==Kind.STATUS) return false;
            if (kind==Kind.SWITCH) return set(!((boolean)value()));
            if (kind==Kind.CHOICE) return set(choices.get(Math.floorMod(choices.indexOf(value())+direction,choices.size())));
            return set(((Number)value()).doubleValue()+range.step()*direction);
        }
    }
}

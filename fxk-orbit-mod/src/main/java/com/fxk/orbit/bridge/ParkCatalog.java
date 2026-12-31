package com.fxk.orbit.bridge;

import com.fxk.orbit.ui.Catalog;
import com.fxk.orbit.ui.Catalog.*;
import com.google.gson.*;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** A closed set of visual preferences. No raw config, key bindings, console commands or action callbacks. */
final class ParkCatalog {
    private static final Map<String,String> MODULES=Map.ofEntries(
            Map.entry("weather","local:weather"),Map.entry("particles","local:future-particles"),
            Map.entry("hits","local:hit-particles"),Map.entry("glow","local:item-glow"),
            Map.entry("sky","local:world-tweaks"),Map.entry("panorama","local:custom-sky"),
            Map.entry("totem","local:totem-pop-animation"),Map.entry("cosmetics","local:cosmetics"),
            Map.entry("deep","orbit:skin-deep"));
    private static final Map<String,String> PROPERTIES=Map.ofEntries(
            Map.entry("weather.mode","Погода"),Map.entry("weather.strength","Сила осадков"),
            Map.entry("weather.puddles","Лужи"),Map.entry("weather.haze","Плотность дымки"),
            Map.entry("weather.wind","Ветер"),Map.entry("weather.reflections","Отражения в лужах"),
            Map.entry("weather.tracks","Следы на снегу"),Map.entry("weather.volume","Громкость погоды"),
            Map.entry("particles.mode","Mode"),Map.entry("particles.density","Density"),Map.entry("particles.size","Size"),
            Map.entry("hits.mode","Mode"),Map.entry("hits.count","Count"),Map.entry("glow.width","Thickness"),
            Map.entry("sky.mode","Mode"),Map.entry("sky.quality","Качество неба"),Map.entry("sky.brightness","Яркость неба"),
            Map.entry("sky.meteor","Метеоры"),Map.entry("panorama.mode","Preset"),Map.entry("totem.mode","Animation"),
            Map.entry("cosmetics.mode","Комплект"),Map.entry("cosmetics.size","Размах крыльев"));

    private record Setting(Supplier<JsonPrimitive> read,Consumer<JsonPrimitive> write,List<String> choices,Range range) {
        JsonPrimitive validate(JsonElement incoming){
            if(incoming==null || !incoming.isJsonPrimitive())throw new IllegalArgumentException();
            var value=incoming.getAsJsonPrimitive();
            if(range!=null){
                if(!value.isNumber())throw new IllegalArgumentException();
                double d=value.getAsDouble();
                if(!Double.isFinite(d) || d<range.min() || d>range.max())throw new IllegalArgumentException();
                return new JsonPrimitive(range.snap(d));
            }
            if(choices!=null){
                if(!value.isString() || !choices.contains(value.getAsString()))throw new IllegalArgumentException();
            }else if(!value.isBoolean())throw new IllegalArgumentException();
            return value;
        }
    }
    private final Catalog catalog;
    private final Map<String,Setting> controls=new TreeMap<>();
    private List<Feature> entries;
    private JsonObject previous,undo;
    private String revision;
    private boolean privateGame;
    private final Runnable persist;
    private static final Gson GSON=new Gson();

    ParkCatalog(Catalog catalog,Runnable persist){this.catalog=catalog;this.persist=persist;}

    private void bind(){
        var next=catalog.features();
        if(next==entries)return;
        entries=next;controls.clear();
        for(var item:MODULES.entrySet()){
            var f=entries.stream().filter(feature->feature.id().equals(item.getValue())).findFirst().orElse(null);
            if(f==null || f.toggle()==null)continue;
            String module=item.getKey();
            controls.put(module,new Setting(()->new JsonPrimitive(f.enabled()),v->{if(f.enabled()!=v.getAsBoolean())f.toggle().run();},null,null));
            PROPERTIES.forEach((key,name)->{
                if(!key.startsWith(module+"."))return;
                for(Option o:f.options())if(name.equals(o.name())){
                    Setting control=switch(o.kind()){
                        case CHOICE->new Setting(()->new JsonPrimitive(o.label()),v->o.set(v.getAsString()),List.copyOf(o.choices()),null);
                        case SLIDER->new Setting(()->new JsonPrimitive((Number)o.value()),v->o.set(v.getAsDouble()),null,o.range());
                        case SWITCH->new Setting(()->new JsonPrimitive((Boolean)o.value()),v->o.adjust(1),null,null);
                        default->null;
                    };
                    if(control!=null)controls.put(key,control);
                    break;
                }
            });
        }
        controls.put("theme",new Setting(()->new JsonPrimitive(catalog.theme().name()),v->catalog.themes().stream()
                .filter(t->t.name().equals(v.getAsString())).findFirst().ifPresent(catalog::select),
                catalog.themes().stream().map(Theme::name).toList(),null));
    }

    private JsonObject snapshot(){
        var values=new JsonObject();
        controls.forEach((key,setting)->values.add(key,setting.read.get()));
        return values;
    }
    private static boolean same(JsonElement a,JsonElement b){
        if(Objects.equals(a,b))return true;
        return a!=null && b!=null && a.getAsJsonPrimitive().isNumber() && b.getAsJsonPrimitive().isNumber()
                && Math.abs(a.getAsDouble()-b.getAsDouble())<0.00001;
    }
    private void write(JsonObject desired){
        // Selecting an FXK sky mode can turn that module on. Set switches last, including during rollback.
        for(int stage=0;stage<=2;stage++)for(var entry:desired.entrySet()){
            var value=entry.getValue().getAsJsonPrimitive();
            int order=value.isBoolean()?(value.getAsBoolean()?2:1):0;
            if(order!=stage)continue;
            var setting=controls.get(entry.getKey());
            if(!same(setting.read.get(),value))setting.write.accept(value);
        }
        for(var entry:desired.entrySet())if(!same(controls.get(entry.getKey()).read.get(),entry.getValue()))
            throw new IllegalStateException("Rejected visual preference: "+entry.getKey());
    }
    private static JsonObject difference(JsonObject before,JsonObject after){
        var diff=new JsonObject();
        before.entrySet().forEach(e->{if(!same(after.get(e.getKey()),e.getValue()))diff.add(e.getKey(),e.getValue());});
        // Changing the mode back also turns this sky on, even if it was off in both states.
        if(diff.has("sky.mode") || diff.has("panorama.mode"))for(String id:List.of("sky","panorama"))
            if(before.has(id))diff.add(id,before.get(id));
        return diff;
    }
    private String update(JsonObject req,String op){
        if(!op.equals("undo") && !op.equals("apply"))return "Неизвестное действие";
        if(!new JsonPrimitive(revision).equals(req.get("revision")))return "Настройки уже изменились. Повторите запрос.";
        boolean restore=op.equals("undo");
        if(restore && undo==null)return "Нет изменений для отмены";
        if(!restore && (!req.has("changes") || !req.get("changes").isJsonObject()))return "Нужно указать набор настроек";
        var changes=restore?undo:req.getAsJsonObject("changes");
        if(changes==null || changes.size()<1 || changes.size()>controls.size())return "Пустой набор настроек";
        var plan=new JsonObject();
        for(var e:changes.entrySet()){
            var setting=controls.get(e.getKey());
            if(setting==null)return "Эта настройка недоступна Парку";
            if(e.getKey().equals("deep") && !privateGame)return "Skin Deep доступен только в закрытом одиночном мире";
            plan.add(e.getKey(),setting.validate(e.getValue()));
        }
        if(new JsonPrimitive(true).equals(plan.get("sky")) && new JsonPrimitive(true).equals(plan.get("panorama")))return "Выберите один вариант неба";
        try{
            write(plan);
            var updated=snapshot();
            var delta=difference(previous,updated);
            if(!delta.isEmpty()){
                persist.run();
                undo=restore?null:delta;
            }
            previous=updated;revision=UUID.randomUUID().toString();
            return null;
        }catch(RuntimeException ex){
            try{write(difference(previous,snapshot()));}
            catch(RuntimeException incomplete){
                undo=null;previous=snapshot();revision=UUID.randomUUID().toString();
                return "Не все настройки удалось восстановить. Проверьте эффекты в ClickGUI.";
            }
            return "Не удалось применить набор. Восстановил исходные настройки.";
        }
    }

    JsonObject reply(JsonObject request,boolean solo){
        bind();
        var current=snapshot();
        if(solo!=privateGame || !current.equals(previous)){
            previous=current;privateGame=solo;undo=null;revision=UUID.randomUUID().toString();
        }
        String error;
        try{
            String op=request.has("op") && request.get("op").isJsonPrimitive()?request.get("op").getAsString():"";
            error=op.equals("state")?null:update(request,op);
        }catch(IllegalArgumentException|ClassCastException|NullPointerException|UnsupportedOperationException ex){
            error="Проверьте тип и диапазон настройки";
        }
        var state=new JsonObject();var choices=new JsonObject();var ranges=new JsonObject();
        controls.forEach((key,setting)->{
            if(setting.choices!=null)choices.add(key,GSON.toJsonTree(setting.choices));
            if(setting.range!=null)ranges.add(key,GSON.toJsonTree(setting.range));
        });
        state.addProperty("connected",true);state.addProperty("solo",solo);state.addProperty("canUndo",undo!=null);
        state.addProperty("revision",revision);state.add("values",previous.deepCopy());
        state.add("choices",choices);state.add("ranges",ranges);
        if(error!=null)state.addProperty("error",error);
        return state;
    }
}

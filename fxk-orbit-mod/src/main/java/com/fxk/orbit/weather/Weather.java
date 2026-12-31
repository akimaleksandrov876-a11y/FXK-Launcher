package com.fxk.orbit.weather;

import com.fxk.orbit.ui.Catalog.Option;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import static com.fxk.orbit.bridge.OrbitSettings.*;

public enum Weather {
    RAIN("rain","Дождь",0x91a5c0,0x586b87),
    STORM("thunderstorm","Гроза",0x677492,0x38405c),
    SNOW("snowfall","Снегопад",0xc3d6e6,0x869bb3),
    BLIZZARD("blizzard","Метель",0xd0e1ef,0x90a7c8),
    AUTUMN("autumn","Осень",0xffc897,0x83a8cc),
    HALLOWEEN("halloween","Хэллоуин",0x945060,0x402550);

    public static final List<String> NAMES=Arrays.stream(values()).map(mode->mode.title).toList();
    public final String key,title;
    public final int haze,cloud;
    Weather(String key,String title,int haze,int cloud) {
        this.key=key;this.title=title;this.haze=haze;this.cloud=cloud;
    }
    public boolean frozen() {return this==SNOW || this==BLIZZARD;}
    public boolean wet() {return this==RAIN || this==STORM;}
    public static Weather of(String name) {
        if (name==null) return RAIN;
        return switch (name.trim().toLowerCase(Locale.ROOT)) {
            case "гроза","thunderstorm","thunder","storm" -> STORM;
            case "снегопад","snowfall","snow","снег" -> SNOW;
            case "метель","blizzard" -> BLIZZARD;
            case "осень","autumn","fall" -> AUTUMN;
            case "хэллоуин","halloween" -> HALLOWEEN;
            default -> RAIN;
        };
    }

    public static void controls(List<Option> options) {
        Option mode=options.getFirst();
        BooleanSupplier wet=()->of(mode.label()).wet();
        BooleanSupplier snow=()->of(mode.label()).frozen();
        options.replaceAll(option -> switch(option.name()) {
            case "Лужи","Отражения в лужах" -> visibleWhen(option,wet);
            default -> option;
        });
        options.add(4,slider("Частота молний","weather.lightning",42,0,100,()->of(mode.label())==STORM));
        options.add(toggle("Круги от капель","weather.ripples",true,wet));
        options.add(toggle("Следы на снегу","weather.tracks",true,snow));
        options.add(toggle("Облачное небо","weather.clouds",true,ALWAYS));
        options.add(slider("Громкость погоды","weather.volume",65,0,100,ALWAYS));
    }
}

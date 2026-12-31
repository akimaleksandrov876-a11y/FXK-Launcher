package com.fxk.orbit.weather;

import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class WeatherTest {
    @Test void everyModeSurvivesGuiAndJson() {
        assertEquals(6, new HashSet<>(Weather.NAMES).size());
        for (var mode : Weather.values()) {
            assertSame(mode,Weather.of(mode.title));
            assertSame(mode,Weather.of(mode.key));
            assertFalse(mode.wet() && mode.frozen());
        }
        assertSame(Weather.RAIN, Weather.of(null));
        assertSame(Weather.SNOW, Weather.of(" Снег  "));
        assertSame(Weather.STORM, Weather.of("thunder"));
    }

    @Test void weatherColumnsUseWorldCoordinates() {
        var samples=new HashSet<Integer>();
        for(int i=-500;i<500;i++) {
            int seed=WeatherScene.hash(29740836+i,-29603492);
            assertTrue(samples.add(seed));
            float u=WeatherScene.unit(seed);
            assertTrue(0<=u && u<1);
        }
    }
}

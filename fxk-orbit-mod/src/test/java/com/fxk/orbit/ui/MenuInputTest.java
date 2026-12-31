package com.fxk.orbit.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

class MenuInputTest {
    @Test
    void tappingSwitchDoesNotAlsoSelectItsCard() {
        var events = new ArrayList<String>();
        var ui = new Controls();
        ui.begin(90, 25);
        ui.button(0, 0, 100, 50, () -> events.add("select"));
        ui.button(80, 0, 20, 50, () -> events.add("toggle"));
        ui.press(90, 25, 0);
        ui.begin(90, 25); // a frame elapsed between touch and release
        ui.release(90, 25, 0);
        assertEquals(List.of("toggle"), events);
        assertFalse(ui.busy());
    }

    @Test
    void swipingOrCancellingDoesNotToggleModule() {
        var ui = new Controls();
        ui.begin(50, 20);
        ui.button(0, 0, 100, 50, () -> fail("Unintended toggle"));
        ui.press(50, 20, 0);
        ui.drag(50, 40);
        ui.release(50, 40, 0);
        ui.press(50, 20, 0);
        ui.cancel();
        ui.release(50, 20, 0);
        assertFalse(ui.busy());
    }

    @Test
    void sliderTracksPointerUntilRelease() {
        var positions = new ArrayList<Float>();
        var ui = new Controls();
        ui.begin(0, 0);
        ui.slider(0, 0, 100, 24, (x, y) -> positions.add(x));
        ui.press(15, 8, 0);
        ui.drag(130, 35);
        ui.release(130, 35, 0);
        ui.drag(80, 15);
        assertEquals(List.of(15f, 130f), positions);
    }

    @Test
    void searchEditsWholeCodePointsAndIgnoresLineBreaks() {
        var input = new TextInput("Future", 9);
        input.select();
        input.type("плот\nность\t!");
        assertEquals("плотность", input.value());
        input.select();
        input.type("а🪐б");
        input.key(GLFW_KEY_LEFT, 0, null);
        input.key(GLFW_KEY_BACKSPACE, 0, null);
        assertEquals("аб", input.value());
        input.type("в");
        assertEquals("авб", input.value());
    }
}

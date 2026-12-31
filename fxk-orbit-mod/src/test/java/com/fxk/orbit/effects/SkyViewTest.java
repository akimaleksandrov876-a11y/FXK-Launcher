package com.fxk.orbit.effects;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SkyViewTest {
    @Test void drawingBeforeTheFirstCameraFrameDoesNotPermanentlyDisableTheSky() {
        SkyView.end();
        assertTrue(SkyView.render(null, "aurora"));
        assertTrue(SkyView.render(null, null));
        assertTrue(SkyView.usable());
    }
}

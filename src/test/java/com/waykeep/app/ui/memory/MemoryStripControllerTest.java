package com.waykeep.app.ui.memory;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MemoryStripControllerTest {

    @Test
    public void animatesSelectedMoodOnApi28WithAnimationsEnabled() {
        assertTrue(MemoryStripController.shouldAnimate(true, 28, true));
    }

    @Test
    public void staysStaticBelowApi28() {
        // AnimatedImageDrawable and ImageDecoder do not exist on 26/27.
        assertFalse(MemoryStripController.shouldAnimate(true, 27, true));
    }

    @Test
    public void staysStaticWhenAnimationsDisabledOrNoMoodSelected() {
        assertFalse(MemoryStripController.shouldAnimate(true, 28, false));
        assertFalse(MemoryStripController.shouldAnimate(false, 28, true));
    }
}

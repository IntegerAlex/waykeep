package com.waykeep.app.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The acquiring state must show that work is happening, not a dead grey button. */
public class AcquisitionProgressTest {

    @Test
    public void firstSecondsAreShownDirectly() {
        assertEquals("Locating · 0s", AcquisitionProgress.label(0));
        assertEquals("Locating · 12s", AcquisitionProgress.label(12_000));
    }

    @Test
    public void longWaitsSwitchToMinutes() {
        assertEquals("Locating · 2m 05s", AcquisitionProgress.label(125_000));
        assertEquals("Locating · 10m 00s", AcquisitionProgress.label(600_000));
    }
}

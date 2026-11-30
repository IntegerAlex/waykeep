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

    @Test
    public void longWaitsExplainWhatTheReceiverIsDoing() {
        String status = "Searching for satellites (0/3) · acquiring 5m 12s";
        assertEquals(status, AcquisitionProgress.detail(120_000, status));
        assertEquals("No GPS fix after 5m 00s: " + status,
                AcquisitionProgress.detail(300_000, status));
        assertEquals("No GPS fix after 9m 30s: " + status,
                AcquisitionProgress.detail(570_000, status));
    }
}

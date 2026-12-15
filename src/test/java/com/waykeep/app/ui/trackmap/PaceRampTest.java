package com.waykeep.app.ui.trackmap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PaceRampTest {

    @Test
    public void secondsPerKmConverts() {
        assertEquals(300, PaceRamp.secondsPerKm(1000, 300_000), 0.001);
        assertEquals(600, PaceRamp.secondsPerKm(500, 300_000), 0.001);
    }

    @Test
    public void secondsPerKmRejectsEmptySegments() {
        assertTrue(Double.isNaN(PaceRamp.secondsPerKm(0, 10_000)));
        assertTrue(Double.isNaN(PaceRamp.secondsPerKm(100, 0)));
        assertTrue(Double.isNaN(PaceRamp.secondsPerKm(100, -5)));
    }

    @Test
    public void percentileInterpolatesAndClamps() {
        double[] sorted = {1, 2, 3, 4};
        assertEquals(1, PaceRamp.percentile(sorted, 0), 0.001);
        assertEquals(4, PaceRamp.percentile(sorted, 1), 0.001);
        assertEquals(2.5, PaceRamp.percentile(sorted, 0.5), 0.001);
        assertEquals(1, PaceRamp.percentile(sorted, -1), 0.001);
        assertEquals(4, PaceRamp.percentile(sorted, 2), 0.001);
        assertTrue(Double.isNaN(PaceRamp.percentile(new double[0], 0.5)));
    }

    @Test
    public void fractionClampsToTheRamp() {
        assertEquals(0f, PaceRamp.fraction(200, 200, 400), 0.001f);
        assertEquals(0.5f, PaceRamp.fraction(300, 200, 400), 0.001f);
        assertEquals(1f, PaceRamp.fraction(500, 200, 400), 0.001f);
        assertEquals(0.5f, PaceRamp.fraction(300, 400, 400), 0.001f);
    }

    @Test
    public void blendHitsBothEndsAndTheMiddle() {
        int fast = 0xFF00E5FF;
        int slow = 0xFFA7B3AD;
        assertEquals(fast, PaceRamp.blend(fast, slow, 0));
        assertEquals(slow, PaceRamp.blend(fast, slow, 1));
        int middle = PaceRamp.blend(fast, slow, 0.5f);
        assertEquals(0xFF, (middle >>> 24) & 0xFF);
        assertEquals((int) Math.round((0x00 + 0xA7) / 2.0), (middle >>> 16) & 0xFF);
    }
}

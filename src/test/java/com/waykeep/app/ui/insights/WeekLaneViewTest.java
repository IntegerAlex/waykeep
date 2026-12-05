package com.waykeep.app.ui.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WeekLaneViewTest {

    @Test
    public void unchangedValuesAreInstant() {
        assertEquals(0L, WeekLaneView.animationDurationMs(false, true, false));
        assertEquals(0L, WeekLaneView.animationDurationMs(true, true, false));
    }

    @Test
    public void disabledAnimationsAreInstantEvenOnFirstShow() {
        assertEquals(0L, WeekLaneView.animationDurationMs(true, false, true));
        assertEquals(0L, WeekLaneView.animationDurationMs(false, false, true));
    }

    @Test
    public void firstShowUsesLongDurationLaterChangesUseShort() {
        assertEquals(450L, WeekLaneView.animationDurationMs(true, false, false));
        assertEquals(200L, WeekLaneView.animationDurationMs(false, false, false));
    }

    @Test
    public void sameValuesComparesSanitizedTriples() {
        assertTrue(WeekLaneView.sameValues(100, 200, 50, 100, 200, 50));
        assertFalse(WeekLaneView.sameValues(100, 200, 50, 101, 200, 50));
        assertFalse(WeekLaneView.sameValues(100, 200, 50, 100, 201, 50));
        assertFalse(WeekLaneView.sameValues(100, 200, 50, 100, 200, 51));
        // NaN/invalid sanitize to 0, so NaN and 0 are the same key.
        assertTrue(WeekLaneView.sameValues(Double.NaN, 0, -5, 0, Double.NaN, 0));
    }

    @Test
    public void targetProgressClampsAndSanitizes() {
        assertEquals(0.5f, WeekLaneView.targetProgress(50, 100), 0.001f);
        assertEquals(1f, WeekLaneView.targetProgress(150, 100), 0.001f);
        assertEquals(0f, WeekLaneView.targetProgress(50, 0), 0.001f);
        assertEquals(0f, WeekLaneView.targetProgress(-10, 100), 0.001f);
        assertEquals(0f, WeekLaneView.targetProgress(Double.NaN, 100), 0.001f);
        assertEquals(0f, WeekLaneView.targetProgress(50, Double.POSITIVE_INFINITY), 0.001f);
    }
}

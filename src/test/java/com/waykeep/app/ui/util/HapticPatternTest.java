package com.waykeep.app.ui.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

/**
 * Recording feedback must be tellable apart by touch alone.
 * A single generic buzz is the reported failure on Stryd and on older Android APIs.
 */
public class HapticPatternTest {

    @Test
    public void recordingActionsHaveDistinctPatterns() {
        long[] start = HapticPattern.forAction(UiHaptics.Action.START);
        long[] pause = HapticPattern.forAction(UiHaptics.Action.PAUSE);
        long[] stop = HapticPattern.forAction(UiHaptics.Action.STOP);

        assertTrue(start.length > 0);
        assertTrue(pause.length > 0);
        assertTrue(stop.length > 0);
        assertFalse("start and pause must not feel the same", Arrays.equals(start, pause));
        assertFalse("start and stop must not feel the same", Arrays.equals(start, stop));
        assertFalse("pause and stop must not feel the same", Arrays.equals(pause, stop));
    }

    @Test
    public void stopIsNotASingleOneShot() {
        long[] stop = HapticPattern.forAction(UiHaptics.Action.STOP);
        assertTrue("a long single buzz was the behaviour users complained about", stop.length >= 3);
    }

    @Test
    public void tapStaysASingleShortPulse() {
        long[] tap = HapticPattern.forAction(UiHaptics.Action.TAP);
        assertTrue(tap.length == 2);
        assertTrue(tap[1] <= 20);
    }
}

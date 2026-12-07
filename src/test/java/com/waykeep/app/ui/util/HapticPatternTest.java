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
    public void everyActionHasADistinctPattern() {
        UiHaptics.Action[] actions = UiHaptics.Action.values();
        for (int i = 0; i < actions.length; i++) {
            long[] pattern = HapticPattern.forAction(actions[i]);
            assertTrue(actions[i] + " must have a pattern", pattern.length > 0);
            for (int j = i + 1; j < actions.length; j++) {
                assertFalse(actions[i] + " and " + actions[j] + " must not feel the same",
                        Arrays.equals(pattern, HapticPattern.forAction(actions[j])));
            }
        }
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

package com.waykeep.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TrackListRouteHeroTransitionTest {

    @Test
    public void sharedElementUsedWhenBitmapPresentAndAnimationsEnabled() {
        assertTrue(TrackListActivity.useSharedElementTransition(false, true));
    }

    @Test
    public void reducedMotionFallsBackToPlainLaunch() {
        assertFalse(TrackListActivity.useSharedElementTransition(true, true));
    }

    @Test
    public void missingBitmapFallsBackToPlainLaunch() {
        assertFalse(TrackListActivity.useSharedElementTransition(false, false));
    }
}

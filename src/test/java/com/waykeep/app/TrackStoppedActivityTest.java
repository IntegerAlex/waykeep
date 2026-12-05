package com.waykeep.app;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TrackStoppedActivityTest {

    @Test
    public void heroSettleUsesLongTokenWhenAnimationsEnabled() {
        // motionDurationLong1 = 450 ms (M3 token), the one expressive moment per run.
        assertEquals(450L, TrackStoppedActivity.heroSettleDurationMs(false));
    }

    @Test
    public void heroSettleSnapsInstantlyWhenAnimationsDisabled() {
        assertEquals(0L, TrackStoppedActivity.heroSettleDurationMs(true));
    }
}

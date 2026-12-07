package com.waykeep.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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

    @Test
    public void heroSettleStartsSlightlyScaledWhenAnimationsEnabled() {
        assertEquals(1.04f, TrackStoppedActivity.heroSettleStartScale(false), 0f);
    }

    @Test
    public void heroSettleStartsAtRestWhenAnimationsDisabled() {
        assertEquals(1f, TrackStoppedActivity.heroSettleStartScale(true), 0f);
    }

    @Test
    public void saveConfirmsOnlyWhenRowsWereUpdated() {
        assertTrue(TrackStoppedActivity.shouldConfirmSave(1));
        assertFalse(TrackStoppedActivity.shouldConfirmSave(0));
    }
}

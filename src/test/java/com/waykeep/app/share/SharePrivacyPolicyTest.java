package com.waykeep.app.share;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Share cards are a Story-sized snapshot, not a full training-data dump. */
public class SharePrivacyPolicyTest {

    @Test
    public void heartRateIsNotPrintedOnShareCards() {
        assertFalse(ShareStatsPolicy.includeHeartRate());
    }

    @Test
    public void elevationRemainsAnOptionalExtra() {
        assertTrue(ShareStatsPolicy.includeElevation());
    }

    @Test
    public void weeklyCardUsesThreeStatsWhenAGoalExists() {
        assertEquals(3, WeeklyShareStats.cardCount(true));
        assertEquals(2, WeeklyShareStats.cardCount(false));
    }
}

package com.waykeep.app.share;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.util.EnumSet;
import java.util.Set;

import org.junit.Test;

/** Share cards are a Story-sized snapshot, not a full training-data dump. */
public class SharePrivacyPolicyTest {

    @Test
    public void heartRateIsNotPrintedOnShareCards() {
        assertFalse(ShareStatsPolicy.includeHeartRate());
    }

    @Test
    public void storedStatNamesRoundTripInDisplayOrder() {
        Set<ShareStat> parsed = TrackShareImageGenerator.parseStats(
                Set.of("ELEVATION", "DISTANCE", "no_such_stat"));
        assertEquals(EnumSet.of(ShareStat.DISTANCE, ShareStat.ELEVATION), parsed);
    }

    @Test
    public void emptyOrUnknownSelectionFallsBackToTheDefaults() {
        assertEquals(EnumSet.of(ShareStat.DISTANCE, ShareStat.MOVING_TIME, ShareStat.PACE),
                TrackShareImageGenerator.parseStats(Set.of("no_such_stat")));
    }
}

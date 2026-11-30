package com.waykeep.app.data.statistics;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.waykeep.app.data.models.TrackPoint;

/**
 * A segment break made by the recorder (cold-start network hop, GPS loss, maximum gap) must
 * stop the distance chain. Otherwise a bogus fix is counted as movement and the activity is
 * inflated -- the data-integrity failure seen on 2026-11-30.
 */
public class AutomaticSegmentDistanceTest {

    @Test
    public void manualSegmentStartBreaksTheDistanceChain() {
        assertTrue(TrackStatisticsUpdater.breaksDistanceChain(TrackPoint.Type.SEGMENT_START_MANUAL));
    }

    @Test
    public void automaticSegmentStartBreaksTheDistanceChainToo() {
        assertTrue(TrackStatisticsUpdater.breaksDistanceChain(TrackPoint.Type.SEGMENT_START_AUTOMATIC));
    }

    @Test
    public void ordinaryPointsKeepTheDistanceChain() {
        assertFalse(TrackStatisticsUpdater.breaksDistanceChain(TrackPoint.Type.TRACKPOINT));
        assertFalse(TrackStatisticsUpdater.breaksDistanceChain(TrackPoint.Type.IDLE));
        assertFalse(TrackStatisticsUpdater.breaksDistanceChain(TrackPoint.Type.SEGMENT_END_MANUAL));
    }
}

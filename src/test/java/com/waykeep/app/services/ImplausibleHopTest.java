package com.waykeep.app.services;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.Test;

import com.waykeep.app.data.models.Distance;

/** A coordinate jump that cannot have been covered in the elapsed time is not movement. */
public class ImplausibleHopTest {

    private static final Instant T0 = Instant.parse("2026-11-30T01:53:53Z");

    @Test
    public void the2026November30ColdStartHopIsImplausible() {
        // 154 m in 3 s = 51 m/s while the receiver reported 0.8 m/s.
        assertTrue(TrackRecordingManager.isImplausibleHop(Distance.of(154), Duration.ofSeconds(3)));
    }

    @Test
    public void aRunningHopIsPlausible() {
        assertFalse(TrackRecordingManager.isImplausibleHop(Distance.of(15), Duration.ofSeconds(3)));
    }

    @Test
    public void aFastCyclingHopIsPlausible() {
        assertFalse(TrackRecordingManager.isImplausibleHop(Distance.of(60), Duration.ofSeconds(3)));
    }

    @Test
    public void distanceWithoutElapsedTimeIsImplausible() {
        assertTrue(TrackRecordingManager.isImplausibleHop(Distance.of(154), Duration.ZERO));
    }

    @Test
    public void zeroDistanceIsAlwaysPlausible() {
        assertFalse(TrackRecordingManager.isImplausibleHop(Distance.ZERO, Duration.ZERO));
    }

    @Test
    public void negativeElapsedTimeIsImplausible() {
        assertTrue(TrackRecordingManager.isImplausibleHop(Distance.of(154), Duration.ofSeconds(-3)));
    }
}

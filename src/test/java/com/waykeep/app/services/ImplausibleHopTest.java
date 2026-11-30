package com.waykeep.app.services;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.Duration;

import org.junit.Test;

import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.Speed;

/** A coordinate jump that outruns the chip's own speed reading is a bad fix, not movement. */
public class ImplausibleHopTest {

    @Test
    public void the2026November30ColdStartHopIsImplausible() {
        // 154 m in 3 s = 51 m/s while the receiver reported 0.8 m/s.
        assertTrue(TrackRecordingManager.isImplausibleHop(
                Distance.of(154), Duration.ofSeconds(3), Speed.of(0.8)));
    }

    @Test
    public void aRunningHopIsPlausible() {
        assertFalse(TrackRecordingManager.isImplausibleHop(
                Distance.of(15), Duration.ofSeconds(3), Speed.of(5)));
    }

    @Test
    public void aFastCyclingHopIsPlausible() {
        assertFalse(TrackRecordingManager.isImplausibleHop(
                Distance.of(60), Duration.ofSeconds(3), Speed.of(20)));
    }

    @Test
    public void aSmallNoiseHopAtWalkingSpeedIsImplausible() {
        // 20 m in 2 s while the chip says 2.5 m/s: this is the drift that doubled the run.
        assertTrue(TrackRecordingManager.isImplausibleHop(
                Distance.of(20), Duration.ofSeconds(2), Speed.of(2.5)));
    }

    @Test
    public void distanceWithoutElapsedTimeIsImplausible() {
        assertTrue(TrackRecordingManager.isImplausibleHop(
                Distance.of(154), Duration.ZERO, Speed.of(1)));
    }

    @Test
    public void zeroDistanceIsAlwaysPlausible() {
        assertFalse(TrackRecordingManager.isImplausibleHop(
                Distance.ZERO, Duration.ZERO, Speed.of(1)));
    }

    @Test
    public void negativeElapsedTimeIsImplausible() {
        assertTrue(TrackRecordingManager.isImplausibleHop(
                Distance.of(154), Duration.ofSeconds(-3), Speed.of(1)));
    }

    @Test
    public void withoutAReportedSpeedTheHardCapApplies() {
        assertTrue(TrackRecordingManager.isImplausibleHop(
                Distance.of(154), Duration.ofSeconds(3), null));
        assertFalse(TrackRecordingManager.isImplausibleHop(
                Distance.of(15), Duration.ofSeconds(3), null));
    }
}

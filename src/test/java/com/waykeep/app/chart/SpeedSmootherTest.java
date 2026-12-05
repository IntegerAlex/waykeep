package com.waykeep.app.chart;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.Duration;
import java.time.Instant;

import com.waykeep.app.data.models.Speed;

public class SpeedSmootherTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    private static Instant at(long seconds) {
        return T0.plus(Duration.ofSeconds(seconds));
    }

    @Test
    public void firstSamplePassesThrough() {
        SpeedSmoother smoother = new SpeedSmoother();
        assertEquals(3.0, smoother.add(T0, Speed.of(3.0)).toMPS(), 0.0001);
    }

    @Test
    public void averagesTheWindow() {
        SpeedSmoother smoother = new SpeedSmoother();
        smoother.add(at(0), Speed.of(2.0));
        smoother.add(at(5), Speed.of(4.0));
        // The 0 s sample is exactly at the window edge and still counts.
        assertEquals(4.0, smoother.add(at(10), Speed.of(6.0)).toMPS(), 0.0001);
    }

    @Test
    public void dropsSamplesOlderThanTheWindow() {
        SpeedSmoother smoother = new SpeedSmoother();
        // Sampled every 20 s so no gap reaches the 30 s pause threshold: this isolates window
        // expiry. By t=46 only the t=20 and t=40 samples remain in the 45 s window.
        smoother.add(at(0), Speed.of(10.0));
        smoother.add(at(20), Speed.of(10.0));
        smoother.add(at(40), Speed.of(10.0));
        // (10+10+2)/3 = 7.33: t=0 expired. If it were kept the mean would be (10+10+10+2)/4 = 8.
        assertEquals(22d / 3d, smoother.add(at(46), Speed.of(2.0)).toMPS(), 0.0001);
    }

    @Test
    public void windowIsLongerThanTheSamplingGap() {
        // The window must outlive the 3-8 s GPS cadence, or averaging does nothing.
        org.junit.Assert.assertTrue(SpeedSmoother.WINDOW_MS >= 30_000);
        // And a pause must still be recognised as one.
        org.junit.Assert.assertTrue(SpeedSmoother.PAUSE_GAP_MS < SpeedSmoother.WINDOW_MS);
    }

    @Test
    public void nullSpeedClearsTheWindow() {
        SpeedSmoother smoother = new SpeedSmoother();
        smoother.add(at(0), Speed.of(8.0));
        assertNull(smoother.add(at(2), null));
        // The old 8 m/s sample must not leak into the next run.
        assertEquals(2.0, smoother.add(at(3), Speed.of(2.0)).toMPS(), 0.0001);
    }

    @Test
    public void pauseGapClearsTheWindow() {
        SpeedSmoother smoother = new SpeedSmoother();
        smoother.add(at(0), Speed.of(8.0));
        // A 35 s hole is a stop: the next run starts fresh instead of averaging across it.
        assertEquals(2.0, smoother.add(at(35), Speed.of(2.0)).toMPS(), 0.0001);
    }

    @Test
    public void resetDropsEverything() {
        SpeedSmoother smoother = new SpeedSmoother();
        smoother.add(T0, Speed.of(9.0));
        smoother.reset();
        assertEquals(1.0, smoother.add(at(1), Speed.of(1.0)).toMPS(), 0.0001);
    }
}

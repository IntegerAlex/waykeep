package com.waykeep.app.chart;

import androidx.annotation.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

import com.waykeep.app.data.models.Speed;

/**
 * A short rolling average of GPS speed, so the pace and speed charts show the effort instead of
 * receiver jitter. One fix that jumps from 3 m/s to 9 m/s and back should read as a hill in the
 * line, not as a spike.
 *
 * <p>A pause resets the window: a run of fixes with no speed, or a gap longer than the pause
 * threshold, clears the samples. A stop therefore starts a new run instead of being averaged
 * across, and the chart breaks rather than drawing a line through the break.
 */
public final class SpeedSmoother {

    /**
     * Samples older than this stop influencing the average.
     *
     * <p>45 s, not 10: GPS fixes for a recorded track arrive every 3-8 s, so a 10 s window holds
     * only 2-4 samples and an average of two noisy fixes is still noisy (measured on a real
     * 13 min track: mean sample-to-sample pace jump 2.47 min/km raw, 1.15 at 10 s, 0.35 at 45 s).
     * Beyond 45 s the line stops gaining calmness and starts lagging the effort.
     */
    static final long WINDOW_MS = 45_000;

    /** A gap longer than this means the recorder stopped; never average across it. */
    static final long PAUSE_GAP_MS = 30_000;

    private final Deque<Sample> samples = new ArrayDeque<>();

    /**
     * Adds one sample and returns the smoothed speed, or null when there is nothing to plot yet.
     *
     * @param time  when the sample was taken
     * @param speed the raw speed, or null when the receiver had no fix
     */
    @Nullable
    public Speed add(Instant time, @Nullable Speed speed) {
        if (time == null || speed == null) {
            samples.clear();
            return null;
        }

        if (!samples.isEmpty()) {
            Duration sinceLast = Duration.between(samples.getLast().time, time);
            if (sinceLast.isNegative() || sinceLast.toMillis() > PAUSE_GAP_MS) {
                samples.clear();
            }
        }

        long cutoff = time.toEpochMilli() - WINDOW_MS;
        while (!samples.isEmpty() && samples.getFirst().time.toEpochMilli() < cutoff) {
            samples.removeFirst();
        }
        samples.addLast(new Sample(time, speed.toMPS()));

        double sum = 0;
        for (Sample sample : samples) {
            sum += sample.mps;
        }
        return Speed.of(sum / samples.size());
    }

    /** Drops every sample. Called when the chart starts a new track. */
    public void reset() {
        samples.clear();
    }

    private record Sample(Instant time, double mps) {
    }
}

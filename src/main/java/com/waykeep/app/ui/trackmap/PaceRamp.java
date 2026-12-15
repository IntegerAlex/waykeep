package com.waykeep.app.ui.trackmap;

/**
 * Pure math for colouring a route by pace. No Android types, so it runs in JVM tests.
 */
final class PaceRamp {

    private PaceRamp() {
    }

    /** Seconds per kilometre, or {@code NaN} when the segment is too short or carries no time. */
    static double secondsPerKm(double meters, long millis) {
        if (meters < 1 || millis <= 0) {
            return Double.NaN;
        }
        return millis / 1000.0 * 1000.0 / meters;
    }

    /** Value at percentile {@code p} (0..1) of an already sorted array; {@code NaN} when empty. */
    static double percentile(double[] sorted, double p) {
        if (sorted.length == 0) {
            return Double.NaN;
        }
        double index = Math.max(0, Math.min(1, p)) * (sorted.length - 1);
        int low = (int) Math.floor(index);
        int high = (int) Math.ceil(index);
        double weight = index - low;
        return sorted[low] * (1 - weight) + sorted[high] * weight;
    }

    /**
     * Position on the colour ramp: 0 is the fast end, 1 the slow end, 0.5 when the bounds
     * are degenerate (all segments the same pace).
     */
    static float fraction(double pace, double fast, double slow) {
        if (!(slow > fast)) {
            return 0.5f;
        }
        return (float) Math.max(0, Math.min(1, (pace - fast) / (slow - fast)));
    }

    /** ARGB interpolation, spelled out so it does not need android.graphics.Color. */
    static int blend(int from, int to, float fraction) {
        float f = Math.max(0, Math.min(1, fraction));
        int a = channel(from, to, f, 24);
        int r = channel(from, to, f, 16);
        int g = channel(from, to, f, 8);
        int b = channel(from, to, f, 0);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int channel(int from, int to, float fraction, int shift) {
        int fromChannel = (from >>> shift) & 0xFF;
        int toChannel = (to >>> shift) & 0xFF;
        return Math.round(fromChannel + (toChannel - fromChannel) * fraction);
    }
}

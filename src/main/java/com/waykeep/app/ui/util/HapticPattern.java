package com.waykeep.app.ui.util;

/**
 * Touch-distinguishable feedback patterns for recording actions.
 *
 * <p>VibrationEffect waveform timings: a leading 0 is the start delay, positive values are
 * on-milliseconds and the values between them are off-milliseconds. The three recording actions
 * use different pulse counts and lengths so they can be told apart in a pocket or on a wrist.
 * Kotlin/Java only; no Android classes here so the contract stays unit-testable.</p>
 */
public final class HapticPattern {

    private HapticPattern() {
    }

    public enum Mode {
        OFF, SUBTLE, DISTINCT
    }

    public static long[] forAction(UiHaptics.Action action) {
        return switch (action) {
            case TAP -> new long[]{0, 10};
            case START -> new long[]{0, 20, 60, 20};
            case PAUSE -> new long[]{0, 60, 80, 60};
            case STOP -> new long[]{0, 180, 80, 60};
            case SAVED -> new long[]{0, 30, 50, 30};
        };
    }
}

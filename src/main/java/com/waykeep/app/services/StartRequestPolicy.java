package com.waykeep.app.services;

import java.time.Duration;

import com.waykeep.app.sensors.GpsStatusValue;

/**
 * The state machine behind the main Start control.
 *
 * <p>One tap must always do something visible, but recording may only begin on a usable fix:
 * starting on an unsettled fix is the cold-start distance corruption guarded in
 * {@link StartButtonPolicy}. The activity owns the views and the countdown timer; this class
 * owns the transitions so they can be tested on the JVM.</p>
 */
public final class StartRequestPolicy {

    /** Where the pending start is: nothing pending, waiting for a fix, or counting down. */
    public enum Phase { IDLE, WAITING_FOR_FIX, COUNTDOWN }

    /** What a Start tap should do next. */
    public enum Decision { START_NOW, WAIT, CANCEL, OPEN_LOCATION_SETTINGS }

    private static final int COUNTDOWN_SECONDS = 3;

    private StartRequestPolicy() {
    }

    public static Decision onStartTap(Phase phase, boolean gpsReady, boolean locationEnabled,
                                      boolean gpsStarted) {
        if (phase != Phase.IDLE) {
            // A second tap while waiting or counting is the cancel gesture, never a second start.
            return Decision.CANCEL;
        }
        if (!locationEnabled) {
            return Decision.OPEN_LOCATION_SETTINGS;
        }
        // Without a running sensor session nothing can be ready yet: start it and wait.
        return gpsReady && gpsStarted ? Decision.START_NOW : Decision.WAIT;
    }

    public static Phase onFixChanged(Phase phase, boolean hasFix) {
        if (phase == Phase.WAITING_FOR_FIX && hasFix) {
            return Phase.COUNTDOWN;
        }
        if (phase == Phase.COUNTDOWN && !hasFix) {
            // Losing the fix mid-countdown aborts it: never record on an unsettled fix.
            return Phase.WAITING_FOR_FIX;
        }
        return phase;
    }

    public static int countdownSeconds() {
        return COUNTDOWN_SECONDS;
    }

    /**
     * The longest a fix may be old and still start a track, for the configured sampling interval.
     * The GPS status alone is not enough: it stays "fixed" for up to 30 s plus the interval after
     * updates stop, so a start could otherwise begin on a fix that no longer exists.
     */
    public static Duration maxFixAge(Duration samplingInterval) {
        return Duration.ofSeconds(5).plus(samplingInterval);
    }

    /** Whether the last accepted GNSS fix is current enough to create a track on. */
    public static boolean isFixFresh(GpsStatusValue gps, long lastAcceptedFixElapsedNanos,
                                     long nowElapsedNanos, Duration maxAge) {
        if (!gps.hasGoodSignal() || lastAcceptedFixElapsedNanos <= 0) {
            return false;
        }
        long ageNanos = nowElapsedNanos - lastAcceptedFixElapsedNanos;
        return ageNanos >= 0 && ageNanos <= maxAge.toNanos();
    }

    /**
     * Whether Home may start the GPS sensor session by itself.
     *
     * <p>The recording status must be known first: after rotation or process death the
     * default status reads "not recording" until the bound service delivers the real one,
     * so acquiring on that default would start sensors behind an active recording.</p>
     */
    public static boolean shouldAutoAcquire(boolean recordingStatusReady, boolean recording,
                                            boolean paused, boolean gpsStarted,
                                            boolean locationEnabled, boolean gpsPermissionGranted,
                                            boolean gpsStoppedByUser) {
        return recordingStatusReady && !recording && !paused && !gpsStarted
                && locationEnabled && gpsPermissionGranted && !gpsStoppedByUser;
    }

    /**
     * Whether leaving Home may tear down the GPS warm-up session.
     *
     * <p>The warm-up exists to make Start instant while Home is visible, not to keep a
     * foreground notification and the location chip alive in the background. A recording
     * (running or paused) owns its session and must survive; a start already in flight is
     * left alone so a track cannot begin behind a service teardown; and a rotation is not
     * leaving the app at all.</p>
     */
    public static boolean shouldStopWarmupOnHomeHidden(boolean recordingStatusReady,
                                                       boolean recording, boolean paused,
                                                       boolean startRequestInFlight,
                                                       boolean changingConfigurations) {
        return recordingStatusReady && !recording && !paused && !startRequestInFlight
                && !changingConfigurations;
    }
}

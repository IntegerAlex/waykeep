package com.waykeep.app.support;

import java.util.concurrent.TimeUnit;

/**
 * Decides when the optional support reminder may appear.
 *
 * <p>The reminder follows recordings, not a calendar: it is eligible only after a recording
 * newer than the last anchor and 30 days after that anchor. If someone stops recording, the
 * app stays quiet instead of nagging on launch.</p>
 */
public final class SupportReminderPolicy {

    public static final long COOLDOWN_MILLIS = TimeUnit.DAYS.toMillis(30);

    // A clock moved backwards can leave a stored timestamp in the future. Ignore it rather
    // than block the reminder for months.
    private static final long CLOCK_GUARD_MILLIS = TimeUnit.DAYS.toMillis(1);

    private SupportReminderPolicy() {
    }

    /**
     * @param latestTrackStartMillis start time of the newest saved track, or 0 when there is none
     * @param anchorMillis           first recording that started the clock, or the last time the
     *                               reminder was shown; 0 means no anchor yet
     * @param enabled                the user has not opted out of reminders
     */
    public static boolean shouldShow(long nowMillis, long latestTrackStartMillis, long anchorMillis,
                                     boolean enabled, boolean recording) {
        if (!enabled || recording || latestTrackStartMillis <= 0 || anchorMillis <= 0) {
            return false;
        }
        if (latestTrackStartMillis <= anchorMillis) {
            return false;
        }
        return nowMillis >= anchorMillis + COOLDOWN_MILLIS;
    }

    /** Repairs an anchor left in the future by a clock change. */
    public static long normalizeAnchor(long nowMillis, long anchorMillis) {
        if (anchorMillis <= 0) {
            return 0;
        }
        return anchorMillis > nowMillis + CLOCK_GUARD_MILLIS ? nowMillis : anchorMillis;
    }
}

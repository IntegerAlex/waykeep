package com.waykeep.app.ui;

import java.util.Locale;

/** Live label for the grey Start button while GPS is acquiring. */
public final class AcquisitionProgress {

    private AcquisitionProgress() {
    }

    private static final long LONG_WAIT_MILLIS = 5 * 60 * 1000;

    public static String label(long elapsedMillis) {
        return "Locating · " + duration(elapsedMillis);
    }

    /**
     * The service already knows whether the chip sees satellites or has a coarse position.
     * Once the wait passes five minutes, say plainly that no fix arrived and hand that detail
     * to the user instead of leaving a grey button with no explanation.
     */
    public static String detail(long elapsedMillis, String statusText) {
        if (elapsedMillis < LONG_WAIT_MILLIS) {
            return statusText;
        }
        return "No GPS fix after " + duration(elapsedMillis) + ": " + statusText;
    }

    private static String duration(long elapsedMillis) {
        long seconds = Math.max(0, elapsedMillis / 1000);
        if (seconds < 60) {
            return seconds + "s";
        }
        return String.format(Locale.US, "%dm %02ds", seconds / 60, seconds % 60);
    }
}

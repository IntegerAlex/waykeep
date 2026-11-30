package com.waykeep.app.ui;

import java.util.Locale;

/** Live label for the grey Start button while GPS is acquiring. */
public final class AcquisitionProgress {

    private AcquisitionProgress() {
    }

    public static String label(long elapsedMillis) {
        long seconds = Math.max(0, elapsedMillis / 1000);
        if (seconds < 60) {
            return "Locating · " + seconds + "s";
        }
        return String.format(Locale.US, "Locating · %dm %02ds", seconds / 60, seconds % 60);
    }
}

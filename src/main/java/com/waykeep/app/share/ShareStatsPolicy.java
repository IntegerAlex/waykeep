package com.waykeep.app.share;

/**
 * Which measurements may appear on a shared image.
 *
 * <p>Measured export data: heart rate was on under 3% of shared run photos even though it is
 * recorded on most runs, while the route appeared on about a third. Share images keep the three
 * headline numbers, an optional elevation extra and a route line — never heart rate.</p>
 */
public final class ShareStatsPolicy {

    private ShareStatsPolicy() {
    }

    public static boolean includeHeartRate() {
        return false;
    }

    public static boolean includeElevation() {
        return true;
    }
}

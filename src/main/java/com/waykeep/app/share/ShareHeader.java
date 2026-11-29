package com.waykeep.app.share;

/**
 * Share card header.
 *
 * <p>The optional title is the user's private activity name. The date line always keeps the
 * activity type beside the date — it does not change when the title is switched off.</p>
 */
public final class ShareHeader {

    public static final boolean DEFAULT_INCLUDE_TITLE = false;

    private ShareHeader() {
    }

    public static String title(String trackName, boolean includeTitle) {
        return includeTitle ? trackName : "";
    }

    public static String subtitle(String date, String activityType) {
        return date + " · " + activityType;
    }
}

package com.waykeep.app.share;

/**
 * Decides what a share card calls an activity.
 *
 * <p>Activity names are private log labels: they often contain people, places or routines.
 * The public default shows only the activity type, with the date in the subtitle. A name is
 * printed only when the user explicitly opts in.</p>
 */
public final class ShareTitlePolicy {

    public static final boolean DEFAULT_INCLUDE_TITLE = false;

    private ShareTitlePolicy() {
    }

    public static String title(String trackName, String activityType, boolean includeTitle) {
        return includeTitle ? trackName : activityType;
    }

    public static String subtitle(String date, String activityType, boolean includeTitle) {
        return includeTitle ? date + " · " + activityType : date;
    }
}

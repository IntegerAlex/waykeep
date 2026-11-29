package com.waykeep.app.share;

/**
 * Share card header: no private activity name, only the date and its activity type.
 * The activity type stays on the same line as the date, as it was before share cards existed.
 */
public final class ShareHeader {

    public static final String CARD_TITLE = "";

    private ShareHeader() {
    }

    public static String subtitle(String date, String activityType) {
        return date + " · " + activityType;
    }
}

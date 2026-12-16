package com.waykeep.app.share;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Share card header.
 *
 * <p>The optional title is the user's private activity name. The timestamp stays short on
 * purpose - the full localized date was long enough to be truncated on the card.</p>
 */
public final class ShareHeader {

    public static final boolean DEFAULT_INCLUDE_TITLE = false;

    private ShareHeader() {
    }

    public static String title(String trackName, boolean includeTitle) {
        return includeTitle ? trackName : "";
    }

    /** Short, readable stamp: "16 Dec 2026 · 7:23 AM". */
    public static String timestamp(OffsetDateTime time) {
        return time.format(DateTimeFormatter.ofPattern("d MMM yyyy · h:mm a", Locale.getDefault()));
    }
}

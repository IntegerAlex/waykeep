package com.waykeep.app.share;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Public cards never print the private activity name; the activity type stays beside the date. */
public class ShareHeaderTest {

    @Test
    public void cardHasNoPrivateTitle() {
        assertEquals("", ShareHeader.CARD_TITLE);
    }

    @Test
    public void activityTypeStaysBesideTheDate() {
        assertEquals("Sunday 29 November, 2026 at 10:23 am +05:30 · street running",
                ShareHeader.subtitle("Sunday 29 November, 2026 at 10:23 am +05:30", "street running"));
    }
}

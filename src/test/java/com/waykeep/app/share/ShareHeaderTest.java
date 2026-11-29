package com.waykeep.app.share;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

/** The toggle controls the private name text only; the date line never changes. */
public class ShareHeaderTest {

    @Test
    public void titleIsOffByDefault() {
        assertFalse(ShareHeader.DEFAULT_INCLUDE_TITLE);
    }

    @Test
    public void titleIsEmptyWhenTheToggleIsOff() {
        assertEquals("", ShareHeader.title("Hospital loop", false));
    }

    @Test
    public void titleIsTheActivityNameWhenTheToggleIsOn() {
        assertEquals("Hospital loop", ShareHeader.title("Hospital loop", true));
    }

    @Test
    public void activityTypeStaysBesideTheDateRegardlessOfTheToggle() {
        String expected = "Sunday 29 November, 2026 at 10:23 am +05:30 · street running";
        assertEquals(expected, ShareHeader.subtitle("Sunday 29 November, 2026 at 10:23 am +05:30", "street running"));
    }
}

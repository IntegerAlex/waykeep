package com.waykeep.app.share;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;

import org.junit.Test;

/** The toggle controls the private name text only; the timestamp never changes. */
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
    public void timestampIsShortDateAndClockTime() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);
            OffsetDateTime time = OffsetDateTime.of(2026, 12, 16, 7, 23, 0, 0, ZoneOffset.ofHours(5));
            assertEquals("16 Dec 2026 · 7:23 AM", ShareHeader.timestamp(time));
        } finally {
            Locale.setDefault(saved);
        }
    }
}

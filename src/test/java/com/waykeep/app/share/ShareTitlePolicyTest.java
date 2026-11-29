package com.waykeep.app.share;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

/** Activity names can contain people, places and routines; the share default must be safe. */
public class ShareTitlePolicyTest {

    @Test
    public void titleIsOffByDefault() {
        assertFalse(ShareTitlePolicy.DEFAULT_INCLUDE_TITLE);
    }

    @Test
    public void defaultTitleIsOnlyTheActivityType() {
        assertEquals("Street running", ShareTitlePolicy.title("Hospital loop", "Street running", false));
    }

    @Test
    public void optedInTitleUsesTheActivityName() {
        assertEquals("First sub-20 5K", ShareTitlePolicy.title("First sub-20 5K", "Street running", true));
    }

    @Test
    public void subtitleKeepsTheDateWithoutDuplicatingTheActivityType() {
        assertEquals("28 Nov 06:30", ShareTitlePolicy.subtitle("28 Nov 06:30", "Street running", false));
        assertEquals("28 Nov 06:30 · Street running",
                ShareTitlePolicy.subtitle("28 Nov 06:30", "Street running", true));
    }
}

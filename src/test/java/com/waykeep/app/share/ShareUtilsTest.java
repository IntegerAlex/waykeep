package com.waykeep.app.share;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ShareUtilsTest {

    @Test
    public void plainNameIsKept() {
        assertEquals("2026-12-09T07-14_street-running.gpx",
                ShareUtils.sanitizeFileName("2026-12-09T07-14_street-running.gpx"));
    }

    @Test
    public void pathSeparatorsBecomeUnderscores() {
        assertEquals("a_b.gpx", ShareUtils.sanitizeFileName("a/b.gpx"));
        assertEquals("a_b.gpx", ShareUtils.sanitizeFileName("a\\b.gpx"));
    }

    @Test
    public void leadingDotsAreStripped() {
        String cleaned = ShareUtils.sanitizeFileName("../../&1=1.gpx");
        assertEquals("_.._&1=1.gpx", cleaned);
        assertTrue(!cleaned.contains("/"));
    }

    @Test
    public void controlCharactersAreReplaced() {
        assertEquals("a_b.gpx", ShareUtils.sanitizeFileName("a\nb.gpx"));
    }

    @Test
    public void emptyNameFallsBack() {
        assertEquals("track", ShareUtils.sanitizeFileName(""));
        assertEquals("track", ShareUtils.sanitizeFileName("   "));
        assertEquals("track", ShareUtils.sanitizeFileName("..."));
    }
}

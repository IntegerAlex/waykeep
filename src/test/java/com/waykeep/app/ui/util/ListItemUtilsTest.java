package com.waykeep.app.ui.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.junit.Test;

/**
 * The home row folds date, activity and marker count into one context line.
 * Pure string assembly, so it runs on the JVM without a device.
 */
public class ListItemUtilsTest {

    @Test
    public void buildContextLine_allParts() {
        assertEquals("Today 07:13 · Road cycling · 3 markers",
                ListItemUtils.buildContextLine("Today 07:13", "Road cycling", "3 markers"));
    }

    @Test
    public void buildContextLine_noMarkers() {
        assertEquals("Today 07:13 · Road cycling",
                ListItemUtils.buildContextLine("Today 07:13", "Road cycling", null));
    }

    @Test
    public void buildContextLine_dateOnly() {
        assertEquals("Today 07:13",
                ListItemUtils.buildContextLine("Today 07:13", "", null));
    }

    @Test
    public void buildContextLine_markersWithoutActivity() {
        assertEquals("Today 07:13 · 3 markers",
                ListItemUtils.buildContextLine("Today 07:13", null, "3 markers"));
    }

    @Test
    public void clockText_hidesTheOffsetForTheCurrentZone() {
        String text = ListItemUtils.getClockText(Instant.now(), OffsetDateTime.now().getOffset());
        assertTrue(text, text.matches("\\d{2}:\\d{2}"));
    }

    @Test
    public void clockText_showsAForeignOffsetAsATime() {
        ZoneOffset foreign = OffsetDateTime.now().getOffset().equals(ZoneOffset.ofHoursMinutes(5, 30))
                ? ZoneOffset.ofHours(9) : ZoneOffset.ofHoursMinutes(5, 30);
        String text = ListItemUtils.getClockText(Instant.now(), foreign);
        assertTrue(text, text.endsWith(foreign.getId()));
    }
}

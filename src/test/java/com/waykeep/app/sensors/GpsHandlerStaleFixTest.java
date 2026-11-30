package com.waykeep.app.sensors;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.Duration;

import org.junit.Test;

/**
 * After location has been off for hours the chip can hand back a cached fix. Assigning it the
 * current recording time turns the jump to the next fix into fake distance.
 */
public class GpsHandlerStaleFixTest {

    private static final long NOW = 1_000_000_000_000L;

    @Test
    public void aFixFromFiveSecondsAgoIsUsable() {
        assertFalse(GpsHandler.isStaleFix(NOW - Duration.ofSeconds(5).toNanos(), NOW));
    }

    @Test
    public void aFixFromElevenSecondsAgoIsRejected() {
        assertTrue(GpsHandler.isStaleFix(NOW - Duration.ofSeconds(11).toNanos(), NOW));
    }

    @Test
    public void aFixFromTwelveHoursAgoIsRejected() {
        assertTrue(GpsHandler.isStaleFix(NOW - Duration.ofHours(12).toNanos(), NOW));
    }

    @Test
    public void aFixFromTheFutureIsRejected() {
        assertTrue(GpsHandler.isStaleFix(NOW + Duration.ofSeconds(1).toNanos(), NOW));
    }

    @Test
    public void aFixWithoutAnElapsedRealtimeIsNotRejected() {
        assertFalse(GpsHandler.isStaleFix(0, NOW));
    }
}

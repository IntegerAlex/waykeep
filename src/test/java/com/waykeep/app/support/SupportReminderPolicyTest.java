package com.waykeep.app.support;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.TimeUnit;

/**
 * The optional support reminder must follow the user's recordings, not a timer:
 * no nagging on launch, no repeat before 30 days, and no reminder after a long pause.
 */
public class SupportReminderPolicyTest {

    private static final long DAY = TimeUnit.DAYS.toMillis(1);
    private static final long NOW = 1_800_000_000_000L;
    private static final long ANCHOR = NOW - 31 * DAY;
    private static final long NEW_TRACK = NOW - DAY;

    @Test
    public void noSavedTracksMeansNoReminder() {
        assertFalse(SupportReminderPolicy.shouldShow(NOW, 0, ANCHOR, true, false));
    }

    @Test
    public void noReminderUntilTheAnchorIsInitialized() {
        assertFalse(SupportReminderPolicy.shouldShow(NOW, NEW_TRACK, 0, true, false));
    }

    @Test
    public void disabledReminderMeansNoReminder() {
        assertFalse(SupportReminderPolicy.shouldShow(NOW, NEW_TRACK, ANCHOR, false, false));
    }

    @Test
    public void recordingMeansNoReminder() {
        assertFalse(SupportReminderPolicy.shouldShow(NOW, NEW_TRACK, ANCHOR, true, true));
    }

    @Test
    public void noReminderBeforeThirtyDays() {
        long anchor = NOW - 29 * DAY;
        assertFalse(SupportReminderPolicy.shouldShow(NOW, NEW_TRACK, anchor, true, false));
    }

    @Test
    public void showsOnTheThirtiethDayWithANewRecording() {
        assertTrue(SupportReminderPolicy.shouldShow(NOW, NEW_TRACK, ANCHOR, true, false));
    }

    @Test
    public void noReminderAfterThirtyDaysWithoutANewRecording() {
        long oldTrack = ANCHOR - DAY;
        assertFalse(SupportReminderPolicy.shouldShow(NOW, oldTrack, ANCHOR, true, false));
    }

    @Test
    public void aTrackStartedAfterTheAnchorIsANewRecording() {
        long anchor = NOW - 31 * DAY;
        long track = anchor + 1;
        assertTrue(SupportReminderPolicy.shouldShow(NOW, track, anchor, true, false));
    }

    @Test
    public void normalizeAnchorLeavesAReasonableAnchorAlone() {
        assertEquals(ANCHOR, SupportReminderPolicy.normalizeAnchor(NOW, ANCHOR));
    }

    @Test
    public void normalizeAnchorRepairsAClockJumpIntoTheFuture() {
        long future = NOW + 10 * DAY;
        assertEquals(NOW, SupportReminderPolicy.normalizeAnchor(NOW, future));
    }

    @Test
    public void normalizeAnchorKeepsTheNeverShownSentinel() {
        assertEquals(0, SupportReminderPolicy.normalizeAnchor(NOW, 0));
    }
}

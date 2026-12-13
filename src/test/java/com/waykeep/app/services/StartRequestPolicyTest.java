package com.waykeep.app.services;

import static com.waykeep.app.services.StartRequestPolicy.Phase.COUNTDOWN;
import static com.waykeep.app.services.StartRequestPolicy.Phase.IDLE;
import static com.waykeep.app.services.StartRequestPolicy.Phase.WAITING_FOR_FIX;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.waykeep.app.services.StartRequestPolicy.Decision;

/**
 * Start must always react to a tap, but recording may only begin on a usable fix
 * (cold-start corruption guard, see StartButtonPolicy).
 */
public class StartRequestPolicyTest {

    @Test
    public void tapWhenReadyStartsImmediately() {
        assertEquals(Decision.START_NOW, StartRequestPolicy.onStartTap(IDLE, true, true, true));
    }

    @Test
    public void tapWhileAcquiringArmsWaiting() {
        assertEquals(Decision.WAIT, StartRequestPolicy.onStartTap(IDLE, false, true, true));
    }

    @Test
    public void tapWhenGpsOffStartsAcquisition() {
        assertEquals(Decision.WAIT, StartRequestPolicy.onStartTap(IDLE, false, true, false));
    }

    @Test
    public void tapWhenLocationOffOpensSettings() {
        assertEquals(Decision.OPEN_LOCATION_SETTINGS,
                StartRequestPolicy.onStartTap(IDLE, false, false, false));
    }

    @Test
    public void tapWhileWaitingOrCountingCancels() {
        assertEquals(Decision.CANCEL, StartRequestPolicy.onStartTap(WAITING_FOR_FIX, false, true, true));
        assertEquals(Decision.CANCEL, StartRequestPolicy.onStartTap(COUNTDOWN, true, true, true));
    }

    @Test
    public void fixStartsCountdownAndLossAbortsIt() {
        assertEquals(COUNTDOWN, StartRequestPolicy.onFixChanged(WAITING_FOR_FIX, true));
        assertEquals(WAITING_FOR_FIX, StartRequestPolicy.onFixChanged(COUNTDOWN, false));
        assertEquals(IDLE, StartRequestPolicy.onFixChanged(IDLE, true));
    }

    @Test
    public void countdownIsThreeSeconds() {
        assertEquals(3, StartRequestPolicy.countdownSeconds());
    }

    @Test
    public void aStartNeedsAFreshAcceptedFix() {
        long now = 1_000_000_000_000L;
        java.time.Duration maxAge = java.time.Duration.ofSeconds(5);

        assertTrue(StartRequestPolicy.isFixFresh(
                com.waykeep.app.sensors.GpsStatusValue.GPS_SIGNAL_FIX, now - 1_000_000_000L, now, maxAge));
        assertFalse("stale fix", StartRequestPolicy.isFixFresh(
                com.waykeep.app.sensors.GpsStatusValue.GPS_SIGNAL_FIX, now - 6_000_000_000L, now, maxAge));
        assertFalse("no fix yet", StartRequestPolicy.isFixFresh(
                com.waykeep.app.sensors.GpsStatusValue.GPS_SIGNAL_FIX, 0, now, maxAge));
        assertFalse("bad signal", StartRequestPolicy.isFixFresh(
                com.waykeep.app.sensors.GpsStatusValue.GPS_SIGNAL_BAD, now - 1_000_000_000L, now, maxAge));
        assertFalse("future fix", StartRequestPolicy.isFixFresh(
                com.waykeep.app.sensors.GpsStatusValue.GPS_SIGNAL_FIX, now + 1_000_000_000L, now, maxAge));
    }

    @Test
    public void maxFixAgeFollowsTheSamplingInterval() {
        assertEquals(java.time.Duration.ofSeconds(5),
                StartRequestPolicy.maxFixAge(java.time.Duration.ZERO));
        assertEquals(java.time.Duration.ofSeconds(15),
                StartRequestPolicy.maxFixAge(java.time.Duration.ofSeconds(10)));
    }

    @Test
    public void autoAcquireWaitsForTheRecordingStatus() {
        // After rotation/process death the default status is "not recording" until the
        // service delivers the real one; acquiring then would start behind a recording.
        assertFalse(StartRequestPolicy.shouldAutoAcquire(
                false, false, false, false, true, true, false));
        assertTrue(StartRequestPolicy.shouldAutoAcquire(
                true, false, false, false, true, true, false));
    }

    @Test
    public void leavingHomeStopsTheWarmupOnlyWhenIdle() {
        // Idle and status known: the background session must not outlive Home.
        assertTrue(StartRequestPolicy.shouldStopWarmupOnHomeHidden(
                true, false, false, false, false));
        // A recording, paused or running, owns the session.
        assertFalse(StartRequestPolicy.shouldStopWarmupOnHomeHidden(
                true, true, false, false, false));
        assertFalse(StartRequestPolicy.shouldStopWarmupOnHomeHidden(
                true, false, true, false, false));
        // A start already in flight may be creating a track right now.
        assertFalse(StartRequestPolicy.shouldStopWarmupOnHomeHidden(
                true, false, false, true, false));
        // Rotation is not leaving the app.
        assertFalse(StartRequestPolicy.shouldStopWarmupOnHomeHidden(
                true, false, false, false, true));
        // Unknown status: could be a recording that has not reported yet.
        assertFalse(StartRequestPolicy.shouldStopWarmupOnHomeHidden(
                false, false, false, false, false));
    }

    @Test
    public void autoAcquireNeverRunsWhileRecordingOrAfterUserOptOut() {
        assertFalse(StartRequestPolicy.shouldAutoAcquire(
                true, true, false, false, true, true, false));
        assertFalse(StartRequestPolicy.shouldAutoAcquire(
                true, true, true, false, true, true, false));
        assertFalse(StartRequestPolicy.shouldAutoAcquire(
                true, false, false, true, true, true, false));
        assertFalse(StartRequestPolicy.shouldAutoAcquire(
                true, false, false, false, false, true, false));
        assertFalse(StartRequestPolicy.shouldAutoAcquire(
                true, false, false, false, true, false, false));
        assertFalse(StartRequestPolicy.shouldAutoAcquire(
                true, false, false, false, true, true, true));
    }
}

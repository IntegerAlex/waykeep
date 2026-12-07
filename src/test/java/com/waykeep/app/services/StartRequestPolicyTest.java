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
    public void autoAcquireWaitsForTheRecordingStatus() {
        // After rotation/process death the default status is "not recording" until the
        // service delivers the real one; acquiring then would start behind a recording.
        assertFalse(StartRequestPolicy.shouldAutoAcquire(
                false, false, false, false, true, true, false));
        assertTrue(StartRequestPolicy.shouldAutoAcquire(
                true, false, false, false, true, true, false));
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

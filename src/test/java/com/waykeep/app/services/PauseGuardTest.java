package com.waykeep.app.services;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** A pocket or fingerprint-sensor tap must not silently cut a recording into pieces. */
public class PauseGuardTest {

    @Test
    public void confirmsManualPauseWhenGuardIsEnabled() {
        assertTrue(PauseGuard.requiresConfirmation(false, true));
    }

    @Test
    public void neverConfirmsResume() {
        assertFalse(PauseGuard.requiresConfirmation(true, true));
        assertFalse(PauseGuard.requiresConfirmation(true, false));
    }

    @Test
    public void respectsOptOut() {
        assertFalse(PauseGuard.requiresConfirmation(false, false));
    }
}

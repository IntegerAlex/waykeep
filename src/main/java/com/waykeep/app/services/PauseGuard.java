package com.waykeep.app.services;

/**
 * Decides whether a manual pause needs a deliberate confirmation.
 *
 * <p>Resume is always immediate: users who stopped to check a map want one tap to continue.
 * Only the pause path is guarded, because an accidental pause there splits the recorded
 * activity and is the most common data-loss complaint about recording screens.</p>
 */
public final class PauseGuard {

    private PauseGuard() {
    }

    public static boolean requiresConfirmation(boolean paused, boolean confirmationEnabled) {
        return !paused && confirmationEnabled;
    }
}

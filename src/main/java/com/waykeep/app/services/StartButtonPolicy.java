package com.waykeep.app.services;

import com.waykeep.app.sensors.GpsStatusValue;

/**
 * Decides how the main Start control should look and behave.
 *
 * <p>Starting on an unsettled GPS is the root of the cold-start distance corruption: a coarse
 * fix becomes the first point and the jump to the first real fix is counted as movement. The
 * button is therefore grey while acquiring; GPS-off is a separate, red state.</p>
 */
public final class StartButtonPolicy {

    public enum State {
        READY, WAITING_FOR_GPS, GPS_OFF, RECORDING, PAUSED
    }

    private StartButtonPolicy() {
    }

    public static State forState(boolean recording, boolean paused, GpsStatusValue gps) {
        if (recording) {
            return paused ? State.PAUSED : State.RECORDING;
        }
        if (gps == GpsStatusValue.GPS_NONE || gps == GpsStatusValue.GPS_DISABLED) {
            return State.GPS_OFF;
        }
        if (gps.hasGoodSignal()) {
            return State.READY;
        }
        return State.WAITING_FOR_GPS;
    }
}

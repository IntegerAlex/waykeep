package com.waykeep.app.services;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.waykeep.app.sensors.GpsStatusValue;

/** A run must not start on an unsettled GPS: that is how a coarse fix becomes fake distance. */
public class StartButtonPolicyTest {

    @Test
    public void onlyAFixedSignalAllowsAStart() {
        assertEquals(StartButtonPolicy.State.READY,
                StartButtonPolicy.forState(false, false, GpsStatusValue.GPS_SIGNAL_FIX));
        assertEquals(StartButtonPolicy.State.WAITING_FOR_GPS,
                StartButtonPolicy.forState(false, false, GpsStatusValue.GPS_ENABLED));
        assertEquals(StartButtonPolicy.State.WAITING_FOR_GPS,
                StartButtonPolicy.forState(false, false, GpsStatusValue.GPS_SIGNAL_BAD));
        assertEquals(StartButtonPolicy.State.WAITING_FOR_GPS,
                StartButtonPolicy.forState(false, false, GpsStatusValue.GPS_SIGNAL_LOST));
    }

    @Test
    public void gpsOffIsDistinctFromStillAcquiring() {
        assertEquals(StartButtonPolicy.State.GPS_OFF,
                StartButtonPolicy.forState(false, false, GpsStatusValue.GPS_NONE));
        assertEquals(StartButtonPolicy.State.GPS_OFF,
                StartButtonPolicy.forState(false, false, GpsStatusValue.GPS_DISABLED));
    }

    @Test
    public void anActiveOrPausedRecordingAlwaysKeepsItsControl() {
        assertEquals(StartButtonPolicy.State.RECORDING,
                StartButtonPolicy.forState(true, false, GpsStatusValue.GPS_SIGNAL_LOST));
        assertEquals(StartButtonPolicy.State.PAUSED,
                StartButtonPolicy.forState(true, true, GpsStatusValue.GPS_ENABLED));
    }
}

package com.waykeep.app.services;

import androidx.annotation.Nullable;

import com.waykeep.app.data.models.Track;

/** Outcome of a request to create a new track. */
public record StartTrackResult(@Nullable Track.Id trackId, State state) {

    public enum State { STARTED, ALREADY_RECORDING, WAITING_FOR_GPS }

    public static StartTrackResult started(Track.Id trackId) {
        return new StartTrackResult(trackId, State.STARTED);
    }

    public static StartTrackResult alreadyRecording() {
        return new StartTrackResult(null, State.ALREADY_RECORDING);
    }

    public static StartTrackResult waitingForGps() {
        return new StartTrackResult(null, State.WAITING_FOR_GPS);
    }

    public boolean isStarted() {
        return state == State.STARTED;
    }
}

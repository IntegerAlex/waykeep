package com.waykeep.app.services;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteException;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import android.util.Pair;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import java.time.Duration;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.waykeep.app.R;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.models.ActivityType;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.Position;
import com.waykeep.app.data.models.Speed;
import com.waykeep.app.data.models.Statistics;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.data.models.TrackBuilder;
import com.waykeep.app.data.models.TrackPoint;
import com.waykeep.app.data.statistics.TrackStatisticsUpdater;
import com.waykeep.app.diagnostics.RecordingDiagnosticEvents;
import com.waykeep.app.diagnostics.RecordingDiagnostics;
import com.waykeep.app.sensors.sensorData.SensorDataSet;
import com.waykeep.app.services.handlers.AltitudeCorrectionManager;
import com.waykeep.app.services.handlers.TrackPointCreator;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.util.TrackNameUtils;

public class TrackRecordingManager implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final String TAG = TrackRecordingManager.class.getSimpleName();

    private static final AltitudeCorrectionManager ALTITUDE_CORRECTION_MANAGER = new AltitudeCorrectionManager();

    // #2338: a GPS outage longer than this starts a new segment instead of drawing a straight line across it.
    private static final Duration GPS_LOSS_SEGMENT_BREAK = Duration.ofSeconds(60);

    // A coordinate step may outrun the chip's own speed reading by a small margin, never by
    // more than this. The margin covers sampling jitter at a fix accuracy of a few metres.
    private static final double HOP_SPEED_ALLOWANCE_MPS = 5.0;
    // When the chip reports no speed, allow up to a fast ride before calling a hop impossible.
    private static final double NO_SPEED_HOP_MAX_MPS = 15.0;

    private final Runnable ON_IDLE = this::onIdle;

    private final ContentProviderUtils contentProviderUtils;
    private final Context context;
    private final IdleObserver idleObserver;

    private final Handler handler;

    private final TrackPointCreator trackPointCreator;
    private final RecordingDiagnostics diagnostics;

    private Distance recordingDistanceInterval;
    private Distance maxRecordingDistance;
    private Duration idleDuration;

    private Track.Id trackId;
    private UUID trackUuid;
    private String activityTypeLocalized;
    private TrackStatisticsUpdater trackStatisticsUpdater;

    private TrackPoint lastTrackPoint;
    private TrackPoint lastTrackPointUIWithSpeed;
    private TrackPoint lastTrackPointUIWithAltitude;

    private TrackPoint lastStoredTrackPoint;
    private TrackPoint lastStoredTrackPointWithLocation;

    TrackRecordingManager(Context context, TrackPointCreator trackPointCreator, IdleObserver idleObserver,
                          Handler handler, RecordingDiagnostics diagnostics) {
        this.context = context;
        this.idleObserver = idleObserver;
        this.trackPointCreator = trackPointCreator;
        this.handler = handler;
        this.diagnostics = diagnostics;
        contentProviderUtils = new ContentProviderUtils(context);
    }

    synchronized Track.Id startNewTrack() {
        TrackPoint segmentStartTrackPoint = trackPointCreator.createSegmentStartManual();

        ZoneOffset zoneOffset = ZoneOffset.systemDefault().getRules().getOffset(segmentStartTrackPoint.getTime());
        trackStatisticsUpdater = new TrackStatisticsUpdater(segmentStartTrackPoint);

        Statistics initialStatistics = trackStatisticsUpdater.getTrackStatistics();
        activityTypeLocalized = PreferencesUtils.getDefaultActivityTypeLocalized();
        UUID sessionId = UUID.randomUUID();
        trackUuid = sessionId;
        UUID recoveryUuid = UUID.randomUUID();
        diagnostics.beginSession(new RecordingDiagnostics.SessionMetadata(
                1, sessionId, recoveryUuid, trackUuid, null, activityTypeLocalized,
                initialStatistics.startTime(), SystemClock.elapsedRealtimeNanos()));

        try {
            trackId = contentProviderUtils.insertTrack(
                    new Track(
                            null,
                            trackUuid,
                            "",
                            "",
                            activityTypeLocalized,
                            ActivityType.findByLocalizedString(context, activityTypeLocalized),
                            zoneOffset,
                            initialStatistics
                    )
            );
            diagnostics.event("track_created", Map.of("track_id", trackId.id(), "track_uuid", trackUuid.toString()));

            //TODO Move this into ContentProviderUtils?
            // Generating the name requires already the track.id (generated by the database).
            TrackBuilder track = new TrackBuilder(contentProviderUtils.getTrack(trackId));
            track.setName(TrackNameUtils.getTrackName(context, trackId, initialStatistics.startTime().atOffset(zoneOffset)));
            contentProviderUtils.updateTrack(track.getTrack());
            diagnostics.event("track_metadata_write", Map.of("success", true, "track_id", trackId.id()));
        } catch (RuntimeException e) {
            diagnostics.event("track_creation_failed", Map.of(
                    "error_class", e.getClass().getSimpleName(),
                    "track_uuid", trackUuid.toString()));
            diagnostics.finish("track_creation_failed");
            throw e;
        }

        onNewTrackPoint(segmentStartTrackPoint);

        return trackId;
    }

    /**
     * A coordinate jump that cannot have been covered in the elapsed time is a bad fix. This is
     * the last line of defence for distance integrity: a bogus fix must become a segment break
     * instead of inflating the activity.
     */
    @VisibleForTesting
    static boolean isImplausibleHop(@NonNull Distance distance, @NonNull Duration elapsed,
                                    @Nullable Speed reportedSpeed) {
        if (distance.toM() <= 0) {
            return false;
        }
        if (elapsed.isZero() || elapsed.isNegative()) {
            return true;
        }
        double impliedSpeedMps = distance.toM() * 1000.0 / elapsed.toMillis();
        double maxMps = reportedSpeed == null
                ? NO_SPEED_HOP_MAX_MPS
                : reportedSpeed.toMPS() + HOP_SPEED_ALLOWANCE_MPS;
        return impliedSpeedMps > maxMps;
    }

    /**
     * A stationary receiver still reports positions, but their speed is below the chip's own
     * uncertainty (see {@link Position#of(Location, Instant)}), so the position steps are noise.
     * Storing them turns drift into distance. IDLE and segment points are excluded: they carry
     * sensor data and boundaries, not movement.
     */
    @VisibleForTesting
    static boolean isStationary(@NonNull TrackPoint trackPoint) {
        return trackPoint.type() == TrackPoint.Type.TRACKPOINT
                && trackPoint.position().hasLocation()
                && trackPoint.position().hasSpeed()
                && trackPoint.position().speed().isZero();
    }

    /**
     * @return if the recording could be started.
     */
    synchronized boolean resumeExistingTrack(@NonNull Track.Id resumeTrackId, boolean serviceRestart, boolean continueSession) {
        trackId = resumeTrackId;
        Track track = contentProviderUtils.getTrack(trackId);
        if (track == null) {
            Log.e(TAG, "Ignore resumeTrack. Track " + trackId.id() + " does not exists.");
            return false;
        }

        trackStatisticsUpdater = new TrackStatisticsUpdater(track.statistics());
        trackUuid = track.uuid();
        activityTypeLocalized = track.activityTypeLocalized();
        if (!continueSession) {
            RecordingDiagnostics.SessionMetadata metadata = new RecordingDiagnostics.SessionMetadata(
                    1, UUID.randomUUID(), UUID.randomUUID(), trackUuid, trackId, activityTypeLocalized,
                    track.statistics().startTime(), SystemClock.elapsedRealtimeNanos());
            if (serviceRestart) diagnostics.resumeSession(metadata);
            else diagnostics.beginSession(metadata);
        }
        onNewTrackPoint(trackPointCreator.createSegmentStartManual());

        reset();

        return true;
    }

    synchronized void endCurrentTrack() {
        handler.removeCallbacks(ON_IDLE);
        TrackPoint segmentEnd = trackPointCreator.createSegmentEnd();
        insertTrackPoint(segmentEnd, true);

        trackId = null;
        trackUuid = null;
        activityTypeLocalized = null;
        trackStatisticsUpdater = null;

        reset();
    }

    /**
     * Ends a track that was paused (segment end was already inserted on pause).
     * Clears state without inserting a second segment end.
     */
    synchronized void endCurrentTrackAfterPause() {
        handler.removeCallbacks(ON_IDLE);
        trackId = null;
        trackUuid = null;
        activityTypeLocalized = null;
        trackStatisticsUpdater = null;

        reset();
    }

    /**
     * Pauses the current track: the segment is closed with SEGMENT_END_MANUAL so
     * statistics stop growing, but the sensors keep running (GPS stays hot for
     * an instant resume).
     */
    synchronized void pauseCurrentTrack() {
        handler.removeCallbacks(ON_IDLE);
        TrackPoint segmentEnd = trackPointCreator.createSegmentEnd();
        insertTrackPoint(segmentEnd, true);

        reset();
    }

    /**
     * Closes the current lap and starts the next one without pausing or stopping
     * the sensors. The end and start share one instant and position, so the lap
     * boundary is a single point on the map. The start carries no cumulative
     * sensor data: the next lap starts at zero distance.
     *
     * @return whether a lap boundary was stored.
     */
    synchronized boolean recordLap() {
        if (trackId == null) {
            return false;
        }

        TrackPoint segmentEnd = withLapLocation(trackPointCreator.createSegmentEnd(), lastStoredTrackPointWithLocation);
        insertTrackPoint(segmentEnd, true);

        TrackPoint segmentStart = createLapStart(segmentEnd, lastStoredTrackPointWithLocation);
        insertTrackPoint(segmentStart, false);
        return true;
    }

    @VisibleForTesting
    static TrackPoint createLapStart(@NonNull TrackPoint segmentEnd, @Nullable TrackPoint lastStoredTrackPointWithLocation) {
        return TrackPoint.createSegmentStartManualWithTime(segmentEnd.getTime(),
                withLapLocation(segmentEnd, lastStoredTrackPointWithLocation).position());
    }

    /**
     * A boundary without a fresh fix still belongs where the last stored point is, so
     * both ends of a lap share one location instead of one of them losing the trace.
     */
    @VisibleForTesting
    static TrackPoint withLapLocation(@NonNull TrackPoint trackPoint, @Nullable TrackPoint lastStoredTrackPointWithLocation) {
        Position position = trackPoint.position();
        if (!position.hasLocation()
                && lastStoredTrackPointWithLocation != null
                && lastStoredTrackPointWithLocation.position().hasLocation()) {
            return trackPoint.with(position.withCoordinates(lastStoredTrackPointWithLocation.position()));
        }
        return trackPoint;
    }

    RecordingData getDataForUI() {
        if (trackId == null) {
            throw new RuntimeException("Requesting data if not recording should not be done.");
        }

        Pair<TrackPoint, SensorDataSet> current = trackPointCreator.createCurrentTrackPoint(lastTrackPointUIWithSpeed, lastTrackPointUIWithAltitude, lastStoredTrackPointWithLocation);
        TrackPoint trackPoint = current.first;
        TrackStatisticsUpdater tmpTrackStatisticsUpdater = new TrackStatisticsUpdater(trackStatisticsUpdater, trackPoint);

        TrackPoint TrackPointWithEGM2008 = ALTITUDE_CORRECTION_MANAGER.correctAltitude(context, trackPoint);

        Track track = contentProviderUtils.getTrack(trackId); //Get copy TODO: Avoid re-loading data from DB
        if (track == null) {
            throw new RuntimeException("Data could not be loaded for TrackId " + trackId);
        }

        TrackBuilder trackBuilder = new TrackBuilder(track);
        trackBuilder.setStatistics(tmpTrackStatisticsUpdater.getTrackStatistics());

        return new RecordingData(trackBuilder.getTrack(), TrackPointWithEGM2008, current.second, tmpTrackStatisticsUpdater.getCurrentSegment());
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PACKAGE_PRIVATE)
    public synchronized void onIdle() {
        Log.d(TAG, "Becoming idle");
        onNewTrackPoint(trackPointCreator.createIdle());

        idleObserver.onIdle();
    }

    /**
     * @return TrackPoint was stored?
     */
    synchronized boolean onNewTrackPoint(@NonNull TrackPoint trackPoint) {
        logTrackpoint("trackpoint_candidate", trackPoint, null);
        if (trackPoint.position().hasSpeed()) {
            lastTrackPointUIWithSpeed = trackPoint;
        }
        if (trackPoint.position().hasAltitude()) {
            lastTrackPointUIWithAltitude = trackPoint;
        }

        if (trackPoint.type() == TrackPoint.Type.IDLE) {
            logTrackpoint("trackpoint_decision", trackPoint, "idle_store");
            insertTrackPoint(trackPoint, true);
            handler.removeCallbacks(ON_IDLE);
            return true;
        }
        //Storing trackPoint

        // Always insert the first segment location
        if (lastStoredTrackPoint == null) {
            logTrackpoint("trackpoint_decision", trackPoint, "first_point_store");
            insertTrackPoint(trackPoint, true);
            return true;
        }

        if (trackPoint.position().hasLocation() && lastStoredTrackPointWithLocation == null) {
            logTrackpoint("trackpoint_decision", trackPoint, "first_location_store");
            insertTrackPoint(trackPoint, true);

            scheduleNewIdleTimeout();
            return true;
        }

        if (isStationary(trackPoint)) {
            logTrackpoint("trackpoint_decision", trackPoint, "stationary_skip");
            return false;
        }

        if (!trackPoint.position().hasLocation() && trackPoint.sensorDistance() == null) {
            Duration minStorageInterval = Duration.ofSeconds(10); // TODO Should be configurable.
            boolean shouldStore = lastStoredTrackPoint.getTime().plus(minStorageInterval)
                    .isBefore(trackPoint.getTime());
            if (!shouldStore) {
                logTrackpoint("trackpoint_decision", trackPoint, "no_distance_or_new_sensor_data");
                Log.d(TAG, "Ignoring TrackPoint as it has no distance (and sensor data is not new enough).");
                return false;
            }

            logTrackpoint("trackpoint_decision", trackPoint, "minimum_interval_store");
            insertTrackPoint(trackPoint, true);
            return true;
        }

        Distance distanceToLastStoredTrackPoint;
        if (trackPoint.position().hasLocation() && !lastStoredTrackPoint.position().hasLocation()) {
            distanceToLastStoredTrackPoint = trackPoint.distanceToPreviousFromLocation(lastStoredTrackPointWithLocation);
        } else {
            distanceToLastStoredTrackPoint = trackPoint.distanceToPrevious(lastStoredTrackPoint);
        }

        if (trackPoint.position().hasLocation()
                && lastStoredTrackPointWithLocation != null
                && lastStoredTrackPointWithLocation.position().hasLocation()
                && isImplausibleHop(distanceToLastStoredTrackPoint,
                Duration.between(lastStoredTrackPointWithLocation.getTime(), trackPoint.getTime()),
                trackPoint.position().speed())) {
            trackPoint = trackPoint.with(TrackPoint.Type.SEGMENT_START_AUTOMATIC);
            logTrackpoint("trackpoint_decision", trackPoint, "implausible_speed_segment_start");
            insertTrackPoint(trackPoint, true);

            scheduleNewIdleTimeout();
            return true;
        }

        if (distanceToLastStoredTrackPoint.greaterThan(maxRecordingDistance)) {
            trackPoint = trackPoint.with(TrackPoint.Type.SEGMENT_START_AUTOMATIC);
            logTrackpoint("trackpoint_decision", trackPoint, "maximum_gap_segment_start");
            insertTrackPoint(trackPoint, true);

            scheduleNewIdleTimeout();
            return true;
        }

        // #2338: breaking the segment after a GPS outage avoids a straight line across the gap.
        if (trackPoint.position().hasLocation()
                && lastStoredTrackPointWithLocation != null
                && lastStoredTrackPointWithLocation.position().hasLocation()
                && Duration.between(lastStoredTrackPointWithLocation.getTime(), trackPoint.getTime()).compareTo(GPS_LOSS_SEGMENT_BREAK) > 0) {
            trackPoint = trackPoint.with(TrackPoint.Type.SEGMENT_START_AUTOMATIC);
            logTrackpoint("trackpoint_decision", trackPoint, "gps_loss_segment_start");
            insertTrackPoint(trackPoint, true);

            scheduleNewIdleTimeout();
            return true;
        }

        if (distanceToLastStoredTrackPoint.greaterOrEqualThan(recordingDistanceInterval)) {
            logTrackpoint("trackpoint_decision", trackPoint, "distance_interval_store");
            insertTrackPoint(trackPoint, false);

            scheduleNewIdleTimeout();
            return true;
        }

        Log.d(TAG, "Not recording TrackPoint");
        logTrackpoint("trackpoint_decision", trackPoint, "below_distance_interval");
        lastTrackPoint = trackPoint;

        return false;
    }

    private void scheduleNewIdleTimeout() {
        if (idleDuration.isZero()) {
            Log.d(TAG, "idle functionality is disabled");
            return;
        }
        handler.removeCallbacks(ON_IDLE);
        handler.postDelayed(ON_IDLE, idleDuration.toMillis());
    }

    Statistics getTrackStatistics() {
        return trackStatisticsUpdater == null ? null : trackStatisticsUpdater.getTrackStatistics();
    }

    private void insertTrackPoint(@NonNull TrackPoint trackPoint, boolean storeLastTrackPointIfUseful) {
        if (storeLastTrackPointIfUseful && lastTrackPoint != null) {
            if (lastStoredTrackPoint != null && lastTrackPoint.getTime().equals(lastStoredTrackPoint.getTime())) {
                // Do not insert if inserted already
                Log.w(TAG, "Ignore insertTrackPoint. trackPoint time same as last valid trackId point time.");
            } else {
                insertTrackPointHelper(lastTrackPoint);
                // Remove the sensorDistance from trackPoint that is already going be stored with lastTrackPoint.
                trackPoint = trackPoint.minusCumulativeSensorData(lastTrackPoint);
            }
        }
        lastTrackPoint = null;

        insertTrackPointHelper(trackPoint);
    }

    private void insertTrackPointHelper(@NonNull TrackPoint trackPoint) {
        for (int attempt = 0; attempt < 2; attempt++) {
            Map<String, Object> fields = new LinkedHashMap<>(RecordingDiagnosticEvents.trackPoint(trackPoint));
            fields.put("attempt", attempt + 1);
            if (trackId != null) fields.put("track_id", trackId.id());
            diagnostics.event("database_write_attempt", fields);
            try {
                contentProviderUtils.insertTrackPoint(trackPoint, trackId);
                trackStatisticsUpdater.addTrackPoint(trackPoint);

                contentProviderUtils.updateTrackStatistics(trackId, trackStatisticsUpdater.getTrackStatistics());
                lastStoredTrackPoint = trackPoint;
                if (trackPoint.position().hasLocation()) {
                    lastStoredTrackPointWithLocation = lastStoredTrackPoint;
                }
                diagnostics.event("database_write", RecordingDiagnosticEvents.persistenceResult(true, attempt + 1, null));
                return;
            } catch (SQLiteException e) {
                Log.w(TAG, "SQLiteException while inserting trackpoint (attempt " + (attempt + 1) + ").", e);
                diagnostics.event("database_write_attempt_failed", RecordingDiagnosticEvents.persistenceResult(false, attempt + 1, e.getClass().getSimpleName()));
                if (attempt == 0) {
                    try {
                        Thread.sleep(10);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        diagnostics.event("database_write_failed", RecordingDiagnosticEvents.persistenceResult(false, 2, "SQLiteException"));
        Log.e(TAG, "Failed to insert trackpoint after retry; skipping point to avoid crashing recording.");
    }

    private void logTrackpoint(String event, TrackPoint trackPoint, String decision) {
        Map<String, Object> fields = new LinkedHashMap<>("trackpoint_candidate".equals(event)
                ? RecordingDiagnosticEvents.trackPoint(trackPoint)
                : RecordingDiagnosticEvents.trackPointDecision(trackPoint, decision));
        if (trackId != null) fields.put("track_id", trackId.id());
        diagnostics.event(event, fields);
    }

    private void reset() {
        lastTrackPoint = null;
        lastTrackPointUIWithSpeed = null;
        lastTrackPointUIWithAltitude = null;

        lastStoredTrackPoint = null;
        lastStoredTrackPointWithLocation = null;
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
        if (PreferencesUtils.isKey(R.string.recording_distance_interval_key, key)) {
            recordingDistanceInterval = PreferencesUtils.getRecordingDistanceInterval();
        }
        if (PreferencesUtils.isKey(R.string.max_recording_distance_key, key)) {
            maxRecordingDistance = PreferencesUtils.getMaxRecordingDistance();
        }
        if (PreferencesUtils.isKey(R.string.idle_duration_key, key)) {
            idleDuration = PreferencesUtils.getIdleDurationTimeout();
        }
    }

    public TrackPoint getLastStoredTrackPointWithLocation() {
        return lastStoredTrackPointWithLocation;
    }

    public interface IdleObserver {
        void onIdle();
    }
}

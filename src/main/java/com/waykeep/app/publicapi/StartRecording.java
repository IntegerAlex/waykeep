package com.waykeep.app.publicapi;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;

import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.models.ActivityType;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.data.models.TrackBuilder;
import com.waykeep.app.services.StartTrackResult;
import com.waykeep.app.services.TrackRecordingService;
import com.waykeep.app.settings.PreferencesUtils;

public class StartRecording extends AbstractAPIActivity {

    public static final String EXTRA_TRACK_NAME = "TRACK_NAME";
    public static final String EXTRA_TRACK_ACTIVITY_TYPE_LOCALIZED = "TRACK_CATEGORY"; //TODO Update constant
    public static final String EXTRA_TRACK_ACTIVITY_TYPE_ID = "TRACK_ICON"; //TODO Update constant
    public static final String EXTRA_TRACK_DESCRIPTION = "TRACK_DESCRIPTION";

    /** Set on a canceled result: why no track was created. Only callers using a result receive it. */
    public static final String EXTRA_RESULT_REASON = "RESULT_REASON";
    public static final String RESULT_REASON_NOT_READY = "not_ready";
    public static final String RESULT_REASON_ALREADY_RECORDING = "already_recording";

    public static final String EXTRA_STATS_TARGET_PACKAGE = "STATS_TARGET_PACKAGE";
    public static final String EXTRA_STATS_TARGET_CLASS = "STATS_TARGET_CLASS";

    private static final String TAG = StartRecording.class.getSimpleName();

    protected void execute(TrackRecordingService service) {
        StartTrackResult result = service.startNewTrackWithOutcome();
        if (!result.isStarted()) {
            Intent resultIntent = new Intent().putExtra(EXTRA_RESULT_REASON,
                    result.state() == StartTrackResult.State.WAITING_FOR_GPS
                            ? RESULT_REASON_NOT_READY : RESULT_REASON_ALREADY_RECORDING);
            setResult(RESULT_CANCELED, resultIntent);
            return;
        }

        setResult(RESULT_OK);
        Track.Id trackId = result.trackId();
        Bundle bundle = getIntent().getExtras();
        if (bundle != null) {
            updateTrackMetadata(trackId, bundle);

            if (PreferencesUtils.isPublicAPIDashboardEnabled()) {
                startDashboardAPI(trackId, bundle);
            }
        }
    }

    private void updateTrackMetadata(@NonNull Track.Id trackId, @NonNull Bundle bundle) {
        ContentProviderUtils contentProviderUtils = new ContentProviderUtils(this);
        TrackBuilder track = new TrackBuilder(contentProviderUtils.getTrack(trackId));

        if (bundle.getString(EXTRA_TRACK_NAME) != null)
            track.setName(bundle.getString(EXTRA_TRACK_NAME));

        if (bundle.getString(EXTRA_TRACK_DESCRIPTION) != null)
            track.setDescription(bundle.getString(EXTRA_TRACK_DESCRIPTION));

        if (bundle.getString(EXTRA_TRACK_ACTIVITY_TYPE_ID) != null)
            track.setActivityType(ActivityType.findBy(bundle.getString(EXTRA_TRACK_ACTIVITY_TYPE_ID)));

        if (bundle.getString(EXTRA_TRACK_ACTIVITY_TYPE_LOCALIZED) != null)
            track.setActivityTypeLocalized(bundle.getString(EXTRA_TRACK_ACTIVITY_TYPE_LOCALIZED));

        contentProviderUtils.updateTrack(track.getTrack());
    }

    private void startDashboardAPI(@NonNull Track.Id trackId, @NonNull Bundle bundle) {
        String targetPackage = bundle.getString(EXTRA_STATS_TARGET_PACKAGE, null);
        String targetClass = bundle.getString(EXTRA_STATS_TARGET_CLASS, null);
        if (targetClass != null && targetPackage != null) {
            DataProvider.startDashboard(this, true, targetPackage, targetClass, trackId);
        }
    }

    @Override
    protected boolean isPostExecuteStopService() {
        return false;
    }

    @Override
    protected boolean requiresForeground() {
        return true;
    }
}

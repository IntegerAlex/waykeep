package com.waykeep.app;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.util.Pair;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.ArrayAdapter;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.core.view.OneShotPreDrawListener;

import com.google.android.material.motion.MotionUtils;

import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.models.ActivityType;
import com.waykeep.app.data.models.AltitudeGainLoss;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.data.models.SpeedFormatter;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.data.models.TrackBuilder;
import com.waykeep.app.databinding.TrackStoppedBinding;
import com.waykeep.app.fragments.ChooseActivityTypeDialogFragment;
import com.waykeep.app.io.file.backup.BackupUtils;
import com.waykeep.app.io.file.exporter.ExportUtils;
import com.waykeep.app.io.healthconnect.exporter.HealthConnectUtils;
import com.waykeep.app.services.TrackRecordingServiceConnection;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.ui.aggregatedStatistics.ConfirmDeleteDialogFragment;
import com.waykeep.app.ui.memory.MemoryStripController;
import com.waykeep.app.ui.trackmap.TrackThumbnailLoader;
import com.waykeep.app.ui.util.UiHaptics;
import com.waykeep.app.util.IntentUtils;
import com.waykeep.app.util.StringUtils;

public class TrackStoppedActivity extends AbstractTrackDeleteActivity implements ChooseActivityTypeDialogFragment.ChooseActivityTypeCaller {

    private static final String TAG = TrackStoppedActivity.class.getSimpleName();

    public static final String EXTRA_TRACK_ID = "track_id";

    private TrackStoppedBinding viewBinding;

    private Track.Id trackId;

    private TrackThumbnailLoader heroThumbnailLoader;

    private boolean heroRevealed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        trackId = getIntent().getParcelableExtra(EXTRA_TRACK_ID);
        if (trackId == null) {
            Log.e(TAG, "TrackStoppedActivity needs EXTRA_TRACK_ID.");
            finish();
            return;
        }

        heroThumbnailLoader = new TrackThumbnailLoader(this);

        ContentProviderUtils contentProviderUtils = new ContentProviderUtils(this);
        Track track = contentProviderUtils.getTrack(trackId);
        if (track == null) {
            Log.e(TAG, "Track " + trackId.id() + " not found.");
            finish();
            return;
        }

        viewBinding.trackEditName.setText(track.name());

        viewBinding.trackEditActivityType.setText(track.activityTypeLocalized());

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, ActivityType.getLocalizedStrings(this));
        viewBinding.trackEditActivityType.setAdapter(adapter);
        viewBinding.trackEditActivityType.setOnItemClickListener((parent, view, position, id) -> {
            String localizedActivityType = (String) viewBinding.trackEditActivityType.getAdapter().getItem(position);
            setActivityTypeIcon(ActivityType.findByLocalizedString(this, localizedActivityType));
        });
        viewBinding.trackEditActivityType.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                String localizedActivityType = viewBinding.trackEditActivityType.getText().toString();
                setActivityTypeIcon(ActivityType.findByLocalizedString(this, localizedActivityType));
            }
        });

        setActivityTypeIcon(track.activityType());
        viewBinding.trackEditActivityTypeIcon.setOnClickListener(v -> ChooseActivityTypeDialogFragment.showDialog(getSupportFragmentManager(), this, viewBinding.trackEditActivityType.getText().toString()));

        viewBinding.trackEditDescription.setText(track.description());

        updateDetailsSummary(track);
        viewBinding.trackStoppedDetailsToggle.setOnClickListener(v -> {
            boolean expand = viewBinding.trackStoppedDetailsCard.getVisibility() != View.VISIBLE;
            viewBinding.trackStoppedDetailsCard.setVisibility(expand ? View.VISIBLE : View.GONE);
            viewBinding.trackStoppedDetailsToggle.setText(expand
                    ? R.string.track_stopped_done_details : R.string.track_stopped_edit_details);
            if (!expand) {
                updateDetailsSummary(track);
            }
        });

        new MemoryStripController(this, findViewById(R.id.memory_strip_view), trackId, null);

        renderStoppedHeroArtwork();

        viewBinding.time.setText(StringUtils.formatElapsedTime(track.statistics().movingDuration()));

        viewBinding.timeStopped.setText(StringUtils.formatElapsedTime(track.statistics().getStoppedTime()));

        AltitudeGainLoss gainLoss = track.statistics().altitudeGainLoss();
        if (gainLoss != null && gainLoss.gain_m() > 0) {
            Pair<String, String> gain = StringUtils.getAltitudeParts(
                    this, gainLoss.gain_m(), PreferencesUtils.getUnitSystem());
            viewBinding.elevationGain.setText(getString(R.string.track_stopped_gain, gain.first, gain.second));
            viewBinding.elevationGain.setVisibility(View.VISIBLE);
        } else {
            viewBinding.elevationGain.setVisibility(View.GONE);
        }

        {
            Pair<String, String> parts = SpeedFormatter.Builder()
                    .setUnit(PreferencesUtils.getUnitSystem())
                    .setReportSpeedOrPace(PreferencesUtils.isReportSpeed(track))
                    .build(this)
                    .getSpeedParts(track.statistics().getAverageMovingSpeed());
            viewBinding.speed.setText(parts.first);
            viewBinding.speedUnit.setText(parts.second);
        }

        {
            Pair<String, String> parts = DistanceFormatter.Builder()
                    .setUnit(PreferencesUtils.getUnitSystem())
                    .build(this)
                    .getDistanceParts(track.statistics().totalDistance());
            viewBinding.distance.setText(parts.first);
            viewBinding.distanceUnit.setText(parts.second);
        }

        viewBinding.finishButton.setOnClickListener(v -> {
            // Success confirmation: the haptic plays only when the track was actually persisted.
            if (storeTrackMetaData(contentProviderUtils, track)) {
                UiHaptics.perform(viewBinding.finishButton, UiHaptics.Action.SAVED);
            }
            ExportUtils.postWorkoutExport(this, trackId);
            HealthConnectUtils.postExportTrack(this, trackId);
            BackupUtils.postBackup(this);            // If the recording screen was the task root (e.g. opened from the notification after
            // the task was gone), finishing here leaves an empty task and the app closes.
            if (isTaskRoot()) {
                startActivity(IntentUtils.newIntent(this, TrackListActivity.class));
            }
            finish();
        });

        viewBinding.resumeButton.setOnClickListener(v -> {
            storeTrackMetaData(contentProviderUtils, track);
            resumeTrackAndFinish();
        });

        viewBinding.discardButton.setOnClickListener(v -> ConfirmDeleteDialogFragment.showDialog(getSupportFragmentManager(), trackId));
    }

    /**
     * Summary-first end of run (motion spec Step 2): the route artwork leads the screen,
     * the edit form follows below it. Same loader, size and inset as the detail hero;
     * points are read on the loader's background executor, never on the main thread.
     * A track without plottable points hides the hero rather than showing an empty tile.
     */
    private void renderStoppedHeroArtwork() {
        if (trackId == null) {
            return;
        }
        OneShotPreDrawListener.add(viewBinding.trackStoppedRouteImage, () -> {
            int width = viewBinding.trackStoppedRouteImage.getWidth();
            int height = viewBinding.trackStoppedRouteImage.getHeight();
            float density = getResources().getDisplayMetrics().density;
            heroThumbnailLoader.loadPaceColored(trackId, width, height,
                    Math.round(28 * density), Math.round(5 * density), bitmap -> {
                if (viewBinding == null) {
                    return;
                }
                if (bitmap != null) {
                    viewBinding.trackStoppedRouteImage.setImageBitmap(bitmap);
                    settleHeroIntoFrame();
                } else {
                    viewBinding.trackStoppedHero.setVisibility(View.GONE);
                }
            });
        });
    }

    /**
     * The one expressive moment per run: the route settles into frame once
     * (motionDurationLong1, emphasized-decelerate), easing from a slight overshoot
     * scale. Stats and form are never animated — numbers are true immediately.
     * Reduced motion snaps to the final frame instantly.
     */
    private void settleHeroIntoFrame() {
        if (heroRevealed) {
            return;
        }
        heroRevealed = true;
        ImageView image = viewBinding.trackStoppedRouteImage;
        boolean animationsDisabled = animationsDisabled();
        if (heroSettleDurationMs(animationsDisabled) == 0) {
            image.setAlpha(1f);
            image.setTranslationY(0f);
            image.setScaleX(1f);
            image.setScaleY(1f);
            return;
        }
        float startScale = heroSettleStartScale(animationsDisabled);
        image.setAlpha(0f);
        image.setTranslationY(12f * getResources().getDisplayMetrics().density);
        image.setScaleX(startScale);
        image.setScaleY(startScale);
        image.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(MotionUtils.resolveThemeDuration(this,
                        com.google.android.material.R.attr.motionDurationLong1, 450))
                .setInterpolator(MotionUtils.resolveThemeInterpolator(this,
                        com.google.android.material.R.attr.motionEasingEmphasizedDecelerateInterpolator,
                        new PathInterpolator(0.05f, 0.7f, 0.1f, 1f)))
                .start();
    }

    static long heroSettleDurationMs(boolean animationsDisabled) {
        return animationsDisabled ? 0 : 450;
    }

    static float heroSettleStartScale(boolean animationsDisabled) {
        return animationsDisabled ? 1f : 1.04f;
    }

    static boolean shouldConfirmSave(int rowsUpdated) {
        return rowsUpdated > 0;
    }

    private boolean animationsDisabled() {
        return Settings.Global.getFloat(getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (heroThumbnailLoader != null) {
            heroThumbnailLoader.evictAll();
        }
    }

    private boolean storeTrackMetaData(ContentProviderUtils contentProviderUtils, Track track) {
        TrackBuilder trackBuilder = new TrackBuilder(track);
        trackBuilder.setName(viewBinding.trackEditName.getText().toString());
        trackBuilder.setDescription(viewBinding.trackEditDescription.getText().toString());
        trackBuilder.setActivityTypeLocalizedAndUpdateActivityType(this, viewBinding.trackEditActivityType.getText().toString());

        return shouldConfirmSave(contentProviderUtils.updateTrack(trackBuilder.getTrack()));
    }

    @NonNull
    @Override
    protected View createRootView() {
        viewBinding = TrackStoppedBinding.inflate(getLayoutInflater());
        return viewBinding.getRoot();
    }

    /** The closed details row reads back the current values, edited or not. */
    private void updateDetailsSummary(@NonNull Track track) {
        String name = viewBinding.trackEditName.getText().toString().trim();
        viewBinding.trackStoppedDetailsName.setText(name.isEmpty() ? track.name() : name);

        String activity = viewBinding.trackEditActivityType.getText().toString();
        String description = viewBinding.trackEditDescription.getText().toString().trim();
        viewBinding.trackStoppedDetailsMeta.setText(getString(R.string.track_stopped_meta,
                activity, description.isEmpty()
                        ? getString(R.string.track_stopped_add_description) : description));
    }

    private void setActivityTypeIcon(ActivityType activityType) {
        viewBinding.trackEditActivityTypeIcon.setImageResource(activityType.getIconDrawableId());
    }

    @Override
    public void onChooseActivityTypeDone(ActivityType activityType) {
        setActivityTypeIcon(activityType);
        viewBinding.trackEditActivityType.setText(getString(activityType.getLocalizedStringId()));
    }

    private void resumeTrackAndFinish() {
        TrackRecordingServiceConnection.executeForeground(this, (service, connection) -> {
            service.resumeTrack(trackId);

            Intent newIntent = IntentUtils.newIntent(TrackStoppedActivity.this, TrackRecordingActivity.class)
                    .putExtra(TrackRecordingActivity.EXTRA_TRACK_ID, trackId);
            startActivity(newIntent);

            finish();
        });
    }

    @Override
    protected void onDeleteConfirmed() {
        viewBinding.loadingLayout.loadingText.setText(getString(R.string.track_discarding));
        viewBinding.contentLinearLayout.setVisibility(View.GONE);
        viewBinding.loadingLayout.loadingIndeterminate.setVisibility(View.VISIBLE);
    }

    @Override
    public void onDeleteFinished() {
        finish();
    }

    @Override
    protected Track.Id getRecordingTrackId() {
        return null;
    }
}

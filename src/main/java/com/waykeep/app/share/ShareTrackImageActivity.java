package com.waykeep.app.share;

import android.content.ContentValues;
import android.graphics.Bitmap;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.io.OutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.waykeep.app.R;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.TrackListIterator;
import com.waykeep.app.data.insights.InsightSummary;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.databinding.ActivityShareTrackImageBinding;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.util.RouteSampler;

/**
 * Previews a Strava-style shareable stat card and sends it as a PNG image.
 * Rendering happens off the UI thread; the bitmap is re-rendered when the
 * user changes aspect ratio or style.
 */
public class ShareTrackImageActivity extends AppCompatActivity {

    public static final String EXTRA_TRACK_ID = "track_id";
    public static final String EXTRA_WEEKLY_SUMMARY = "weekly_summary";

    private static final int IMAGE_WIDTH_PX = 1080;
    private static final int HEIGHT_4_5_PX = 1350;
    private static final int HEIGHT_1_1_PX = 1080;
    private static final int HEIGHT_9_16_PX = 1920;

    enum Aspect {
        PORTRAIT_4_5,
        SQUARE_1_1,
        STORY_9_16
    }

    private ActivityShareTrackImageBinding viewBinding;
    private ExecutorService executor;

    private Track.Id trackId;
    private Track track;
    private RouteSampler.Route route;
    private Bitmap previewBitmap;
    private Aspect aspect = defaultAspect();
    private TrackShareImageGenerator.Style style = TrackShareImageGenerator.Style.STATS_CARD;
    private TrackShareImageGenerator.Background background = TrackShareImageGenerator.Background.DARK;
    private boolean weeklySummary;
    private boolean includeTitle;
    private Set<ShareStat> selectedStats;
    private InsightSummary weeklyInsight;
    private WeeklyShareStats.Week weeklyWeek;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        viewBinding = ActivityShareTrackImageBinding.inflate(getLayoutInflater());
        setContentView(viewBinding.getRoot());

        executor = Executors.newSingleThreadExecutor();

        weeklySummary = getIntent().getBooleanExtra(EXTRA_WEEKLY_SUMMARY, false);
        trackId = getIntent().getParcelableExtra(EXTRA_TRACK_ID);
        if (!weeklySummary && trackId == null) {
            finish();
            return;
        }

        viewBinding.shareImageAspectFeed.setOnClickListener(v -> setAspect(Aspect.PORTRAIT_4_5));
        viewBinding.shareImageAspectSquare.setOnClickListener(v -> setAspect(Aspect.SQUARE_1_1));
        viewBinding.shareImageAspectStory.setOnClickListener(v -> setAspect(Aspect.STORY_9_16));
        viewBinding.shareImageStyleStats.setOnClickListener(v -> setStyle(TrackShareImageGenerator.Style.STATS_CARD));
        viewBinding.shareImageStyleRoute.setOnClickListener(v -> setStyle(TrackShareImageGenerator.Style.ROUTE_ONLY));
        viewBinding.shareImageBgDark.setOnClickListener(v -> setBackground(TrackShareImageGenerator.Background.DARK));
        viewBinding.shareImageBgLight.setOnClickListener(v -> setBackground(TrackShareImageGenerator.Background.LIGHT));
        viewBinding.shareImageBgTransparent.setOnClickListener(v -> setBackground(TrackShareImageGenerator.Background.TRANSPARENT));
        viewBinding.shareImageBgMap.setOnClickListener(v -> setBackground(TrackShareImageGenerator.Background.MAP_TINT));
        viewBinding.shareImageShareButton.setOnClickListener(v -> shareImage());
        viewBinding.shareImageDownloadButton.setOnClickListener(v -> downloadImage());
        background = TrackShareImageGenerator.loadBackground(this);
        includeTitle = TrackShareImageGenerator.loadIncludeTitle(this);
        selectedStats = TrackShareImageGenerator.loadStats(this);
        if (weeklySummary) {
            // Route-only and the map backdrop need a track; the weekly card has neither.
            if (background == TrackShareImageGenerator.Background.MAP_TINT) {
                background = TrackShareImageGenerator.Background.DARK;
            }
            aspect = Aspect.PORTRAIT_4_5;
            viewBinding.shareImageStyleGroup.setVisibility(View.GONE);
            viewBinding.shareImageBgMap.setVisibility(View.GONE);
        }
        viewBinding.shareImageIncludeTitle.setVisibility(weeklySummary ? View.GONE : View.VISIBLE);
        viewBinding.shareImageIncludeTitle.setChecked(includeTitle);
        viewBinding.shareImageIncludeTitle.setOnCheckedChangeListener((button, checked) -> {
            includeTitle = checked;
            TrackShareImageGenerator.saveIncludeTitle(this, checked);
            renderPreview();
        });
        syncToggleGroups();
        syncBackgroundSelection();
        syncStatsSection();
        updateDimensions();

        loadTrackAsync();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
        if (previewBitmap != null) {
            previewBitmap.recycle();
            previewBitmap = null;
        }
        viewBinding = null;
    }

    private void setAspect(Aspect selected) {
        aspect = selected;
        updateDimensions();
        renderPreview();
    }

    private void updateDimensions() {
        viewBinding.shareImageAspectDimensions.setText(
                getString(R.string.share_image_size_dimensions, IMAGE_WIDTH_PX, heightFor(aspect)));
    }

    private void setStyle(TrackShareImageGenerator.Style selected) {
        style = selected;
        syncStatsSection();
        renderPreview();
    }

    /** Instagram Stories are the overwhelmingly dominant destination for run photos. */
    static Aspect defaultAspect() {
        return Aspect.STORY_9_16;
    }

    static int heightFor(Aspect aspect) {
        return switch (aspect) {
            case SQUARE_1_1 -> HEIGHT_1_1_PX;
            case STORY_9_16 -> HEIGHT_9_16_PX;
            case PORTRAIT_4_5 -> HEIGHT_4_5_PX;
        };
    }

    private void setBackground(TrackShareImageGenerator.Background selected) {
        background = selected;
        TrackShareImageGenerator.saveBackground(this, selected);
        syncBackgroundSelection();
        renderPreview();
    }

    /**
     * The background choices are swatch cells, not a toggle group: the selected cell drives
     * both the ring around its swatch and the label weight.
     */
    private void syncBackgroundSelection() {
        viewBinding.shareImageBgDark.setSelected(background == TrackShareImageGenerator.Background.DARK);
        viewBinding.shareImageBgLight.setSelected(background == TrackShareImageGenerator.Background.LIGHT);
        viewBinding.shareImageBgTransparent.setSelected(background == TrackShareImageGenerator.Background.TRANSPARENT);
        viewBinding.shareImageBgMap.setSelected(background == TrackShareImageGenerator.Background.MAP_TINT);
    }

    /**
     * Checks the persisted/initial state in the toggle groups (single-selection + required
     * already keeps exactly one checked; this only aligns them on first load).
     */
    private void syncToggleGroups() {
        viewBinding.shareImageAspectGroup.check(aspect == Aspect.SQUARE_1_1 ? R.id.share_image_aspect_square
                : aspect == Aspect.STORY_9_16 ? R.id.share_image_aspect_story : R.id.share_image_aspect_feed);
        viewBinding.shareImageStyleGroup.check(style == TrackShareImageGenerator.Style.ROUTE_ONLY
                ? R.id.share_image_style_route : R.id.share_image_style_stats);
    }

    /**
     * The stats row opens a dialog listing every stat this track can offer. The selection is
     * persisted and applies to every share card; at least one stat always stays selected.
     */
    private void buildStatsRow() {
        List<ShareStat> available = TrackShareImageGenerator.availableStats(track);
        boolean anySelected = false;
        for (ShareStat stat : available) {
            anySelected |= selectedStats.contains(stat);
        }
        if (!anySelected) {
            selectedStats.add(available.get(0));
            TrackShareImageGenerator.saveStats(this, selectedStats);
        }
        viewBinding.shareImageStatsButton.setOnClickListener(view -> showStatsDialog());
        updateStatsButton();
    }

    private void updateStatsButton() {
        List<String> labels = new ArrayList<>();
        for (ShareStat stat : TrackShareImageGenerator.availableStats(track)) {
            if (selectedStats.contains(stat)) {
                labels.add(statLabel(stat));
            }
        }
        viewBinding.shareImageStatsButton.setText(
                getString(R.string.share_image_stats_summary, String.join(" · ", labels)));
    }

    private void showStatsDialog() {
        List<ShareStat> available = TrackShareImageGenerator.availableStats(track);
        String[] labels = new String[available.size()];
        boolean[] checked = new boolean[available.size()];
        for (int i = 0; i < available.size(); i++) {
            labels[i] = statLabel(available.get(i));
            checked[i] = selectedStats.contains(available.get(i));
        }
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.share_image_section_stats)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> {
                    ShareStat stat = available.get(which);
                    if (isChecked) {
                        selectedStats.add(stat);
                    } else if (selectedStats.size() == 1) {
                        // Re-check: the card always keeps one stat.
                        ((AlertDialog) d).getListView().setItemChecked(which, true);
                        Toast.makeText(this, R.string.share_image_stats_keep_one, Toast.LENGTH_SHORT).show();
                        return;
                    } else {
                        selectedStats.remove(stat);
                    }
                    TrackShareImageGenerator.saveStats(this, selectedStats);
                    updateStatsButton();
                    renderPreview();
                })
                .setPositiveButton(android.R.string.ok, null)
                .create();
        dialog.show();
    }

    private String statLabel(ShareStat stat) {
        return switch (stat) {
            case DISTANCE -> getString(R.string.stats_distance);
            case MOVING_TIME -> getString(R.string.stats_moving_time);
            case PACE -> getString(PreferencesUtils.isReportSpeed(track) ? R.string.stats_speed : R.string.stats_pace);
            case ELEVATION -> getString(R.string.share_image_stat_elevation);
        };
    }

    /**
     * The stats picker only makes sense for a track's stats card. The row stays in place and
     * greys out instead of disappearing, so switching the style never shifts the sheet.
     */
    private void syncStatsSection() {
        viewBinding.shareImageStatsButton.setVisibility(weeklySummary ? View.GONE : View.VISIBLE);
        viewBinding.shareImageStatsButton.setEnabled(style == TrackShareImageGenerator.Style.STATS_CARD);
    }

    private void loadTrackAsync() {
        if (weeklySummary) {
            loadWeeklyAsync();
            return;
        }
        viewBinding.shareImageProgress.setVisibility(View.VISIBLE);
        executor.execute(() -> {
            ContentProviderUtils contentProviderUtils = new ContentProviderUtils(this);
            Track loaded = contentProviderUtils.getTrack(trackId);
            RouteSampler.Route sampled = loaded == null
                    ? new RouteSampler.Route(java.util.List.of())
                    : RouteSampler.sample(contentProviderUtils, trackId, 1500);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                viewBinding.shareImageProgress.setVisibility(View.GONE);
                if (loaded == null) {
                    // Toast kept on purpose (Step 4 triage): finish() follows, so a
                    // Snackbar would die with this activity.
                    Toast.makeText(this, R.string.share_image_error, Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }
                track = loaded;
                route = sampled;
                buildStatsRow();
                renderPreview();
            });
        });
    }

    private void loadWeeklyAsync() {
        viewBinding.shareImageProgress.setVisibility(View.VISIBLE);
        executor.execute(() -> {
            try {
                ContentProviderUtils contentProviderUtils = new ContentProviderUtils(this);
                List<TrackListIterator.Item> tracks = new ArrayList<>();
                try (TrackListIterator iterator = contentProviderUtils.searchTracks(null)) {
                    while (iterator.hasNext()) {
                        tracks.add(iterator.next());
                    }
                }
                Instant now = Instant.now();
                ZoneId zone = ZoneId.systemDefault();
                InsightSummary summary = InsightSummary.compute(tracks, now, zone,
                        PreferencesUtils.getWeeklyGoalDistance());
                List<WeeklyShareStats.Sample> samples = new ArrayList<>(tracks.size());
                for (TrackListIterator.Item item : tracks) {
                    samples.add(new WeeklyShareStats.Sample(
                            item.startTime(), item.totalDistance(), item.movingTime()));
                }
                WeeklyShareStats.Week week = WeeklyShareStats.compute(samples, now, zone);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    weeklyInsight = summary;
                    weeklyWeek = week;
                    viewBinding.shareImageProgress.setVisibility(View.GONE);
                    renderPreview();
                });
            } catch (RuntimeException e) {
                reportShareError();
            }
        });
    }

    private void renderPreview() {
        if (weeklySummary ? weeklyWeek == null : (track == null || route == null)) {
            return;
        }
        viewBinding.shareImageProgress.setVisibility(View.VISIBLE);
        TrackShareImageGenerator.Style selectedStyle = style;
        Aspect selectedAspect = aspect;
        TrackShareImageGenerator.Background selectedBackground = background;
        Set<ShareStat> selectedStatsSnapshot = new HashSet<>(selectedStats);
        executor.execute(() -> {
            Bitmap rendered;
            try {
                rendered = weeklySummary
                        ? WeeklyShareImage.render(this, weeklyInsight, weeklyWeek, selectedBackground,
                        IMAGE_WIDTH_PX, heightFor(selectedAspect))
                        : TrackShareImageGenerator.render(this, track, route, selectedStyle, selectedBackground,
                        includeTitle, selectedStatsSnapshot, IMAGE_WIDTH_PX, heightFor(selectedAspect));
            } catch (RuntimeException e) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        viewBinding.shareImageProgress.setVisibility(View.GONE);
                        showShareErrorSnackbar();
                    }
                });
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    rendered.recycle();
                    return;
                }
                if (previewBitmap != null) {
                    previewBitmap.recycle();
                }
                previewBitmap = rendered;
                viewBinding.shareImagePreview.setImageBitmap(previewBitmap);
                viewBinding.shareImageProgress.setVisibility(View.GONE);
            });
        });
    }

    private interface BitmapCallback {
        void onBitmap(Bitmap bitmap);
    }

    /**
     * Renders the current selection off the UI thread and delivers the bitmap on it.
     * The receiver owns the bitmap (must recycle); it is recycled here if dead.
     */
    private void renderForExport(BitmapCallback callback) {
        if (weeklySummary ? weeklyWeek == null : (track == null || route == null)) {
            return;
        }
        viewBinding.shareImageProgress.setVisibility(View.VISIBLE);
        TrackShareImageGenerator.Style selectedStyle = style;
        Aspect selectedAspect = aspect;
        TrackShareImageGenerator.Background selectedBackground = background;
        Set<ShareStat> selectedStatsSnapshot = new HashSet<>(selectedStats);
        executor.execute(() -> {
            Bitmap bitmap;
            try {
                bitmap = weeklySummary
                        ? WeeklyShareImage.render(this, weeklyInsight, weeklyWeek, selectedBackground,
                        IMAGE_WIDTH_PX, heightFor(selectedAspect))
                        : TrackShareImageGenerator.render(this, track, route, selectedStyle, selectedBackground,
                        includeTitle, selectedStatsSnapshot, IMAGE_WIDTH_PX, heightFor(selectedAspect));
            } catch (RuntimeException e) {
                reportShareError();
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    bitmap.recycle();
                    return;
                }
                viewBinding.shareImageProgress.setVisibility(View.GONE);
                callback.onBitmap(bitmap);
            });
        });
    }

    private void shareImage() {
        renderForExport(bitmap -> executor.execute(() -> {
            File file = ShareImageStore.save(this, bitmap,
                    weeklySummary ? "share-weekly" : "share-track-" + trackId.id());
            bitmap.recycle();
            if (file == null) {
                reportShareError();
                return;
            }
            Uri uri = ShareImageStore.uri(this, file);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                startActivity(ShareUtils.newShareImageChooser(uri,
                        getString(R.string.share_image_subject),
                        weeklySummary ? getString(R.string.share_weekly_body)
                                : getString(R.string.share_image_body_generic)));
            });
        }));
    }

    /**
     * Saves the current card to the gallery (Pictures/OpenTracks on Android 10+,
     * app pictures dir with a media scan below that). Needs no extra permission.
     */
    private void downloadImage() {
        renderForExport(bitmap -> executor.execute(() -> {
            boolean saved = saveToGallery(bitmap);
            bitmap.recycle();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (saved) {
                    Toast.makeText(this, R.string.share_image_saved, Toast.LENGTH_LONG).show();
                } else {
                    showShareErrorSnackbar();
                }
            });
        }));
    }

    private boolean saveToGallery(Bitmap bitmap) {
        String name = weeklySummary ? "waykeep-weekly-" + System.currentTimeMillis() + ".png"
                : "opentracks-" + trackId.id() + "-" + System.currentTimeMillis() + ".png";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/OpenTracks");
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                return false;
            }
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                return out != null && bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            } catch (Exception e) {
                return false;
            }
        }
        File file = ShareImageStore.save(this, bitmap,
                weeklySummary ? "share-weekly" : "share-track-" + trackId.id());
        if (file == null) {
            return false;
        }
        MediaScannerConnection.scanFile(this, new String[]{file.getAbsolutePath()}, new String[]{"image/png"}, null);
        return true;
    }

    private void reportShareError() {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) {
                viewBinding.shareImageProgress.setVisibility(View.GONE);
                showShareErrorSnackbar();
            }
        });
    }

    // Step 4 triage: while the user stays in the editor, generation/save failures use a
    // persistent Snackbar instead of a transient Toast they may miss.
    private void showShareErrorSnackbar() {
        Snackbar.make(viewBinding.getRoot(), R.string.share_image_error, Snackbar.LENGTH_LONG).show();
    }
}

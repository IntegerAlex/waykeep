/*
 * Copyright 2008 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */

package com.waykeep.app;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.OneShotPreDrawListener;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.waykeep.app.chart.ChartFragment;
import com.waykeep.app.chart.TrackDataHubInterface;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.TrackDataHub;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.data.models.Statistics;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.databinding.TrackRecordedBinding;
import com.waykeep.app.fragments.StatisticsRecordedFragment;
import com.waykeep.app.services.RecordingStatus;
import com.waykeep.app.services.TrackRecordingService;
import com.waykeep.app.services.TrackRecordingServiceConnection;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.settings.SettingsActivity;
import com.waykeep.app.share.ShareUtils;
import com.waykeep.app.share.ShareTrackImageActivity;
import com.waykeep.app.ui.aggregatedStatistics.ConfirmDeleteDialogFragment;
import com.waykeep.app.ui.intervals.IntervalsFragment;
import com.waykeep.app.ui.markers.MarkerListActivity;
import com.waykeep.app.ui.memory.MemoryStripController;
import com.waykeep.app.ui.trackmap.TrackMapFragment;
import com.waykeep.app.ui.trackmap.TrackThumbnailLoader;
import com.waykeep.app.ui.util.DetailTabs;
import com.waykeep.app.ui.util.ListItemUtils;
import com.waykeep.app.util.IntentUtils;
import com.waykeep.app.util.StringUtils;

/**
 * An activity to show the track detail, record a new track or resumes an existing one.
 *
 * @author Leif Hendrik Wilden
 * @author Rodrigo Damazio
 */
//TODO Should not use TrackRecordingServiceConnection; only used to determine if there is NO current recording, to enable resume functionality.
public class TrackRecordedActivity extends AbstractTrackDeleteActivity implements ConfirmDeleteDialogFragment.ConfirmDeleteCaller, TrackDataHubInterface {

    private static final String TAG = TrackRecordedActivity.class.getSimpleName();

    public static final String EXTRA_TRACK_ID = "track_id";
    public static final String EXTRA_OPEN_MAP_TAB = "open_map_tab";

    private static final String CURRENT_TAB_TAG_KEY = "current_tab_tag_key";

    private static final int MAP_TAB_POSITION = 3;

    private TrackDataHub trackDataHub;

    private TrackRecordedBinding viewBinding;

    private Track.Id trackId;
    private androidx.activity.result.ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest> memoryPhotoPicker;
    private com.waykeep.app.ui.memory.MemoryStripController activeMemoryController;
    private RecordingStatus recordingStatus = TrackRecordingService.STATUS_DEFAULT;
    private final ExecutorService heroLoader = Executors.newSingleThreadExecutor();
    private TrackThumbnailLoader heroThumbnailLoader;

    private TrackRecordingServiceConnection trackRecordingServiceConnection;

    private final TrackRecordingServiceConnection.Callback bindCallback = (service, unused) -> service.getRecordingStatusObservable()
            .observe(TrackRecordedActivity.this, this::onRecordingStatusChanged);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        memoryPhotoPicker = registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
                uri -> { if (activeMemoryController != null) activeMemoryController.onPhotoPicked(uri); });

        handleIntent(getIntent());
        heroThumbnailLoader = new TrackThumbnailLoader(this);

        trackDataHub = new TrackDataHub(this);

        CustomFragmentPagerAdapter pagerAdapter = new CustomFragmentPagerAdapter(this);
        viewBinding.trackDetailActivityViewPager.setAdapter(pagerAdapter);
        int initialTab = savedInstanceState != null
                ? savedInstanceState.getInt(CURRENT_TAB_TAG_KEY)
                : (getIntent().getBooleanExtra(EXTRA_OPEN_MAP_TAB, false) ? MAP_TAB_POSITION : 0);
        DetailTabs.bind(viewBinding.trackDetailActivityTabs,
                viewBinding.trackDetailActivityViewPager, initialTab);
        viewBinding.trackDetailActivityViewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                showTab(position);
            }
        });
        applyHeroArtworkVisibility(initialTab);

        trackRecordingServiceConnection = new TrackRecordingServiceConnection(bindCallback);

        viewBinding.bottomAppBarLayout.bottomAppBar.replaceMenu(R.menu.track_detail);
        setSupportActionBar(viewBinding.bottomAppBarLayout.bottomAppBar);
    }

    @Override
    protected void onStart() {
        super.onStart();

        trackDataHub.start();
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Update UI
        this.invalidateOptionsMenu();

        if (trackId != null) {
            trackDataHub.loadTrack(trackId);
            loadTrackHero();
        }

        trackRecordingServiceConnection.bind(this);
    }

    @Override
    protected void onStop() {
        super.onStop();
        trackRecordingServiceConnection.unbind(this);
        trackDataHub.stop();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(CURRENT_TAB_TAG_KEY, viewBinding.trackDetailActivityViewPager.getCurrentItem());
    }

    /**
     * Loads the recorded track off the main thread and fills the route hero. The route bitmap
     * is rendered at the hero's own size with the whole shape fitted.
     */
    private void loadTrackHero() {
        final Track.Id id = trackId;
        if (id == null) {
            return;
        }
        heroLoader.execute(() -> {
            Track track = new ContentProviderUtils(this).getTrack(id);
            if (track == null) {
                return;
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    renderTrackHero(track);
                }
            });
        });
    }

    private void renderTrackHero(@NonNull Track track) {
        Statistics stats = track.statistics();
        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setUnit(PreferencesUtils.getUnitSystem())
                .setDecimalPlaces(2)
                .build(this);
        String date = ListItemUtils.getDateTimeText(this,
                track.startTime().toInstant(), track.startTime().getOffset());
        String distance = formatter.formatDistance(stats.totalDistance());
        viewBinding.trackDetailHeroDate.setText(formatCompactHeaderLine(date,
                track.activityTypeLocalized(), distance));
        viewBinding.trackDetailHeroMeta.setText(StringUtils.formatElapsedTime(stats.totalDuration()));

        renderHeroArtwork();
    }

    /** One compact header line: date · activity · distance, skipping empty parts. */
    static String formatCompactHeaderLine(String date, String activity, String distance) {
        return ListItemUtils.buildContextLine(date, activity, distance);
    }

    /**
     * The route shape is drawn for the Stats tab only. The artwork is measured by its parent,
     * so the size is read in pre-draw, after layout, and requested again whenever Stats
     * becomes visible.
     */
    private void renderHeroArtwork() {
        if (trackId == null || viewBinding.trackDetailHeroImage.getVisibility() != View.VISIBLE) {
            return;
        }
        OneShotPreDrawListener.add(viewBinding.trackDetailHeroImage, () -> {
            int width = viewBinding.trackDetailHeroImage.getWidth();
            int height = viewBinding.trackDetailHeroImage.getHeight();
            float density = getResources().getDisplayMetrics().density;
            heroThumbnailLoader.load(trackId, width, height,
                    Math.round(28 * density), Math.round(5 * density), bitmap -> {
                if (viewBinding == null) {
                    return;
                }
                if (bitmap != null) {
                    viewBinding.trackDetailHeroImage.setImageBitmap(bitmap);
                } else {
                    viewBinding.trackDetailHeroImage.setImageDrawable(null);
                }
            });
        });
    }

    /** Stats carries the route illustration; every other tab gets that height back. */
    private void showTab(int position) {
        applyHeroArtworkVisibility(position);
        if (position == 0) {
            renderHeroArtwork();
        }
    }

    private void applyHeroArtworkVisibility(int position) {
        viewBinding.trackDetailHeroImage.setVisibility(position == 0 ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        heroLoader.shutdownNow();
        if (heroThumbnailLoader != null) {
            heroThumbnailLoader.evictAll();
        }
    }

    @NonNull
    @Override
    protected View createRootView() {
        viewBinding = TrackRecordedBinding.inflate(getLayoutInflater());
        return viewBinding.getRoot();
    }

    @Override
    public void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.track_detail, menu);
        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        menu.findItem(R.id.track_detail_markers).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        menu.findItem(R.id.track_detail_resume_track).setVisible(!recordingStatus.isRecording());
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.track_detail_share) {
            String[] options = {
                    getString(R.string.share_image_title),
                    getString(R.string.share_file_title),
                    getString(R.string.share_ai_title)
            };
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.menu_share)
                    .setItems(options, (dialog, which) -> {
                        if (which == 0) {
                            Intent imageIntent = IntentUtils.newIntent(this, ShareTrackImageActivity.class)
                                    .putExtra(ShareTrackImageActivity.EXTRA_TRACK_ID, trackId);
                            startActivity(imageIntent);
                        } else if (which == 1) {
                            Intent fileIntent = Intent.createChooser(ShareUtils.newShareFileIntent(this, trackId), null);
                            startActivity(fileIntent);
                        } else {
                            Toast.makeText(this, R.string.share_ai_preparing, Toast.LENGTH_SHORT).show();
                            new Thread(() -> {
                                String text = ShareUtils.buildAiAnalysisText(this, trackId);
                                runOnUiThread(() -> {
                                    if (isFinishing() || isDestroyed()) {
                                        return;
                                    }
                                    ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                                    if (clipboard != null) {
                                        clipboard.setPrimaryClip(ClipData.newPlainText("ai_prompt", text));
                                    }
                                    Toast.makeText(this, R.string.share_ai_prompt_copied, Toast.LENGTH_LONG).show();
                                    Intent send = new Intent(Intent.ACTION_SEND);
                                    send.setType("text/plain");
                                    send.putExtra(Intent.EXTRA_TEXT, text);
                                    try {
                                        startActivity(Intent.createChooser(send, getString(R.string.share_ai_title)));
                                    } catch (ActivityNotFoundException e) {
                                        // No app accepts text; the payload is already on the clipboard.
                                        Log.i(TAG, "No activity for the AI share intent");
                                    }
                                });
                            }).start();
                        }
                    })
                    .show();
            return true;
        }

        if (item.getItemId() == R.id.track_detail_menu_show_on_map) {
            viewBinding.trackDetailActivityViewPager.setCurrentItem(MAP_TAB_POSITION);
            return true;
        }

        if (item.getItemId() == R.id.track_detail_memory) {
            showMemoryDialog();
            return true;
        }

        if (item.getItemId() == R.id.track_detail_markers) {
            Intent intent = IntentUtils.newIntent(this, MarkerListActivity.class)
                    .putExtra(MarkerListActivity.EXTRA_TRACK_ID, trackId);
            startActivity(intent);
            return true;
        }

        if (item.getItemId() == R.id.track_detail_edit) {
            Intent intent = IntentUtils.newIntent(this, TrackEditActivity.class)
                    .putExtra(TrackEditActivity.EXTRA_TRACK_ID, trackId);
            startActivity(intent);
            return true;
        }

        if (item.getItemId() == R.id.track_detail_delete) {
            deleteTracks(trackId);
            return true;
        }

        if (item.getItemId() == R.id.track_detail_resume_track) {
            TrackRecordingServiceConnection.executeForeground(this, (service, connection) -> {
                service.resumeTrack(trackId);

                Intent newIntent = IntentUtils.newIntent(TrackRecordedActivity.this, TrackRecordingActivity.class)
                        .putExtra(TrackRecordingActivity.EXTRA_TRACK_ID, trackId);
                startActivity(newIntent);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);

                finish();
            });
            return true;
        }

        if (item.getItemId() == R.id.track_detail_settings) {
            startActivity(IntentUtils.newIntent(this, SettingsActivity.class));
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    @Nullable
    @Override
    protected Track.Id getRecordingTrackId() {
        return recordingStatus.trackId();
    }

    /** Edit-or-add dialog for this track's memory: the shared mood strip. */
    private void showMemoryDialog() {
        View strip = getLayoutInflater().inflate(R.layout.memory_edit_strip, null);
        activeMemoryController = new com.waykeep.app.ui.memory.MemoryStripController(this, strip, trackId, null,
                () -> memoryPhotoPicker.launch(new androidx.activity.result.PickVisualMediaRequest.Builder()
                        .setMediaType(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()));
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.memory_edit_title)
                .setView(strip)
                .setPositiveButton(android.R.string.ok, null)
                .setOnDismissListener(dialog -> activeMemoryController = null)
                .show();
    }

    @Override
    protected void onDeleteConfirmed() {
        runOnUiThread(this::finish);
    }

    public void onDeleteFinished() {
        runOnUiThread(this::finish);
    }

    /**
     * Gets the {@link TrackDataHub}.
     */
    @Override
    public TrackDataHub getTrackDataHub() {
        return trackDataHub;
    }

    private void handleIntent(Intent intent) {
        trackId = intent.getParcelableExtra(EXTRA_TRACK_ID);
        if (trackId == null) {
            Log.e(TAG, TrackRecordedActivity.class.getSimpleName() + " needs EXTRA_TRACK_ID.");
            finish();
        }
    }

    private class CustomFragmentPagerAdapter extends FragmentStateAdapter {

        public CustomFragmentPagerAdapter(@NonNull FragmentActivity fa) {
            super(fa);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            return switch (position) {
                case 0 -> StatisticsRecordedFragment.newInstance(trackId);
                case 1 -> IntervalsFragment.newInstance(trackId, true);
                case 2 -> ChartFragment.newInstance();
                case 3 -> TrackMapFragment.newInstance();
                default ->
                        throw new RuntimeException("There isn't Fragment associated with the position: " + position);
            };
        }

        @Override
        public int getItemCount() {
            return 4;
        }
    }

    private void onRecordingStatusChanged(RecordingStatus status) {
        recordingStatus = status;
    }
}

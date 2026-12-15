/*
 * Copyright 2013 Google Inc.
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

package com.waykeep.app.ui.markers;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.view.MenuProvider;
import androidx.core.view.OneShotPreDrawListener;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.Lifecycle;

import com.waykeep.app.R;
import com.waykeep.app.TrackRecordedActivity;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.data.models.Marker;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.databinding.MarkerDetailFragmentBinding;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.share.ShareUtils;
import com.waykeep.app.ui.trackmap.TrackThumbnailLoader;
import com.waykeep.app.util.IntentUtils;
import com.waykeep.app.util.StringUtils;

/**
 * A fragment to show marker details.
 *
 * @author Jimmy Shih
 */
public class MarkerDetailFragment extends Fragment {

    private static final String TAG = MarkerDetailFragment.class.getSimpleName();
    private static final String KEY_MARKER_ID = "markerId";

    private MenuItem shareMarkerImageMenuItem;

    private ContentProviderUtils contentProviderUtils;

    private Marker.Id markerId;
    private Marker marker;

    private TrackThumbnailLoader routeLoader;

    private MarkerDetailFragmentBinding viewBinding;

    public static MarkerDetailFragment newInstance(Marker.Id markerId) {
        Bundle bundle = new Bundle();
        bundle.putParcelable(KEY_MARKER_ID, markerId);

        MarkerDetailFragment fragment = new MarkerDetailFragment();
        fragment.setArguments(bundle);
        return fragment;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        markerId = getArguments().getParcelable(KEY_MARKER_ID);
        if (markerId == null) {
            Log.d(TAG, "invalid marker id");
            getParentFragmentManager().popBackStack();
            return;
        }
        contentProviderUtils = new ContentProviderUtils(getContext());
        routeLoader = new TrackThumbnailLoader(requireContext());
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        viewBinding = MarkerDetailFragmentBinding.inflate(inflater, container, false);

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.marker_detail, menu);
                shareMarkerImageMenuItem = menu.findItem(R.id.marker_detail_share);
                updateMarker();
                updateMenuItems();
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                FragmentActivity fragmentActivity = getActivity();

                if (item.getItemId() == R.id.marker_detail_show_on_map) {
                    IntentUtils.showCoordinateOnMap(getContext(), marker);
                    return true;
                }

                if (item.getItemId() == R.id.marker_detail_edit) {
                    Intent intent = IntentUtils.newIntent(fragmentActivity, MarkerEditActivity.class)
                            .putExtra(MarkerEditActivity.EXTRA_MARKER_ID, markerId);
                    startActivity(intent);
                    return true;
                }

                if (item.getItemId() == R.id.marker_detail_share) {
                    if (marker.photoUrl() != null) {
                        Intent intent = ShareUtils.newShareFileIntent(getContext(), marker.id());
                        if (intent != null) {
                            startActivity(ShareUtils.newShareChooser(intent));
                        }
                    }
                    return true;
                }

                if (item.getItemId() == R.id.marker_detail_delete) {
                    DeleteMarkerDialogFragment.showDialog(getChildFragmentManager(), markerId);
                    return true;
                }

                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        return viewBinding.getRoot();
    }


    @Override
    public void onResume() {
        super.onResume();

        // Need to update the marker in case returning after an edit
        updateMarker();
        updateUi();
        updateMenuItems();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        viewBinding = null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (routeLoader != null) {
            routeLoader.evictAll();
        }
        markerId = null;
        marker = null;
    }

    @Override
    public void setMenuVisibility(boolean menuVisible) {
        super.setMenuVisibility(menuVisible);
        // View pager caches the neighboring fragments in the resumed state.
        // If becoming visible from the resumed state, update the UI to display the text above the image.
        if (isResumed() && menuVisible) {
            updateUi();
        }
    }

    private void updateMenuItems() {
        if (shareMarkerImageMenuItem != null && marker != null) { // MenuProvider might not yet been initialized.
            shareMarkerImageMenuItem.setEnabled(marker.photoUrl() != null);
        }
    }

    private void updateMarker() {
        marker = contentProviderUtils.getMarker(markerId);
        if (marker == null) {
            Log.d(TAG, "marker is null");
            getParentFragmentManager().popBackStack();
        }
    }

    private void updateUi() {
        if (viewBinding == null || marker == null) {
            return;
        }

        viewBinding.markerDetailMarkerName.setText(marker.name());
        viewBinding.markerDetailMarkerTypeLocalized.setText(marker.typeLocalized());
        viewBinding.markerDetailMarkerLocation.setText(StringUtils.formatCoordinate(getContext(), marker.position()));

        if (marker.position().time() != null) {
            java.time.Instant time = marker.position().time();
            viewBinding.markerDetailMarkerTime.setText(StringUtils.formatDateTimeWithOffset(
                    time.atOffset(java.time.ZoneId.systemDefault().getRules().getOffset(time))));
            viewBinding.markerDetailMarkerTime.setVisibility(View.VISIBLE);
        } else {
            viewBinding.markerDetailMarkerTime.setVisibility(View.GONE);
        }

        String description = marker.description();
        viewBinding.markerDetailMarkerDescription.setText(description);
        viewBinding.markerDetailMarkerDescription.setVisibility(
                description == null || description.isEmpty() ? View.GONE : View.VISIBLE);

        if (marker.photoUrl() != null) {
            viewBinding.markerDetailMarkerPhoto.setImageURI(marker.photoUrl());
            viewBinding.markerDetailMarkerPhoto.setVisibility(View.VISIBLE);
        } else {
            viewBinding.markerDetailMarkerPhoto.setImageDrawable(null);
            viewBinding.markerDetailMarkerPhoto.setVisibility(View.GONE);
        }

        bindTrackRow();
        loadRoute();
    }

    /** The track the marker belongs to, as one tappable row back to the track. */
    private void bindTrackRow() {
        Track track = contentProviderUtils.getTrack(marker.trackId());
        if (track == null) {
            viewBinding.markerDetailOpenTrack.setVisibility(View.GONE);
            return;
        }
        viewBinding.markerDetailOpenTrack.setVisibility(View.VISIBLE);
        viewBinding.markerDetailTrackName.setText(track.name());

        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setUnit(PreferencesUtils.getUnitSystem())
                .setDecimalPlaces(2)
                .build(requireContext());
        viewBinding.markerDetailTrackMeta.setText(getString(R.string.marker_detail_track_meta,
                formatter.formatDistance(track.statistics().totalDistance()),
                StringUtils.formatElapsedTime(track.statistics().movingDuration())));
        viewBinding.markerDetailOpenTrack.setOnClickListener(v ->
                startActivity(IntentUtils.newIntent(requireContext(), TrackRecordedActivity.class)
                        .putExtra(TrackRecordedActivity.EXTRA_TRACK_ID, track.id())));
    }

    /** Route banner with the marker pinned where it actually is on the track. */
    private void loadRoute() {
        if (viewBinding == null) {
            return;
        }
        OneShotPreDrawListener.add(viewBinding.markerDetailMarkerRoute, () -> {
            if (viewBinding == null) {
                return;
            }
            int width = viewBinding.markerDetailMarkerRoute.getWidth();
            int height = viewBinding.markerDetailMarkerRoute.getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            float density = getResources().getDisplayMetrics().density;
            routeLoader.loadWithPin(marker.trackId(), width, height,
                    Math.round(16 * density), Math.round(3 * density), marker.position(), bitmap -> {
                        if (viewBinding == null) {
                            return;
                        }
                        View banner = (View) viewBinding.markerDetailMarkerRoute.getParent();
                        banner.setVisibility(bitmap != null ? View.VISIBLE : View.GONE);
                        viewBinding.markerDetailMarkerRoute.setImageBitmap(bitmap);
                    });
        });
    }
}

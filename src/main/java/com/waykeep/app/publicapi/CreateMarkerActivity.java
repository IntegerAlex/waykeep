package com.waykeep.app.publicapi;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.waykeep.app.data.models.Track;
import com.waykeep.app.services.TrackRecordingServiceConnection;
import com.waykeep.app.ui.markers.MarkerEditActivity;
import com.waykeep.app.util.IntentUtils;

/**
 * INTERNAL: only meant for clients of OSMDashboard API.
 */
public class CreateMarkerActivity extends AppCompatActivity {

    public static final String EXTRA_TRACK_ID = "track_id";
    public static final String EXTRA_LOCATION = "location";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Track.Id trackId = new Track.Id(getIntent().getLongExtra(EXTRA_TRACK_ID, -1L));
        Location location = getIntent().getParcelableExtra(EXTRA_LOCATION);
        if (!getIntent().hasExtra(EXTRA_TRACK_ID) || location == null) {
            throw new IllegalStateException("Parameter 'track_id' and/or 'location' missing or invalid.");
        }

        String requestingApp = resolveRequestingApp();

        TrackRecordingServiceConnection.execute(this, (service, self) -> {
            Intent intent = IntentUtils
                    .newIntent(this, MarkerEditActivity.class)
                    .putExtra(MarkerEditActivity.EXTRA_TRACK_ID, trackId)
                    .putExtra(MarkerEditActivity.EXTRA_LOCATION, location);
            if (requestingApp != null) {
                intent.putExtra(MarkerEditActivity.EXTRA_REQUESTING_APP, requestingApp);
            }
            startActivity(intent);
            finish();
        });
    }

    /**
     * Best-effort display name of the app that asked us to create this marker.
     * Returns null when the caller cannot be determined.
     */
    @Nullable
    private String resolveRequestingApp() {
        String packageName = getCallingPackage();
        if (packageName == null) {
            Uri referrer = getReferrer();
            if (referrer != null && "android-app".equals(referrer.getScheme())) {
                packageName = referrer.getAuthority();
            }
        }
        if (packageName == null) {
            return null;
        }

        PackageManager packageManager = getPackageManager();
        try {
            return packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            // Android 11+ package visibility can hide the caller; show what we do know.
            return packageName;
        }
    }

}

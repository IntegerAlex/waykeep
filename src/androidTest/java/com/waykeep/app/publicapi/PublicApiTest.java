package com.waykeep.app.publicapi;

import android.content.Context;
import android.content.Intent;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;
import androidx.test.rule.GrantPermissionRule;
import androidx.test.rule.ServiceTestRule;

import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.waykeep.app.R;
import com.waykeep.app.TestUtil;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.services.TrackRecordingService;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.util.IntentUtils;

@LargeTest
@RunWith(AndroidJUnit4.class)
public class PublicApiTest {

    @Rule
    public GrantPermissionRule mGrantPermissionRule = TestUtil.createGrantPermissionRule();

    @Rule
    public final ServiceTestRule mServiceRule = ServiceTestRule.withTimeout(5, TimeUnit.SECONDS);

    private final Context context = ApplicationProvider.getApplicationContext();

    //NOTE: this doesn't check if the TrackRecordingService was started in foreground.
    @Test
    public void StartStopTest() throws InterruptedException, TimeoutException {
        PreferencesUtils.setBoolean(R.string.publicapi_enabled_key, true);

        // The API start is gated on a current GNSS fix and a device has no fix indoors:
        // inject one through the (same-process) service before the intent is handled.
        TrackRecordingService service = ((TrackRecordingService.Binder) mServiceRule.bindService(
                new Intent(context, TrackRecordingService.class))).getService();
        service.injectCurrentGpsFixForTesting();

        Intent startIntent = IntentUtils.newIntent(context, StartRecording.class);
        startIntent.putExtra("TRACK_NAME", "trackName");
        startIntent.putExtra("TRACK_CATEGORY", "activityTypeLocalized");
        startIntent.putExtra("TRACK_ICON", "airplane");
        startIntent.putExtra("TRACK_DESCRIPTION", "description");
        context.startActivity(startIntent);

        Thread.sleep(5000);

        context.startActivity(IntentUtils.newIntent(context, StopRecording.class));

        List<Track> tracks = new ContentProviderUtils(context).getTracks();
        Assert.assertEquals(1, tracks.size());
        Track track = tracks.get(0);
        Assert.assertEquals("trackName", track.name());
        Assert.assertEquals("activityTypeLocalized", track.activityTypeLocalized());
        Assert.assertEquals("airplane", track.activityType().getId());
    }

    @Test
    public void StopAndWait() throws InterruptedException {
        PreferencesUtils.setBoolean(R.string.publicapi_enabled_key, true);

        context.startActivity(IntentUtils.newIntent(context, StopRecording.class));

        Thread.sleep(10000);

        //No ForegroundServiceDidNotStartInTimeException should be happening.
    }
}
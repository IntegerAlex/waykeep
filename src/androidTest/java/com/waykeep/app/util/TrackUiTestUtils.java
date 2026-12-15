package com.waykeep.app.util;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.isClickable;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static com.waykeep.app.util.ActivityTestUtils.waitForResumedActivity;
import static com.waykeep.app.util.EspressoUtils.performClick;
import static com.waykeep.app.util.EspressoUtils.performLongClick;
import static com.waykeep.app.util.EspressoUtils.waitUntilDisplayed;
import static com.waykeep.app.util.TrackRecordingServiceTestUtils.waitForRecordingState;
import static org.hamcrest.Matchers.allOf;

import android.content.Context;

import androidx.annotation.IdRes;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.waykeep.app.R;
import com.waykeep.app.TrackListActivity;
import com.waykeep.app.TrackRecordingActivity;
import com.waykeep.app.TrackStoppedActivity;
import com.waykeep.app.services.TrackRecordingService;
import com.waykeep.app.services.TrackRecordingServiceConnection;

public final class TrackUiTestUtils {

    private TrackUiTestUtils() {
    }

    public static void startRecordingFromTrackList(Duration timeout) {
        // The Start button now waits for a real GNSS fix. These tests need a recording, not the
        // start gate (covered by StartRequestPolicyTest), so start it through the service.
        startRecordingThroughService();
        waitForRecordingState(true, timeout);
        waitUntilDisplayed(withId(R.id.track_list_open_button), timeout);
        onView(withId(R.id.track_list_open_button))
                .perform(performClick());
        waitForResumedActivity(TrackRecordingActivity.class, timeout);
        waitUntilDisplayed(withId(R.id.track_recording_pause_button), timeout);
    }

    private static void startRecordingThroughService() {
        Context context = ApplicationProvider.getApplicationContext();
        AtomicReference<TrackRecordingService> serviceRef = new AtomicReference<>();
        CountDownLatch connected = new CountDownLatch(1);
        TrackRecordingServiceConnection connection = new TrackRecordingServiceConnection((service, self) -> {
            serviceRef.set(service);
            connected.countDown();
        });
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> connection.bind(context));
        try {
            if (!connected.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("Timed out binding TrackRecordingService");
            }
            TrackRecordingServiceTestUtils.startNewTrackWithFix(serviceRef.get());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while starting recording", e);
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> connection.unbind(context));
        }
    }

    public static void stopRecordingToTrackStopped(Duration timeout, @IdRes int... expectedVisibleViewIds) {
        onView(withId(R.id.track_recording_stop_button))
                .perform(performLongClick());
        waitForResumedActivity(TrackStoppedActivity.class, timeout);
        expandStoppedTrackDetails(timeout);
        onView(withId(R.id.track_edit_name)).perform(scrollTo());
        waitUntilDisplayed(withId(R.id.track_edit_name), timeout);
        for (int viewId : expectedVisibleViewIds) {
            waitUntilDisplayed(withId(viewId), timeout);
        }
        onView(withId(R.id.track_edit_name))
                .perform(closeSoftKeyboard());
    }

    /** Details are collapsed on the stopped screen; the form fields only exist once opened. */
    private static void expandStoppedTrackDetails(Duration timeout) {
        onView(withId(R.id.track_stopped_details_toggle)).perform(performClick());
        waitUntilDisplayed(withId(R.id.track_edit_name), timeout);
    }

    public static void resumeStoppedTrack(Duration timeout) {
        onView(allOf(withId(R.id.resume_button), isClickable()))
                .perform(performClick());
        waitForResumedActivity(TrackRecordingActivity.class, timeout);
        waitForRecordingState(true, timeout);
        waitUntilDisplayed(withId(R.id.track_recording_pause_button), timeout);
    }

    public static void finishStoppedTrack(Duration timeout) {
        onView(withId(R.id.finish_button))
                .perform(performClick());
        waitForResumedActivity(TrackListActivity.class, timeout);
        waitUntilDisplayed(withId(R.id.track_list), timeout);
    }

    public static void renameStoppedTrack(String name, Duration timeout) {
        expandStoppedTrackDetails(timeout);
        waitUntilDisplayed(withId(R.id.track_edit_name), timeout);
        onView(withId(R.id.track_edit_name))
                .perform(scrollTo(), replaceText(name), closeSoftKeyboard());
    }
}

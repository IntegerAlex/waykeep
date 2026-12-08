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

import androidx.annotation.IdRes;

import java.time.Duration;

import com.waykeep.app.R;
import com.waykeep.app.TrackListActivity;
import com.waykeep.app.TrackRecordingActivity;
import com.waykeep.app.TrackStoppedActivity;

public final class TrackUiTestUtils {

    private TrackUiTestUtils() {
    }

    public static void startRecordingFromTrackList(Duration timeout) {
        onView(withId(R.id.track_list_fab_action))
                .perform(performClick());
        waitForResumedActivity(TrackRecordingActivity.class, timeout);
        waitForRecordingState(true, timeout);
        waitUntilDisplayed(withId(R.id.track_recording_pause_button), timeout);
    }

    public static void stopRecordingToTrackStopped(Duration timeout, @IdRes int... expectedVisibleViewIds) {
        onView(withId(R.id.track_recording_stop_button))
                .perform(performLongClick());
        waitForResumedActivity(TrackStoppedActivity.class, timeout);
        onView(withId(R.id.track_edit_name)).perform(scrollTo());
        waitUntilDisplayed(withId(R.id.track_edit_name), timeout);
        for (int viewId : expectedVisibleViewIds) {
            waitUntilDisplayed(withId(viewId), timeout);
        }
        onView(withId(R.id.track_edit_name))
                .perform(closeSoftKeyboard());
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
        waitUntilDisplayed(withId(R.id.track_edit_name), timeout);
        onView(withId(R.id.track_edit_name))
                .perform(scrollTo(), replaceText(name), closeSoftKeyboard());
    }
}

package com.waykeep.app;


import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.RootMatchers.isPlatformPopup;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static com.waykeep.app.util.EspressoUtils.performClick;
import static com.waykeep.app.util.EspressoUtils.performClickOnAncestor;
import static com.waykeep.app.util.EspressoUtils.waitUntilDisplayed;
import static com.waykeep.app.util.EspressoUtils.waitUntilDisplayedInRoot;
import static com.waykeep.app.util.TestEnvironmentUtils.resetTrackRecordingServiceAndDeleteTracks;
import static com.waykeep.app.util.TrackUiTestUtils.startRecordingFromTrackList;
import static com.waykeep.app.util.TrackUiTestUtils.stopRecordingToTrackStopped;
import static org.hamcrest.Matchers.allOf;

import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;
import androidx.test.rule.GrantPermissionRule;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.Duration;
import java.util.Locale;

@LargeTest
@RunWith(AndroidJUnit4.class)
public class EspressoEditTrackRecordingTest {

    private static final Duration UI_TIMEOUT = Duration.ofSeconds(10);

    @Rule
    public final LocaleRule mLocaleRule = new LocaleRule(Locale.ENGLISH);

    @Rule
    public ActivityScenarioRule<TrackListActivity> mActivityTestRule = new ActivityScenarioRule<>(TrackListActivity.class);

    @Rule
    public GrantPermissionRule mGrantPermissionRule = TestUtil.createGrantPermissionRule();

    @Before
    public void setUp() {
        resetTrackRecordingServiceAndDeleteTracks();
    }

    @LargeTest
    @Test
    public void espressoEditTrackRecordingTest() {
        startRecordingFromTrackList(UI_TIMEOUT);
        {
            // TrackRecordingActivity

            // The lap action must stay visible in the bottom bar while recording.
            waitUntilDisplayed(withId(R.id.track_detail_lap_button), UI_TIMEOUT);
            onView(withId(R.id.track_detail_lap_button)).check(matches(isDisplayed()));

            // open the actions sheet and edit the track
            onView(withId(R.id.recording_more_button)).perform(performClick());
            // The sheet is a BottomSheetDialog: its views live in a dialog window, not in the
            // activity's decor view.
            waitUntilDisplayedInRoot(withId(R.id.sheet_edit), isDialog(), UI_TIMEOUT);
            onView(withId(R.id.sheet_edit)).inRoot(isDialog()).perform(performClick());
            waitUntilDisplayed(withId(R.id.track_edit_name), UI_TIMEOUT);

            // change name for "New Name"
            onView(withId(R.id.track_edit_name))
                    .perform(scrollTo(), replaceText("New Name"));

            onView(allOf(withId(R.id.track_edit_name), withText("New Name"), isDisplayed()))
                    .perform(closeSoftKeyboard());

            // save edition
            onView(withId(R.id.track_edit_save))
                    .perform(performClick());
            waitUntilDisplayed(withId(R.id.track_recording_pause_button), UI_TIMEOUT);

            // stop;
            stopRecordingToTrackStopped(UI_TIMEOUT, R.id.resume_button, R.id.finish_button);

            // it's on track stopped activity and there are two buttons
            onView(withId(R.id.resume_button))
                    .check(matches(isDisplayed()));
            onView(withId(R.id.finish_button))
                    .check(matches(isDisplayed()));
        }
    }
}

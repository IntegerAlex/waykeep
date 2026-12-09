package com.waykeep.app.util;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static org.hamcrest.Matchers.allOf;

import android.app.Activity;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewParent;
import android.widget.AdapterView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.espresso.PerformException;
import androidx.test.espresso.Root;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.espresso.util.HumanReadables;
import androidx.test.espresso.util.TreeIterables;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.button.MaterialButtonToggleGroup;

import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

public class EspressoUtils {

    public static Matcher<View> withRecyclerViewItemCount(final int count) {
        return new TypeSafeMatcher<>() {
            @Override
            protected boolean matchesSafely(View view) {
                if (!(view instanceof RecyclerView recyclerView)) {
                    return false;
                }

                RecyclerView.Adapter<?> adapter = recyclerView.getAdapter();
                return adapter != null && adapter.getItemCount() == count;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("RecyclerView should have " + count + " items");
            }
        };
    }

    public static Matcher<View> withSelectedTab(final int index) {
        return new TypeSafeMatcher<>() {
            @Override
            protected boolean matchesSafely(View view) {
                if (!(view instanceof MaterialButtonToggleGroup group)) {
                    return false;
                }
                View button = group.getChildAt(index);
                return button != null && group.getCheckedButtonId() == button.getId();
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("MaterialButtonToggleGroup should have selected button " + index);
            }
        };
    }

    public static Matcher<View> withViewPagerCurrentItem(final int index) {
        return new TypeSafeMatcher<>() {
            @Override
            protected boolean matchesSafely(View view) {
                return view instanceof ViewPager2 viewPager2
                        && viewPager2.getCurrentItem() == index
                        && viewPager2.getScrollState() == ViewPager2.SCROLL_STATE_IDLE;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("ViewPager2 should be idle on item " + index);
            }
        };
    }

    public static void waitForResumedView(final Matcher<View> viewMatcher, final Duration timeout) {
        waitForResumedViewCondition(viewMatcher, ignored -> true, "view to match " + viewMatcher, timeout);
    }

    public static void waitUntilDisplayed(final Matcher<View> viewMatcher, final Duration timeout) {
        waitForResumedView(allOf(viewMatcher, isDisplayed()), timeout);
    }

    /**
     * Waits for a view inside a specific Espresso root, such as a dialog window. The resumed-activity
     * wait above only walks activity decor views, and a dialog (for example a BottomSheetDialog) has
     * its own window.
     */
    public static void waitUntilDisplayedInRoot(final Matcher<View> viewMatcher,
                                                final Matcher<Root> rootMatcher,
                                                final Duration timeout) {
        long deadline = SystemClock.uptimeMillis() + timeout.toMillis();
        do {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            try {
                onView(allOf(viewMatcher, isDisplayed()))
                        .inRoot(rootMatcher)
                        .check(matches(isDisplayed()));
                return;
            } catch (NoMatchingViewException ignored) {
                // The root or the view has not appeared yet.
            }
        } while (SystemClock.uptimeMillis() < deadline);

        throw new AssertionError("Timed out waiting for " + viewMatcher + " in root " + rootMatcher);
    }

    public static void waitUntilRecyclerViewItemCount(final Matcher<View> viewMatcher, final int expectedCount, final Duration timeout) {
        waitForResumedViewCondition(
                allOf(viewMatcher, isDisplayed()),
                view -> withRecyclerViewItemCount(expectedCount).matches(view),
                "RecyclerView item count to be " + expectedCount,
                timeout);
    }

    public static void waitForResumedViewCondition(final Matcher<View> viewMatcher,
                                                   final Predicate<View> condition,
                                                   final String conditionDescription,
                                                   final Duration timeout) {
        long deadline = SystemClock.uptimeMillis() + timeout.toMillis();

        do {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            AtomicBoolean matched = new AtomicBoolean(false);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)) {
                    View decorView = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
                    if (decorView == null) {
                        continue;
                    }

                    for (View child : TreeIterables.breadthFirstViewTraversal(decorView)) {
                        if (viewMatcher.matches(child) && condition.test(child)) {
                            matched.set(true);
                            return;
                        }
                    }
                }
            });

            if (matched.get()) {
                return;
            }
        } while (SystemClock.uptimeMillis() < deadline);

        throw new AssertionError("Timed out waiting for " + conditionDescription);
    }

    public static ViewAction selectTabAtIndex(final int index) {
        return new ViewAction() {
            @Override
            public String getDescription() {
                return "Selecting tab " + index + ".";
            }

            @Override
            public Matcher<View> getConstraints() {
                return allOf(isDisplayed(), isAssignableFrom(MaterialButtonToggleGroup.class));
            }

            @Override
            public void perform(UiController uiController, View view) {
                MaterialButtonToggleGroup group = (MaterialButtonToggleGroup) view;
                View button = group.getChildAt(index);
                if (button == null) {
                    throw new PerformException.Builder()
                            .withActionDescription(getDescription())
                            .withViewDescription(HumanReadables.describe(view))
                            .withCause(new IndexOutOfBoundsException("No tab at index " + index))
                            .build();
                }
                group.check(button.getId());
                uiController.loopMainThreadUntilIdle();
            }
        };
    }

    public static ViewAction performClick() {
        return new ViewAction() {
            @Override
            public String getDescription() {
                return "invoke View.performClick()";
            }

            @Override
            public Matcher<View> getConstraints() {
                return isDisplayed();
            }

            @Override
            public void perform(UiController uiController, View view) {
                if (!view.performClick()) {
                    throw new PerformException.Builder()
                            .withActionDescription(getDescription())
                            .withViewDescription(HumanReadables.describe(view))
                            .build();
                }
                uiController.loopMainThreadUntilIdle();
            }
        };
    }

    public static ViewAction performClickOnAncestor() {
        return new ViewAction() {
            @Override
            public String getDescription() {
                return "invoke performClick() on the matched view or its ancestor";
            }

            @Override
            public Matcher<View> getConstraints() {
                return isAssignableFrom(View.class);
            }

            @Override
            public void perform(UiController uiController, View view) {
                View current = view;
                while (current != null) {
                    if (current.performClick()) {
                        uiController.loopMainThreadUntilIdle();
                        return;
                    }

                    ViewParent parent = current.getParent();
                    current = parent instanceof View ? (View) parent : null;
                }

                current = view;
                while (current != null) {
                    ViewParent parent = current.getParent();
                    if (parent instanceof AdapterView<?> adapterView) {
                        int position = adapterView.getPositionForView(current);
                        if (position != AdapterView.INVALID_POSITION
                                && adapterView.performItemClick(current, position, adapterView.getAdapter().getItemId(position))) {
                            uiController.loopMainThreadUntilIdle();
                            return;
                        }
                    }

                    current = parent instanceof View ? (View) parent : null;
                }

                throw new PerformException.Builder()
                        .withActionDescription(getDescription())
                        .withViewDescription(HumanReadables.describe(view))
                        .build();
            }
        };
    }

    public static ViewAction performLongClick() {
        return new ViewAction() {
            @Override
            public String getDescription() {
                return "invoke View.performLongClick()";
            }

            @Override
            public Matcher<View> getConstraints() {
                return isDisplayed();
            }

            @Override
            public void perform(UiController uiController, View view) {
                if (!view.performLongClick()) {
                    throw new PerformException.Builder()
                            .withActionDescription(getDescription())
                            .withViewDescription(HumanReadables.describe(view))
                            .build();
                }
                uiController.loopMainThreadUntilIdle();
            }
        };
    }

    /**
     * Long-clicks the item at {@code position} in the matched RecyclerView. It targets the adapter
     * position instead of a descendant view, so the duplicate views RecyclerView keeps around
     * during item animations cannot make the matcher ambiguous.
     */
    public static ViewAction performLongClickOnRecyclerViewItemAtPosition(final int position) {
        return new ViewAction() {
            @Override
            public String getDescription() {
                return "invoke performLongClick() on the RecyclerView item at position " + position;
            }

            @Override
            public Matcher<View> getConstraints() {
                return isAssignableFrom(RecyclerView.class);
            }

            @Override
            public void perform(UiController uiController, View view) {
                RecyclerView recyclerView = (RecyclerView) view;
                recyclerView.scrollToPosition(position);
                uiController.loopMainThreadUntilIdle();

                RecyclerView.ViewHolder holder = recyclerView.findViewHolderForAdapterPosition(position);
                if (holder == null || !holder.itemView.performLongClick()) {
                    throw new PerformException.Builder()
                            .withActionDescription(getDescription())
                            .withViewDescription(HumanReadables.describe(view))
                            .build();
                }
                uiController.loopMainThreadUntilIdle();
            }
        };
    }

    public static ViewAction performLongClickOnAncestor() {
        return new ViewAction() {
            @Override
            public String getDescription() {
                return "invoke performLongClick() on the matched view or its ancestor";
            }

            @Override
            public Matcher<View> getConstraints() {
                return isDisplayed();
            }

            @Override
            public void perform(UiController uiController, View view) {
                View current = view;
                while (current != null) {
                    if (current.performLongClick()) {
                        uiController.loopMainThreadUntilIdle();
                        return;
                    }

                    ViewParent parent = current.getParent();
                    current = parent instanceof View ? (View) parent : null;
                }

                throw new PerformException.Builder()
                        .withActionDescription(getDescription())
                        .withViewDescription(HumanReadables.describe(view))
                        .build();
            }
        };
    }

}

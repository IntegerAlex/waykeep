package com.waykeep.app.ui.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.Configuration;
import android.text.Layout;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.waykeep.app.R;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Renders the actual compact RemoteViews layout on a device at large font scales.
 * The launcher hides its widget picker on the test device, so this is the device-side
 * proof that the period, total, goal and streak still fit the fixed 2x2 footprint.
 */
@RunWith(AndroidJUnit4.class)
public class GoalWidgetCompactRenderTest {

    @Test
    public void compactLayoutShowsAllMeaningWithoutClippingAtOneAndHalfTimesFont() {
        assertCompactFits(1.5f);
    }

    @Test
    public void compactLayoutShowsAllMeaningWithoutClippingAtTwoTimesFont() {
        assertCompactFits(2.0f);
    }

    @Test
    public void layoutSwitchUsesCompactAtLargeTextOnly() {
        assertFalse(WidgetLayoutPolicy.usesCompact(1.0f));
        assertFalse(WidgetLayoutPolicy.usesCompact(1.3f));
        assertTrue(WidgetLayoutPolicy.usesCompact(1.5f));
        assertTrue(WidgetLayoutPolicy.usesCompact(2.0f));
    }

    private static void assertCompactFits(float fontScale) {
        Context base = ApplicationProvider.getApplicationContext();
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.fontScale = fontScale;
        Context scaled = base.createConfigurationContext(config);

        RemoteViews views = new RemoteViews(base.getPackageName(), R.layout.widget_goal_compact);
        views.setTextViewText(R.id.widget_goal_label, "Last 7 days · all activities");
        views.setTextViewText(R.id.widget_goal_distance, "999.99 km");
        views.setTextViewText(R.id.widget_goal_percent, "100% of 99.9 km");
        views.setTextViewText(R.id.widget_goal_streak, "12 active weeks in a row");

        View root = views.apply(scaled, new LinearLayout(scaled));
        assertNotNull("compact widget must inflate", root);

        int size = Math.round(160 * scaled.getResources().getDisplayMetrics().density);
        root.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());

        int[] meaningIds = {R.id.widget_goal_label, R.id.widget_goal_distance,
                R.id.widget_goal_percent, R.id.widget_goal_streak};
        for (int id : meaningIds) {
            TextView text = root.findViewById(id);
            assertNotNull("widget must contain " + id, text);
            assertEquals("meaning must stay visible at font scale " + fontScale,
                    View.VISIBLE, text.getVisibility());
            assertTrue("meaning must be populated", text.getText().length() > 0);
            assertTrue("text must not clip at font scale " + fontScale + ": " + id, fits(text));
        }
        assertNotNull("goal must keep its progress bar", root.findViewById(R.id.widget_goal_bar));
    }

    private static boolean fits(TextView text) {
        Layout layout = text.getLayout();
        if (layout == null) {
            return false;
        }
        int width = text.getWidth() - text.getTotalPaddingLeft() - text.getTotalPaddingRight();
        for (int line = 0; line < layout.getLineCount(); line++) {
            if (layout.getLineRight(line) > width + 1) {
                return false;
            }
        }
        return true;
    }
}

package com.waykeep.app.ui.widget;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The fixed 2x2 widget must switch to a compact layout before large text clips. */
public class WidgetLayoutPolicyTest {

    @Test
    public void normalTextUsesTheFullLayout() {
        assertFalse(WidgetLayoutPolicy.usesCompact(1.0f));
        assertFalse(WidgetLayoutPolicy.usesCompact(1.3f));
    }

    @Test
    public void largeTextUsesTheCompactLayout() {
        assertTrue(WidgetLayoutPolicy.usesCompact(1.5f));
        assertTrue(WidgetLayoutPolicy.usesCompact(2.0f));
    }
}

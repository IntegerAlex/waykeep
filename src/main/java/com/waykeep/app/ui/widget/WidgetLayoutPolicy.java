package com.waykeep.app.ui.widget;

/** Picks the 2x2 widget layout that still fits when the user scales text up. */
public final class WidgetLayoutPolicy {

    private static final float COMPACT_FROM_FONT_SCALE = 1.5f;

    private WidgetLayoutPolicy() {
    }

    public static boolean usesCompact(float fontScale) {
        return fontScale >= COMPACT_FROM_FONT_SCALE;
    }
}

package com.waykeep.app;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TrackListStartHeroTest {

    @Test
    public void pressScalesDownAndSnapsWhenDisabled() {
        assertEquals(0.96f, TrackListActivity.startPressScale(true), 0.001f);
        assertEquals(1f, TrackListActivity.startPressScale(false), 0.001f);
        assertEquals(150L, TrackListActivity.startPressDurationMs(false));
        assertEquals(0L, TrackListActivity.startPressDurationMs(true));
    }

    @Test
    public void startActionIsGreyWhileLocatingAndRedWhenReady() {
        assertEquals(com.waykeep.app.R.color.light_gray,
                TrackListActivity.startActionBackgroundRes(true));
        assertEquals(com.waykeep.app.R.color.red_dark,
                TrackListActivity.startActionBackgroundRes(false));
        assertEquals(android.graphics.Color.BLACK,
                TrackListActivity.startActionForegroundRes(true));
        assertEquals(android.graphics.Color.WHITE,
                TrackListActivity.startActionForegroundRes(false));
    }
}

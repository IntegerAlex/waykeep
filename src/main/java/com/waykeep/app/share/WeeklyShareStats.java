package com.waykeep.app.share;

/** Shape of the weekly share card; the values come from the same rolling seven-day summary as Home. */
public final class WeeklyShareStats {

    private WeeklyShareStats() {
    }

    public static int cardCount(boolean hasGoal) {
        return hasGoal ? 3 : 2;
    }
}

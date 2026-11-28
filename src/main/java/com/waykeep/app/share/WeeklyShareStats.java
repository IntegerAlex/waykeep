package com.waykeep.app.share;

import android.content.Context;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

import com.waykeep.app.R;
import com.waykeep.app.data.insights.InsightSummary;
import com.waykeep.app.data.models.DistanceFormatter;

/** Shape of the weekly share card; the values come from the same rolling seven-day summary as Home. */
public final class WeeklyShareStats {

    private WeeklyShareStats() {
    }

    public static int cardCount(boolean hasGoal) {
        return hasGoal ? 3 : 2;
    }

    public static List<TrackShareImageGenerator.StatCard> build(@NonNull Context context,
                                                                @NonNull InsightSummary summary,
                                                                @NonNull DistanceFormatter formatter) {
        List<TrackShareImageGenerator.StatCard> cards = new ArrayList<>(cardCount(summary.hasGoal()));
        cards.add(new TrackShareImageGenerator.StatCard(
                formatter.formatDistance(summary.sevenDayDistance()), context.getString(R.string.stats_distance)));
        if (summary.hasGoal()) {
            cards.add(new TrackShareImageGenerator.StatCard(
                    formatter.formatDistance(summary.weeklyGoal()), context.getString(R.string.share_weekly_goal)));
        }
        cards.add(new TrackShareImageGenerator.StatCard(
                Integer.toString(summary.weeklyStreak().consecutiveWeeks()),
                context.getString(R.string.share_weekly_streak)));
        return cards;
    }
}

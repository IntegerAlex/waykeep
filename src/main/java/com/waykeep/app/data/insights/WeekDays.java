package com.waykeep.app.data.insights;

import androidx.annotation.NonNull;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.waykeep.app.data.TrackListIterator;
import com.waykeep.app.data.models.Distance;

/**
 * Daily distance buckets for the home week profile.
 *
 * <p>Uses the same rolling seven-day window as {@link RollingLoad}: a track counts when its
 * start time is not before {@code now - 7 days}. The window is then split into calendar days
 * in the user's zone, index 0 being today and index 6 six days ago. The sliver of the window
 * that falls on the calendar day before that is folded into the oldest bucket, so the seven
 * buckets always add up to {@link RollingLoad#sevenDayDistance()}.</p>
 */
public record WeekDays(@NonNull double[] metersByDay, @NonNull LocalDate today) {

    public static final int DAYS = 7;

    @NonNull
    public static WeekDays compute(@NonNull List<TrackListIterator.Item> tracks, @NonNull Instant now,
                                   @NonNull ZoneId zone) {
        double[] meters = new double[DAYS];
        Instant windowStart = now.minus(Duration.ofDays(7));
        LocalDate today = now.atZone(zone).toLocalDate();
        for (TrackListIterator.Item track : tracks) {
            Instant start = track.startTime();
            if (start == null || start.isAfter(now) || start.isBefore(windowStart)) {
                continue;
            }
            Distance distance = track.totalDistance();
            if (distance == null || distance.isInvalid()) {
                continue;
            }
            long daysAgo = ChronoUnit.DAYS.between(start.atZone(zone).toLocalDate(), today);
            int index = (int) Math.max(0, Math.min(DAYS - 1, daysAgo));
            meters[index] += distance.toM();
        }
        return new WeekDays(meters, today);
    }

    /** Number of days in the window with at least one track. */
    public int activeDays() {
        int active = 0;
        for (double meters : metersByDay) {
            if (meters > 0) {
                active++;
            }
        }
        return active;
    }
}

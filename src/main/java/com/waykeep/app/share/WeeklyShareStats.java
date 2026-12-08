package com.waykeep.app.share;

import androidx.annotation.NonNull;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import com.waykeep.app.data.models.Distance;

/**
 * Buckets the last seven calendar days (today last) for the weekly share card.
 *
 * <p>Pure JVM so the bucketing can be unit tested without an Android {@code Context}; the
 * renderer turns these values into text and pixels.</p>
 */
public final class WeeklyShareStats {

    public static final int DAYS = 7;

    public record Sample(@NonNull Instant startTime, @NonNull Distance distance,
                         @NonNull Duration movingTime) {
    }

    public record Day(@NonNull LocalDate date, @NonNull Distance distance) {
    }

    public record Week(@NonNull List<Day> days, @NonNull Duration movingTime, int activityCount) {

        public int activeDays() {
            int active = 0;
            for (Day day : days) {
                if (!day.distance().isZero()) {
                    active++;
                }
            }
            return active;
        }
    }

    private WeeklyShareStats() {
    }

    @NonNull
    public static Week compute(@NonNull List<Sample> samples, @NonNull Instant now, @NonNull ZoneId zone) {
        LocalDate first = now.atZone(zone).toLocalDate().minusDays(DAYS - 1);
        double[] meters = new double[DAYS];
        Duration moving = Duration.ZERO;
        int activities = 0;
        for (Sample sample : samples) {
            LocalDate date = sample.startTime().atZone(zone).toLocalDate();
            int index = (int) (date.toEpochDay() - first.toEpochDay());
            if (index < 0 || index >= DAYS || sample.distance().isInvalid()) {
                continue;
            }
            meters[index] += Math.max(0, sample.distance().toM());
            moving = moving.plus(sample.movingTime());
            activities++;
        }
        List<Day> days = new ArrayList<>(DAYS);
        for (int i = 0; i < DAYS; i++) {
            days.add(new Day(first.plusDays(i), Distance.of(meters[i])));
        }
        return new Week(List.copyOf(days), moving, activities);
    }
}

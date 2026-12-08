package com.waykeep.app.share;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.waykeep.app.data.models.Distance;

public class WeeklyShareStatsTest {

    private static final ZoneId ZONE = ZoneId.of("UTC");

    private static WeeklyShareStats.Sample sample(String day, double meters, long movingSeconds) {
        return new WeeklyShareStats.Sample(
                LocalDate.parse(day).atStartOfDay(ZONE).toInstant(),
                Distance.of(meters),
                Duration.ofSeconds(movingSeconds));
    }

    @Test
    public void bucketsByCalendarDayAndIgnoresOlderTracks() {
        Instant now = LocalDate.parse("2026-12-08").atTime(12, 0).atZone(ZONE).toInstant();

        WeeklyShareStats.Week week = WeeklyShareStats.compute(List.of(
                sample("2026-12-08", 2000, 600),
                sample("2026-12-08", 1000, 300),
                sample("2026-12-06", 5000, 1200),
                sample("2026-12-01", 9999, 9999)), now, ZONE);

        assertEquals(WeeklyShareStats.DAYS, week.days().size());
        assertEquals(LocalDate.parse("2026-12-02"), week.days().get(0).date());
        assertEquals(LocalDate.parse("2026-12-08"), week.days().get(6).date());
        assertEquals(3000, week.days().get(6).distance().toM(), 0.001);
        assertEquals(5000, week.days().get(4).distance().toM(), 0.001);
        assertEquals(0, week.days().get(0).distance().toM(), 0.001);
        assertEquals(2, week.activeDays());
        assertEquals(3, week.activityCount());
        assertEquals(Duration.ofSeconds(2100), week.movingTime());
    }

    @Test
    public void aGapWeekHasSevenEmptyDays() {
        Instant now = LocalDate.parse("2026-12-08").atTime(12, 0).atZone(ZONE).toInstant();

        WeeklyShareStats.Week week = WeeklyShareStats.compute(List.of(), now, ZONE);

        assertEquals(0, week.activeDays());
        assertEquals(Duration.ZERO, week.movingTime());
        for (WeeklyShareStats.Day day : week.days()) {
            assertTrue(day.distance().isZero());
        }
    }
}

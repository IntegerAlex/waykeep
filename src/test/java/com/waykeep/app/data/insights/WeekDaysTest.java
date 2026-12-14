package com.waykeep.app.data.insights;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import com.waykeep.app.data.TrackListIterator;
import com.waykeep.app.data.models.ActivityType;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.Track;

public class WeekDaysTest {

    private static final Instant NOW = Instant.parse("2026-11-07T12:00:00Z");
    private static final ZoneId ZONE = ZoneOffset.UTC;

    @Test
    public void emptyHistoryHasNoActiveDays() {
        WeekDays days = WeekDays.compute(List.of(), NOW, ZONE);

        assertEquals(0, days.activeDays());
        assertEquals(LocalDate.parse("2026-11-07"), days.today());
        for (double meters : days.metersByDay()) {
            assertEquals(0, meters, 0.001);
        }
    }

    @Test
    public void todayLandsInFirstBucket() {
        WeekDays days = WeekDays.compute(List.of(track(1, NOW.minus(Duration.ofHours(2)), 5)), NOW, ZONE);

        assertEquals(5_000, days.metersByDay()[0], 0.001);
        assertEquals(1, days.activeDays());
    }

    @Test
    public void yesterdayLandsInSecondBucket() {
        WeekDays days = WeekDays.compute(List.of(track(1, NOW.minus(Duration.ofDays(1)), 5)), NOW, ZONE);

        assertEquals(5_000, days.metersByDay()[1], 0.001);
    }

    @Test
    public void severalTracksOnOneDayAreSummed() {
        WeekDays days = WeekDays.compute(List.of(
                track(1, NOW.minus(Duration.ofHours(1)), 3),
                track(2, NOW.minus(Duration.ofHours(4)), 4)
        ), NOW, ZONE);

        assertEquals(7_000, days.metersByDay()[0], 0.001);
        assertEquals(1, days.activeDays());
    }

    @Test
    public void sevenDayBoundaryIsCountedInTheOldestBucket() {
        WeekDays days = WeekDays.compute(List.of(track(1, NOW.minus(Duration.ofDays(7)), 10)), NOW, ZONE);

        assertEquals(10_000, days.metersByDay()[6], 0.001);
    }

    @Test
    public void olderThanSevenDaysIsIgnored() {
        WeekDays days = WeekDays.compute(List.of(
                track(1, NOW.minus(Duration.ofDays(7)).minusSeconds(1), 10)), NOW, ZONE);

        assertEquals(0, days.activeDays());
    }

    @Test
    public void futureTrackIsIgnored() {
        WeekDays days = WeekDays.compute(List.of(track(1, NOW.plus(Duration.ofDays(1)), 10)), NOW, ZONE);

        assertEquals(0, days.activeDays());
    }

    @Test
    public void invalidDistanceIsIgnored() {
        WeekDays days = WeekDays.compute(List.of(track(1, NOW, Double.NaN)), NOW, ZONE);

        assertEquals(0, days.activeDays());
    }

    @Test
    public void trackWithoutStartTimeIsIgnored() {
        WeekDays days = WeekDays.compute(List.of(track(1, null, 10)), NOW, ZONE);

        assertEquals(0, days.activeDays());
    }

    @Test
    public void bucketsFollowTheLocalCalendarDay() {
        // 23:30 UTC yesterday is already today in a +02:00 zone.
        WeekDays days = WeekDays.compute(List.of(
                track(1, Instant.parse("2026-11-06T23:30:00Z"), 5)), NOW, ZoneOffset.ofHours(2));

        assertEquals(5_000, days.metersByDay()[0], 0.001);
    }

    @Test
    public void bucketsAddUpToTheRollingSevenDayDistance() {
        List<TrackListIterator.Item> tracks = List.of(
                track(1, NOW.minus(Duration.ofHours(3)), 6),
                track(2, NOW.minus(Duration.ofDays(2)), 4),
                track(3, NOW.minus(Duration.ofDays(6)), 8),
                track(4, NOW.minus(Duration.ofDays(7)), 2),
                track(5, NOW.minus(Duration.ofDays(9)), 100));

        WeekDays days = WeekDays.compute(tracks, NOW, ZONE);
        RollingLoad load = RollingLoad.compute(tracks, NOW);
        double sum = 0;
        for (double meters : days.metersByDay()) {
            sum += meters;
        }

        assertEquals(load.sevenDayDistance().toM(), sum, 0.001);
    }

    private static TrackListIterator.Item track(long id, Instant startTime, double distanceKm) {
        return new TrackListIterator.Item(
                new Track.Id(id),
                "Track " + id,
                "",
                ActivityType.UNKNOWN,
                "",
                startTime,
                ZoneOffset.UTC,
                Duration.ZERO,
                Duration.ZERO,
                Distance.ofKilometer(distanceKm),
                null,
                0
        );
    }
}

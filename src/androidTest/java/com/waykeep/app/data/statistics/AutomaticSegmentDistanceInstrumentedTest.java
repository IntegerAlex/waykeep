package com.waykeep.app.data.statistics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import java.time.Instant;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.Position;
import com.waykeep.app.data.models.Speed;
import com.waykeep.app.data.models.TrackPoint;
import com.waykeep.app.settings.PreferencesUtils;

/**
 * End-to-end proof on a device: an automatic segment break must not absorb the bad hop into
 * the activity distance. JVM unit tests cannot call android.location.Location.distanceTo().
 */
@RunWith(AndroidJUnit4.class)
public class AutomaticSegmentDistanceInstrumentedTest {

    private static final Instant START = Instant.parse("2026-11-30T01:53:53Z");

    @Before
    public void initPreferences() {
        PreferencesUtils.initPreferences(ApplicationProvider.getApplicationContext());
    }

    @Test
    public void bogusColdStartHopIsNotAddedToTheDistance() {
        TrackStatisticsUpdater updater = new TrackStatisticsUpdater(
                point(START, 18.55000, 73.90191, TrackPoint.Type.TRACKPOINT));
        // The 2026-11-30 track: 154 m in 3 s after a coarse network start.
        updater.addTrackPoint(point(START.plusSeconds(3), 18.550333, 73.901838,
                TrackPoint.Type.SEGMENT_START_AUTOMATIC));

        assertEquals(0.0, updater.getTrackStatistics().totalDistance().toM(), 1.0);
    }

    @Test
    public void movementAfterTheBreakStillCounts() {
        TrackStatisticsUpdater updater = new TrackStatisticsUpdater(
                point(START, 18.55000, 73.90191, TrackPoint.Type.TRACKPOINT));
        updater.addTrackPoint(point(START.plusSeconds(3), 18.550333, 73.901838,
                TrackPoint.Type.SEGMENT_START_AUTOMATIC));
        updater.addTrackPoint(point(START.plusSeconds(5), 18.550423, 73.901838,
                TrackPoint.Type.TRACKPOINT));

        double distance = updater.getTrackStatistics().totalDistance().toM();
        assertTrue("only the ~10 m after the break should count, got " + distance,
                distance > 8 && distance < 12);
    }

    @Test
    public void aNormalRunningSegmentStillCountsDistance() {
        TrackStatisticsUpdater updater = new TrackStatisticsUpdater(
                point(START, 18.55000, 73.90191, TrackPoint.Type.TRACKPOINT));
        updater.addTrackPoint(point(START.plusSeconds(3), 18.55009, 73.90191,
                TrackPoint.Type.TRACKPOINT));

        assertTrue(updater.getTrackStatistics().totalDistance().greaterThan(Distance.of(8)));
    }

    private static TrackPoint point(Instant time, double latitude, double longitude, TrackPoint.Type type) {
        Position position = new Position(time, latitude, longitude, Distance.of(10), null, null, null, Speed.of(1.4));
        return new TrackPoint(type, position);
    }
}

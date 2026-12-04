package com.waykeep.app.share;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.waykeep.app.data.models.AltitudeExtremities;
import com.waykeep.app.data.models.AltitudeGainLoss;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.HeartRate;
import com.waykeep.app.data.models.HeartRateZones;
import com.waykeep.app.data.models.Position;
import com.waykeep.app.data.models.Power;
import com.waykeep.app.data.models.Speed;
import com.waykeep.app.data.models.Statistics;
import com.waykeep.app.data.models.TrackPoint;
import com.waykeep.app.settings.UnitSystem;

import org.junit.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * The AI payload is only useful if it already contains the facts the prompt asks about:
 * pace, splits and heart-rate zones, in the unit system the user picked.
 */
public class ShareAiPayloadTest {

    private static final Instant START = Instant.parse("2026-12-01T06:00:00Z");

    private static Statistics statistics() {
        return new Statistics(
                START,
                START.plusSeconds(1800),
                Duration.ofSeconds(1800),
                Duration.ofSeconds(1680),
                Distance.ofKilometer(5.0),
                Speed.ofKMH(15),
                new AltitudeExtremities(500, 560),
                new AltitudeGainLoss(60, 40),
                HeartRate.of(150),
                Power.of(200));
    }

    private static List<TrackPoint> points() {
        List<TrackPoint> points = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            points.add(new TrackPoint(
                    null,
                    i == 0 ? TrackPoint.Type.SEGMENT_START_MANUAL : TrackPoint.Type.TRACKPOINT,
                    Position.of(START.plusSeconds(10L * i)),
                    // Explicit sensor distance keeps the split math independent of
                    // android.location.Location, which is a stub on the JVM.
                    i == 0 ? Distance.ZERO : Distance.of(30),
                    HeartRate.of(150),
                    null,
                    null,
                    null,
                    null));
        }
        return points;
    }

    private static String format(UnitSystem unitSystem) {
        return ShareUtils.formatAiAnalysis(
                "Analyze this activity (Running): overall pace and splits.",
                "Morning run",
                "Running",
                statistics(),
                points(),
                unitSystem,
                new HeartRateZones(HeartRate.of(200)));
    }

    @Test
    public void metricPayloadUsesKilometresAndPrecomputedZones() {
        String text = format(UnitSystem.METRIC);

        assertTrue(text.contains("- distance: 5.00 km"));
        assertTrue(text.contains("- moving pace: 5:36 /km"));
        assertTrue(text.contains("- elevation gain: 60.00 m"));
        assertTrue(text.contains("- maximum heart rate: 150 bpm"));
        // 50 gaps of 10 s at 150 of 200 bpm puts 500 s in zone 3.
        assertTrue(text.contains("- time in heart-rate zones: z1 0:00, z2 0:00, z3 8:20, z4 0:00, z5 0:00"));
        assertTrue(text.contains("- average power: 200 W"));
        assertTrue(text.contains("Splits (1 km each):"));
        assertTrue(text.contains("5:33 /km"));
        assertTrue(text.startsWith("Analyze this activity (Running)"));
    }

    @Test
    public void imperialPayloadConvertsDistancePaceAndElevation() {
        String text = format(UnitSystem.IMPERIAL_FEET);

        assertTrue(text.contains("- distance: 3.11 mi"));
        assertTrue(text.contains(" /mi"));
        assertTrue(text.contains("- elevation gain: 196.85 ft"));
        assertFalse(text.contains(" km"));
    }
}

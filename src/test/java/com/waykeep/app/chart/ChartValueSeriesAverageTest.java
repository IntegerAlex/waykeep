package com.waykeep.app.chart;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.List;

/**
 * The caption's pace average. Pace is time per distance and the samples are spaced in time, so
 * the honest overall pace is total time over total distance — the harmonic mean of the samples.
 * The arithmetic mean of pace samples weights a slow kilometre like a fast one and therefore
 * reads slower than the track actually was.
 */
public class ChartValueSeriesAverageTest {

    @Test
    public void harmonicMeanIsTotalTimeOverTotalDistance() {
        // 2 min: 1 min at 4:00/km (0.25 km) then 1 min at 8:00/km (0.125 km).
        // Total 2 min over 0.375 km = 5:20/km, not the 6:00 the arithmetic mean would suggest.
        assertEquals(16d / 3d, ChartValueSeries.harmonicMean(List.of(4d, 8d)), 0.0001);
    }

    @Test
    public void fourSamplesMatchTheirDistanceWeightedTruth() {
        // 4 min over 0.625 km = 6.4 min/km. The arithmetic mean of (4,8,8,8) is 7.0 — too slow.
        assertEquals(6.4, ChartValueSeries.harmonicMean(List.of(4d, 8d, 8d, 8d)), 0.0001);
    }

    @Test
    public void neverReadsFasterThanTheArithmeticMean() {
        // Jensen's inequality: harmonic <= arithmetic, so the caption cannot flatter the track.
        List<Double> samples = List.of(4d, 5.5d, 8d, 12d);
        double harmonic = ChartValueSeries.harmonicMean(samples);
        double arithmetic = samples.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        org.junit.Assert.assertTrue(harmonic <= arithmetic);
    }

    @Test
    public void emptySamplesAverageToZero() {
        assertEquals(0d, ChartValueSeries.harmonicMean(List.of()), 0.0);
        assertEquals(0d, ChartValueSeries.harmonicMean(List.of(0d, -1d)), 0.0);
    }

    @Test
    public void singleSampleIsItself() {
        assertEquals(6.5, ChartValueSeries.harmonicMean(List.of(6.5d)), 0.0001);
    }
}

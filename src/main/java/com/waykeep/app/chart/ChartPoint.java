package com.waykeep.app.chart;

import androidx.annotation.NonNull;

import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.Speed;
import com.waykeep.app.data.models.Statistics;
import com.waykeep.app.data.models.TrackPoint;
import com.waykeep.app.settings.UnitSystem;

public record ChartPoint(
        //X-axis: both are kept so the chart can switch between time and distance without reloading.
        double time,
        double distance,

        //Y-axis. Speed and pace are kept twice: the raw sample, which is what the inspection
        //tooltip must show, and a short rolling average, which is what the line plots.
        Double altitude,
        Double speed,
        Double pace,
        Double smoothedSpeed,
        Double smoothedPace,
        Double heartRate,
        Double cadence,
        Double power
) {

    /**
     * The X value for the requested axis.
     */
    public double x(boolean chartByDistance) {
        return chartByDistance ? distance : time;
    }

    public static ChartPoint create(@NonNull Statistics trackStatistics, @NonNull TrackPoint trackPoint, Speed smoothedSpeed, UnitSystem unitSystem) {
        Speed rawSpeed = trackPoint.position().speed();
        return new ChartPoint(
                trackStatistics.totalDuration().toMillis(),
                trackStatistics.totalDistance().toKM_Miles(unitSystem),
                trackPoint.position().hasAltitude()
                        ? Distance.of(trackPoint.position().altitude().toM()).toM_FT(unitSystem)
                        : null,
                rawSpeed != null ? rawSpeed.to(unitSystem) : null,
                // Pace is undefined at zero speed; a stop is a gap, not a 0:00 pace.
                rawSpeed != null && !rawSpeed.isZero()
                        ? rawSpeed.toPace(unitSystem).toSeconds() / 60d
                        : null,
                smoothedSpeed != null ? smoothedSpeed.to(unitSystem) : null,
                // A stop breaks the line even while the average is still catching up: pace at a
                // standstill is not "very slow", it is undefined.
                smoothedSpeed != null && !smoothedSpeed.isZero()
                        && rawSpeed != null && !rawSpeed.isZero()
                        ? smoothedSpeed.toPace(unitSystem).toSeconds() / 60d
                        : null,
                trackPoint.heartRate() != null
                        ? (double) trackPoint.heartRate().getBPM()
                        : null,
                trackPoint.cadence() != null
                        ? (double) trackPoint.cadence().getRPM()
                        : null,
                trackPoint.power() != null
                        ? (double) trackPoint.power().getW()
                        : null
        );
    }
}

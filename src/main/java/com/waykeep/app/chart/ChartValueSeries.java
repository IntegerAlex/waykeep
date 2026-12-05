/*
 * Copyright 2009 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */

package com.waykeep.app.chart;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.Paint.Style;
import android.graphics.Path;
import android.graphics.Shader;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

import com.waykeep.app.settings.UnitSystem;
import com.waykeep.app.data.statistics.ExtremityMonitor;
import com.waykeep.app.data.statistics.Percentile;
import com.waykeep.app.ui.util.ThemeUtils;

/**
 * This class encapsulates the meta data for one series of the chart values.
 *
 * @author Sandor Dornbush
 */
abstract class ChartValueSeries {

    /** Line weight of the plotted series, in density-independent pixels. */
    private static final float STROKE_WIDTH_DP = 2.5f;

    private final int absoluteMin;
    private final int absoluteMax;
    private final int[] intervalValues;
    private final int metricTitleId;
    private final int imperialTitleId;
    private final int nauticalTitleId;
    private final Paint fillPaint;
    private final Paint strokePaint;
    private final Paint markerPaint;
    private static final int MIN_PERCENTILE_SAMPLES = 20;
    private static final double PERCENTILE_LOW = 0.05;
    private static final double PERCENTILE_HIGH = 0.95;

    private final ExtremityMonitor extremityMonitor = new ExtremityMonitor();
    private final List<Double> values = new ArrayList<>();
    private final NumberFormat numberFormat = NumberFormat.getIntegerInstance();
    private final Path path = new Path();
    private final Path strokePath = new Path();

    private int gradientTop = Integer.MIN_VALUE;
    private int gradientBottom = Integer.MIN_VALUE;

    private int interval = 1;
    private int minMarkerValue = 0;
    private int maxMarkerValue = interval * ChartView.Y_AXIS_INTERVALS;
    private boolean enabled = true;
    private boolean percentileScale = false;
    private float lastX;
    private float lastY;
    private boolean hasLastPoint;

    ChartValueSeries(Context context, int absoluteMin, int absoluteMax, int[] intervalValues, int metricTitleId, int imperialTitleId, int nauticalTitleId, int fillColor, int strokeColor, int fontSizeSmall) {
        float density = context.getResources().getDisplayMetrics().density;
        this.absoluteMin = absoluteMin;
        this.absoluteMax = absoluteMax;
        this.intervalValues = intervalValues;
        this.metricTitleId = metricTitleId;
        this.imperialTitleId = imperialTitleId;
        this.nauticalTitleId = nauticalTitleId;

        fillPaint = new Paint();
        fillPaint.setStyle(Style.FILL);
        fillPaint.setColor(ContextCompat.getColor(context, fillColor));
        fillPaint.setAntiAlias(true);

        strokePaint = new Paint();
        strokePaint.setStyle(Style.STROKE);
        strokePaint.setColor(ContextCompat.getColor(context, strokeColor));
        strokePaint.setAntiAlias(true);

        // Tick labels are muted text, not series colour: the line is the emphasis, the numbers
        // are context. The same paint marks clipped outliers, deliberately quietly.
        markerPaint = new Paint();
        markerPaint.setTextSize(fontSizeSmall);
        markerPaint.setTextAlign(Align.RIGHT);
        markerPaint.setStyle(Style.FILL_AND_STROKE);
        markerPaint.setAntiAlias(true);
        int labelColor = ThemeUtils.getTextColorPrimary(context);
        markerPaint.setColor((labelColor & 0x00FFFFFF) | (0x99 << 24));

        // Set stroke paint thickness
        strokePaint.setStrokeWidth(Math.max(1f, density * STROKE_WIDTH_DP));
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
    }

    /**
     * Returns true if the series is enabled.
     */
    boolean isEnabled() {
        return enabled;
    }

    /**
     * Sets the series enabled value.
     *
     * @param enabled true to enable
     */
    void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * Uses the 5th-95th percentile for the axis bounds when enough samples exist. Intended for
     * pace and speed, where a stop or a sprint would otherwise flatten the useful band.
     */
    void setPercentileScale(boolean percentileScale) {
        this.percentileScale = percentileScale;
    }

    /**
     * Clears every sample and the axis state. Called when the chart is reset for a new track.
     */
    void reset() {
        extremityMonitor.reset();
        values.clear();
        path.rewind();
        strokePath.rewind();
        clearLastPoint();
        interval = 1;
        minMarkerValue = 0;
        maxMarkerValue = interval * ChartView.Y_AXIS_INTERVALS;
    }

    /**
     * Returns true if the series has data.
     */
    boolean hasData() {
        return extremityMonitor.hasData();
    }

    /**
     * Smallest value received for this series (before the axis clamps it).
     */
    double getDataMin() {
        return extremityMonitor.getMin();
    }

    /**
     * Largest value received for this series (before the axis clamps it).
     */
    double getDataMax() {
        return extremityMonitor.getMax();
    }

    /**
     * Mean of every sample, used for the one-line caption above the plot. Samples are equal
     * weight: the chart samples at a fixed rate, so a plain mean is the time average.
     */
    double getAverage() {
        if (values.isEmpty()) {
            return 0;
        }
        double sum = 0;
        for (double value : values) {
            sum += value;
        }
        return sum / values.size();
    }

    /**
     * Harmonic mean of every sample, i.e. total time over total distance. For pace (time per
     * distance) that is the number a runner means by "average pace": the arithmetic mean of pace
     * samples weights a slow kilometre like a fast one, but a fast kilometre contributes more
     * distance in the same time, so the arithmetic mean reads slower than the track was. Samples
     * that are not plottable (a stop has no pace) are already absent, so this is a moving average.
     */
    double getHarmonicMean() {
        return harmonicMean(values);
    }

    /**
     * {@code n / sum(1/x)} over the samples; zero when there is nothing to average.
     */
    static double harmonicMean(List<Double> samples) {
        double reciprocalSum = 0;
        int count = 0;
        for (double value : samples) {
            if (value > 0) {
                reciprocalSum += 1 / value;
                count++;
            }
        }
        return count == 0 ? 0 : count / reciprocalSum;
    }

    /**
     * Screen position of the newest drawn point, so the line can end in a dot. Set while the
     * path is rebuilt; cleared on {@link #reset()}.
     */
    void setLastPoint(float x, float y) {
        lastX = x;
        lastY = y;
        hasLastPoint = true;
    }

    void clearLastPoint() {
        hasLastPoint = false;
    }

    boolean hasLastPoint() {
        return hasLastPoint;
    }

    float getLastX() {
        return lastX;
    }

    float getLastY() {
        return lastY;
    }

    /**
     * Updates the series with a new {@link ChartPoint}.
     */
    void update(ChartPoint chartPoint) {
        if (isChartPointValid(chartPoint)) {
            Double value = extractDataFromChartPoint(chartPoint);
            if (value != null && Double.isFinite(value)) {
                extremityMonitor.update(value);
                values.add(value);
            }
        }
    }

    /**
     * True when a sample sits below the drawn axis, i.e. the chart is clipping a fast outlier.
     */
    boolean hasValuesBelowAxis() {
        return hasData() && extremityMonitor.getMin() < minMarkerValue;
    }

    /**
     * True when a sample sits above the drawn axis, i.e. the chart is clipping a slow outlier.
     */
    boolean hasValuesAboveAxis() {
        return hasData() && extremityMonitor.getMax() > maxMarkerValue;
    }

    abstract Double extractDataFromChartPoint(@NonNull ChartPoint chartPoint);

    /**
     * The value the inspection tooltip reads. Same as {@link #extractDataFromChartPoint} for
     * metrics the chart plots as recorded; speed and pace override it so the readout keeps the
     * raw sample while the line shows the smoothed one.
     */
    Double extractTooltipValue(@NonNull ChartPoint chartPoint) {
        return extractDataFromChartPoint(chartPoint);
    }

    boolean isChartPointValid(@NonNull ChartPoint chartPoint) {
        return extractDataFromChartPoint(chartPoint) != null;
    }

    protected abstract boolean drawIfChartPointHasNoData();

    /**
     * The area under the curve, closed down to the baseline so it can be filled.
     */
    Path getPath() {
        return path;
    }

    /**
     * The line itself: the data points only, never closed to the baseline. Stroking the closed
     * fill instead would draw the fill's outline — a rule along the bottom of the plot, and a
     * vertical wall down to it wherever the data breaks (a stop, or a missing sample).
     */
    Path getStrokePath() {
        return strokePath;
    }

    void drawPath(Canvas canvas, boolean shouldFillPathArea) {
        if (shouldFillPathArea) {
            canvas.drawPath(path, fillPaint);
        }
        canvas.drawPath(strokePath, strokePaint);
    }

    /**
     * Rebuilds the area-fill gradient for the given graph bounds. The fill fades from a
     * translucent version of the series color at the top to fully transparent at the baseline.
     * Cached so it is only recreated when the graph height actually changes.
     */
    void updateFillGradient(int top, int bottom) {
        if (top == gradientTop && bottom == gradientBottom && fillPaint.getShader() != null) {
            return;
        }
        gradientTop = top;
        gradientBottom = bottom;
        int rgb = strokePaint.getColor() & 0x00FFFFFF;
        fillPaint.setShader(new LinearGradient(0, top, 0, bottom,
                (0x55 << 24) | rgb, rgb, Shader.TileMode.CLAMP));
    }

    int getStrokeColor() {
        return strokePaint.getColor();
    }

    /**
     * Formats a raw series value for display in the inspection readout.
     * Overridden by series that need more than integer precision.
     */
    String formatValue(double value) {
        return numberFormat.format(value);
    }

    /**
     * Updates the y axis dimension.
     */
    void updateDimension() {
        double fullMin = hasData() ? extremityMonitor.getMin() : 0.0;
        double fullMax = hasData() ? extremityMonitor.getMax() : 1.0;
        double min = fullMin;
        double max = fullMax;
        if (percentileScale && values.size() >= MIN_PERCENTILE_SAMPLES) {
            min = Percentile.of(values, PERCENTILE_LOW, fullMin);
            max = Percentile.of(values, PERCENTILE_HIGH, fullMax);
        }
        min = Math.max(min, absoluteMin);
        max = Math.min(max, absoluteMax);
        if (max <= min) {
            max = min + 1;
        }
        interval = getInterval(min, max);
        minMarkerValue = getMinMarkerValue(min, interval);
        maxMarkerValue = minMarkerValue + interval * ChartView.Y_AXIS_INTERVALS;
    }

    /**
     * Gets the interval value.
     *
     * @param min the min value
     * @param max the max value
     */
    private int getInterval(double min, double max) {
        for (int intervalValue : intervalValues) {
            int minValue = getMinMarkerValue(min, intervalValue);
            double targetInterval = (max - minValue) / ChartView.Y_AXIS_INTERVALS;
            if (intervalValue >= targetInterval) {
                return intervalValue;
            }
        }
        // Return the largest interval
        return intervalValues[intervalValues.length - 1];
    }

    /**
     * Gets the min marker value.
     *
     * @param min           the min series value
     * @param intervalValue the interval value
     */
    private int getMinMarkerValue(double min, int intervalValue) {
        // Round down to the nearest intervalValue
        int value = ((int) (min / intervalValue)) * intervalValue;
        // value > min if min is negative
        if (value > min) {
            return value - intervalValue;
        }
        return value;
    }

    /**
     * Gets the interval value.
     */
    int getInterval() {
        return interval;
    }

    /**
     * Gets the min marker value.
     */
    int getMinMarkerValue() {
        return minMarkerValue;
    }

    /**
     * Gets the max marker value.
     */
    int getMaxMarkerValue() {
        return maxMarkerValue;
    }

    int getTitleId(UnitSystem unitSystem) {
        return switch (unitSystem) {
            case METRIC -> metricTitleId;
            case IMPERIAL_FEET, IMPERIAL_METER -> imperialTitleId;
            case NAUTICAL_IMPERIAL -> nauticalTitleId;
        };
    }

    Paint getMarkerPaint() {
        return markerPaint;
    }

    String getLargestMarker() {
        String minMarker = numberFormat.format(getMinMarkerValue());
        String maxMarker = numberFormat.format(getMaxMarkerValue());
        return minMarker.length() >= maxMarker.length() ? minMarker : maxMarker;
    }

    String formatMarker(int value) {
        return numberFormat.format(value);
    }
}

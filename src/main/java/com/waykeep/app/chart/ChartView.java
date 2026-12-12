/*
 * Copyright 2008 Google Inc.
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
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.Paint.Style;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewParent;
import android.widget.Scroller;

import androidx.annotation.NonNull;
import androidx.core.view.GestureDetectorCompat;

import com.google.android.material.motion.MotionUtils;

import java.text.NumberFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

import com.waykeep.app.R;
import com.waykeep.app.settings.UnitSystem;
import com.waykeep.app.data.statistics.ExtremityMonitor;
import com.waykeep.app.ui.util.ThemeUtils;
import com.waykeep.app.util.StringUtils;

/**
 * Visualization of the chart.
 * Provides support for zooming (via pinch), scrolling, flinging, and selecting shown markers (single touch).
 *
 * @author Sandor Dornbush
 * @author Leif Hendrik Wilden
 */
public class ChartView extends View {

    /** Horizontal grid lines, and therefore Y tick labels: one fewer than this plus one. */
    static final int Y_AXIS_INTERVALS = 4;

    /** A longer hole in the samples is a pause: the line breaks instead of crossing it. */
    private static final long PAUSE_GAP_MS = SpeedSmoother.PAUSE_GAP_MS;

    private static final int TARGET_X_AXIS_INTERVALS = 4;

    private static final int MIN_ZOOM_LEVEL = 1;
    private static final int MAX_ZOOM_LEVEL = 10;

    private static final long INSPECTION_HIDE_DELAY_MS = 2000;
    // Fallback only: tokenised to motionDurationMedium1 (250 ms) in startInspectionFade.
    private static final long INSPECTION_FADE_MS = 250;

    private static final NumberFormat X_NUMBER_FORMAT = NumberFormat.getIntegerInstance();
    private static final NumberFormat X_FRACTION_FORMAT = NumberFormat.getNumberInstance();
    private static final NumberFormat VALUE_1_DECIMAL_FORMAT = NumberFormat.getNumberInstance();
    private static final int BORDER = 8;
    private static final int SPACER = 4;
    private static final int Y_AXIS_OFFSET = 16;

    static {
        X_FRACTION_FORMAT.setMaximumFractionDigits(1);
        X_FRACTION_FORMAT.setMinimumFractionDigits(1);
        VALUE_1_DECIMAL_FORMAT.setMaximumFractionDigits(1);
        VALUE_1_DECIMAL_FORMAT.setMinimumFractionDigits(1);
    }

    private final List<ChartValueSeries> seriesList = new LinkedList<>();
    private final ChartValueSeries elevationSeries;
    private final ChartValueSeries speedSeries;
    private final ChartValueSeries paceSeries;
    private final ChartValueSeries heartRateSeries;
    private final ChartValueSeries cadenceSeries;
    private final ChartValueSeries powerSeries;

    private final LinkedList<ChartPoint> chartPoints = new LinkedList<>();
    private final ExtremityMonitor xExtremityMonitor = new ExtremityMonitor();
    private final int backgroundColor;
    private final Paint axisPaint;
    private final Paint xAxisMarkerPaint;
    private final Paint gridPaint;
    private final Paint crosshairPaint;
    private final Paint tooltipBackgroundPaint;
    private final Paint tooltipBorderPaint;
    private final Paint tooltipHeaderPaint;
    private final Paint tooltipTextPaint;
    private final Paint seriesDotPaint;
    private final Paint seriesDotRingPaint;
    private final Scroller scroller;
    private double maxX = 1.0;
    private int zoomLevel = 1;

    private ChartPoint inspectionPoint;
    private boolean scrubbing = false;
    private float inspectionAlpha = 1f;
    private ValueAnimator inspectionFade;
    private final Runnable inspectionHideRunnable = this::startInspectionFade;

    private int leftBorder = BORDER;
    private int topBorder = BORDER;
    private int bottomBorder = BORDER;
    private int rightBorder = BORDER;
    private int spacer = SPACER;
    private int yAxisOffset = Y_AXIS_OFFSET;

    private int width = 0;
    private int height = 0;
    private int effectiveWidth = 0;
    private int effectiveHeight = 0;

    private boolean chartByDistance = false;
    private UnitSystem unitSystem = UnitSystem.defaultUnitSystem();
    private boolean reportSpeed = true;
    private boolean showPointer = false;

    private final GestureDetectorCompat detectorScrollFlingTab = new GestureDetectorCompat(getContext(), new GestureDetector.SimpleOnGestureListener() {

        @Override
        public boolean onDown(@NonNull MotionEvent e) {
            if (!scroller.isFinished()) {
                scroller.abortAnimation();
            }
            return true;
        }

        @Override
        public boolean onScroll(MotionEvent e1, @NonNull MotionEvent e2, float distanceX, float distanceY) {
            if (Math.abs(distanceX) > 0) {
                int availableToScroll = effectiveWidth * (zoomLevel - 1) - getScrollX();
                if (availableToScroll > 0) {
                    scrollBy(Math.min(availableToScroll, (int) distanceX));
                }
            }
            return true;
        }

        @Override
        public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
            fling((int) -velocityX);
            return true;
        }

    });

    private final ScaleGestureDetector detectorZoom = new ScaleGestureDetector(getContext(), new ScaleGestureDetector.SimpleOnScaleGestureListener() {

        @Override
        public boolean onScale(@NonNull ScaleGestureDetector detector) {
            float scaleFactor = detector.getScaleFactor();
            if (scaleFactor >= 1.1f) {
                zoomIn();
                return true;
            } else if (scaleFactor <= 0.9) {
                zoomOut();
                return true;
            }
            return false;
        }
    });

    /**
     * Tap selects the nearest data point for inspection; long-press then drag scrubs along the
     * chart. A quick horizontal swipe is left to the parent pager (we don't disallow interception
     * until scrubbing actually starts), so tab switching still works.
     */
    private final GestureDetectorCompat detectorInspect = new GestureDetectorCompat(getContext(), new GestureDetector.SimpleOnGestureListener() {

        @Override
        public boolean onDown(@NonNull MotionEvent e) {
            return true;
        }

        @Override
        public void onLongPress(@NonNull MotionEvent e) {
            scrubbing = true;
            updateInspection(e.getX());
        }

        @Override
        public boolean onSingleTapUp(@NonNull MotionEvent e) {
            toggleInspection(e.getX());
            return true;
        }
    });

    public ChartView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);

        float density = context.getResources().getDisplayMetrics().density;
        // Axis ticks and readouts are never smaller than 14sp, even for themes with a smaller body size.
        int fontSizeSmall = Math.max((int) (14 * density), ThemeUtils.getFontSizeSmallInPx(context));
        int fontSizeMedium = Math.max((int) (16 * density), ThemeUtils.getFontSizeMediumInPx(context));

        elevationSeries = new ChartValueSeries(context,
            Integer.MIN_VALUE,
            Integer.MAX_VALUE,
            new int[]{5, 10, 25, 50, 100, 250, 500, 1000, 2500, 5000},
            R.string.description_altitude_metric,
            R.string.description_altitude_imperial,
            R.string.description_altitude_imperial,
            R.color.chart_altitude_fill,
            R.color.chart_altitude_border,
            fontSizeSmall) {
            @Override
            protected Double extractDataFromChartPoint(@NonNull ChartPoint chartPoint) {
                return chartPoint.altitude();
            }

            @Override
            protected boolean drawIfChartPointHasNoData() {
                return false;
            }
        };
        seriesList.add(elevationSeries);

        speedSeries = new ChartValueSeries(context,
                0,
                Integer.MAX_VALUE,
                new int[]{1, 5, 10, 20, 50, 100},
                R.string.description_speed_metric,
                R.string.description_speed_imperial,
                R.string.description_speed_nautical,
                R.color.chart_speed_fill,
                R.color.chart_speed_border,
                fontSizeSmall) {
            @Override
            protected Double extractDataFromChartPoint(@NonNull ChartPoint chartPoint) {
                return chartPoint.smoothedSpeed();
            }

            @Override
            Double extractTooltipValue(@NonNull ChartPoint chartPoint) {
                // The line is smoothed; the readout is the sample the receiver actually gave.
                return chartPoint.speed();
            }

            @Override
            String formatValue(double value) {
                return VALUE_1_DECIMAL_FORMAT.format(value);
            }

            @Override
            protected boolean drawIfChartPointHasNoData() {
                return reportSpeed;
            }
        };
        seriesList.add(speedSeries);

        paceSeries = new ChartValueSeries(context,
                0,
                Integer.MAX_VALUE,
                new int[]{1, 2, 3, 5, 10, 15, 20, 30, 60, 120},
                R.string.description_pace_metric,
                R.string.description_pace_imperial,
                R.string.description_pace_nautical,
                R.color.chart_pace_fill,
                R.color.chart_pace_border,
                fontSizeSmall) {
            @Override
            protected Double extractDataFromChartPoint(@NonNull ChartPoint chartPoint) {
                return chartPoint.smoothedPace();
            }

            @Override
            Double extractTooltipValue(@NonNull ChartPoint chartPoint) {
                // The line is smoothed; the readout is the sample the receiver actually gave.
                return chartPoint.pace();
            }

            @Override
            String formatValue(double value) {
                // value is minutes as a decimal (e.g. 5.5 -> 5:30)
                long totalSeconds = Math.round(value * 60d);
                long minutes = totalSeconds / 60;
                long seconds = totalSeconds % 60;
                return String.format(Locale.US, "%d:%02d", minutes, seconds);
            }

            @Override
            protected boolean drawIfChartPointHasNoData() {
                return !reportSpeed;
            }
        };
        seriesList.add(paceSeries);

        // Pace and speed have long tails: a stop or a sprint should not flatten the useful band.
        speedSeries.setPercentileScale(true);
        paceSeries.setPercentileScale(true);

        heartRateSeries = new ChartValueSeries(context,
                0,
                Integer.MAX_VALUE,
                // For Zone 5 cardio, the 25 value should result in nice visuals, as the values
                // will range from ~70 - ~180 (around 4.5 intervals).
                // For Zone 1 cardio, the 15 value should result in nice visuals, as the values
                // will range from ~70 - ~120 (around 3.5 intervals)
                // The fallback of 50 should give appropriate visuals for values outside this range.
                new int[]{15, 25, 50},
                R.string.description_sensor_heart_rate,
                R.string.description_sensor_heart_rate,
                R.string.description_sensor_heart_rate,
                R.color.chart_heart_rate_fill,
                R.color.chart_heart_rate_border,
                fontSizeSmall) {
            @Override
            protected Double extractDataFromChartPoint(@NonNull ChartPoint chartPoint) {
                return chartPoint.heartRate();
            }

            @Override
            protected boolean drawIfChartPointHasNoData() {
                return false;
            }
        };
        seriesList.add(heartRateSeries);

        cadenceSeries = new ChartValueSeries(context,
                0,
                Integer.MAX_VALUE,
                new int[]{5, 10, 25, 50},
                R.string.description_sensor_cadence,
                R.string.description_sensor_cadence,
                R.string.description_sensor_cadence,
                R.color.chart_cadence_fill,
                R.color.chart_cadence_border,
                fontSizeSmall) {
            @Override
            protected Double extractDataFromChartPoint(@NonNull ChartPoint chartPoint) {
                return chartPoint.cadence();
            }

            @Override
            protected boolean drawIfChartPointHasNoData() {
                return false;
            }
        };
        seriesList.add(cadenceSeries);

        powerSeries = new ChartValueSeries(context,
                0,
                1000,
                new int[]{5, 50, 100, 200},
                R.string.description_sensor_power,
                R.string.description_sensor_power,
                R.string.description_sensor_power,
                R.color.chart_power_fill,
                R.color.chart_power_border,
                fontSizeSmall) {
            @Override
            protected Double extractDataFromChartPoint(@NonNull ChartPoint chartPoint) {
                return chartPoint.power();
            }

            @Override
            protected boolean drawIfChartPointHasNoData() {
                return false;
            }
        };
        seriesList.add(powerSeries);

        backgroundColor = ThemeUtils.getBackgroundColor(context);

        axisPaint = new Paint();
        axisPaint.setStyle(Style.FILL_AND_STROKE);
        axisPaint.setColor(ThemeUtils.getTextColorPrimary(context));
        axisPaint.setAntiAlias(true);
        axisPaint.setTextSize(fontSizeSmall);

        // Ticks are context, not emphasis: quieter than the plotted line.
        xAxisMarkerPaint = new Paint(axisPaint);
        xAxisMarkerPaint.setTextAlign(Align.CENTER);
        xAxisMarkerPaint.setColor(withAlpha(ThemeUtils.getTextColorPrimary(context), 0x99));

        gridPaint = new Paint();
        gridPaint.setStyle(Style.STROKE);
        // Faint enough that the line is the only thing the eye follows.
        gridPaint.setColor(withAlpha(ThemeUtils.getTextColorPrimary(context), 0x14));
        gridPaint.setAntiAlias(true);
        gridPaint.setStrokeWidth(Math.max(1f, density * 0.5f));

        crosshairPaint = new Paint();
        crosshairPaint.setStyle(Style.STROKE);
        crosshairPaint.setColor(withAlpha(ThemeUtils.getTextColorPrimary(context), 0x99));
        crosshairPaint.setAntiAlias(true);
        crosshairPaint.setStrokeWidth(density);

        tooltipBackgroundPaint = new Paint();
        tooltipBackgroundPaint.setStyle(Style.FILL);
        tooltipBackgroundPaint.setColor(withAlpha(backgroundColor, 0xF2));
        tooltipBackgroundPaint.setAntiAlias(true);

        tooltipBorderPaint = new Paint();
        tooltipBorderPaint.setStyle(Style.STROKE);
        tooltipBorderPaint.setColor(withAlpha(ThemeUtils.getTextColorPrimary(context), 0x33));
        tooltipBorderPaint.setAntiAlias(true);
        tooltipBorderPaint.setStrokeWidth(Math.max(1f, density * 0.5f));

        tooltipHeaderPaint = new Paint(axisPaint);
        tooltipHeaderPaint.setStyle(Style.FILL);
        tooltipHeaderPaint.setTextSize(fontSizeMedium);
        tooltipHeaderPaint.setFakeBoldText(true);

        tooltipTextPaint = new Paint(axisPaint);
        tooltipTextPaint.setStyle(Style.FILL);

        seriesDotPaint = new Paint();
        seriesDotPaint.setStyle(Style.FILL);
        seriesDotPaint.setAntiAlias(true);

        seriesDotRingPaint = new Paint();
        seriesDotRingPaint.setStyle(Style.STROKE);
        seriesDotRingPaint.setColor(backgroundColor);
        seriesDotRingPaint.setAntiAlias(true);
        seriesDotRingPaint.setStrokeWidth(2 * density);

        scroller = new Scroller(context);
        setFocusable(true);
        setClickable(true);
        updateDimensions();

        applyMetricSelection();
    }

    @Override
    public boolean canScrollHorizontally(int direction) {
        return true;
    }

    public void setChartByDistance(boolean chartByDistance) {
        boolean changed = this.chartByDistance != chartByDistance;
        this.chartByDistance = chartByDistance;
        if (changed) {
            recomputeXExtremities();
            // Dimensions must be rebuilt before the paths: updateSeries() maps every point through
            // getX(), which reads maxX. The other order builds the paths against the previous axis'
            // scale, so all points clamp onto one edge (a single vertical line) until the next reload.
            updateDimensions();
            updateSeries();
            invalidate();
        }
    }

    /**
     * Recomputes the X range for the current axis. Both time and distance are stored per point,
     * so switching the axis does not require reloading the track.
     */
    private void recomputeXExtremities() {
        synchronized (chartPoints) {
            xExtremityMonitor.reset();
            for (ChartPoint point : chartPoints) {
                xExtremityMonitor.update(point.x(chartByDistance));
            }
        }
    }

    public UnitSystem getUnitSystem() {
        return unitSystem;
    }

    public void setUnitSystem(UnitSystem value) {
        unitSystem = value;
    }

    public boolean getReportSpeed() {
        return reportSpeed;
    }

    /**
     * Sets report speed.
     *
     * @param value report speed (true) or pace (false)
     */
    public void setReportSpeed(boolean value) {
        reportSpeed = value;
    }

    public boolean applyReportSpeed() {
        if (selectedMetric != Metric.SPEED) {
            return false;
        }

        if (reportSpeed) {
            if (!speedSeries.isEnabled()) {
                speedSeries.setEnabled(true);
                paceSeries.setEnabled(false);
                return true;
            }
        } else {
            if (!paceSeries.isEnabled()) {
                speedSeries.setEnabled(false);
                paceSeries.setEnabled(true);
                return true;
            }
        }

        return false;
    }

    /**
     * Which single metric the chart plots.
     */
    public enum Metric {
        ELEVATION, SPEED, HEART_RATE, CADENCE, POWER
    }

    private Metric selectedMetric = Metric.ELEVATION;

    /**
     * Selects a single metric to plot. Only that series is drawn, so the chart always has a
     * single Y-axis. {@link Metric#SPEED} resolves to speed or pace depending on the
     * speed/pace preference.
     */
    public void setMetric(Metric metric) {
        if (metric == null) {
            return;
        }
        selectedMetric = metric;
        applyMetricSelection();
        // Same order as setChartByDistance: the paths need the borders/marker widths that
        // updateDimensions() computes for the newly selected metric.
        updateDimensions();
        updateSeries();
        requestLayout();
        invalidate();
    }

    public Metric getMetric() {
        return selectedMetric;
    }

    /**
     * Name of the series actually plotted, so pace and speed labels match their unit.
     */
    public int getSelectedMetricNameId() {
        ChartValueSeries series = seriesFor(selectedMetric);
        if (series == paceSeries) {
            return R.string.chart_metric_pace;
        }
        if (series == speedSeries) {
            return R.string.chart_metric_speed;
        }
        return switch (selectedMetric) {
            case ELEVATION -> R.string.chart_metric_elevation;
            case HEART_RATE -> R.string.chart_metric_heart_rate;
            case CADENCE -> R.string.chart_metric_cadence;
            case POWER -> R.string.chart_metric_power;
            case SPEED -> R.string.chart_metric_speed;
        };
    }

    /**
     * Unit of the series actually plotted (pace resolves to its own time-per-distance unit).
     */
    public int getSelectedMetricUnitId() {
        ChartValueSeries series = seriesFor(selectedMetric);
        if (series == paceSeries) {
            return switch (unitSystem) {
                case METRIC -> R.string.unit_minute_per_kilometer;
                case IMPERIAL_FEET, IMPERIAL_METER -> R.string.unit_minute_per_mile;
                case NAUTICAL_IMPERIAL -> R.string.unit_minute_per_nautical_mile;
            };
        }
        if (series == speedSeries) {
            return switch (unitSystem) {
                case METRIC -> R.string.unit_kilometer_per_hour;
                case IMPERIAL_FEET, IMPERIAL_METER -> R.string.unit_mile_per_hour;
                case NAUTICAL_IMPERIAL -> R.string.unit_knots;
            };
        }
        if (series == elevationSeries) {
            return unitSystem == UnitSystem.METRIC ? R.string.unit_meter : R.string.unit_feet;
        }
        if (series == heartRateSeries) {
            return R.string.unit_beat_per_minute;
        }
        if (series == cadenceSeries) {
            return R.string.unit_revolution_per_minute;
        }
        return R.string.unit_watt;
    }

    /**
     * One-line summary of the selected metric, its unit, the horizontal axis and the data range.
     * Only the chart's TalkBack description uses it: the visible caption is the shorter
     * {@link #getSelectedMetricAverageLabel()}.
     */
    public String getSelectedMetricSummary() {
        ChartValueSeries series = seriesFor(selectedMetric);
        if (!series.hasData()) {
            return null;
        }
        return getContext().getString(R.string.chart_summary,
                getContext().getString(getSelectedMetricNameId()),
                getContext().getString(getSelectedMetricUnitId()),
                getContext().getString(chartByDistance ? R.string.chart_axis_distance : R.string.chart_axis_time),
                series.formatValue(series.getDataMin()),
                series.formatValue(series.getDataMax()));
    }

    /**
     * The caption under the controls: the average of the selected metric, or its range where a
     * mean would not mean anything (elevation). Null when the metric has no data.
     */
    public String getSelectedMetricAverageLabel() {
        ChartValueSeries series = seriesFor(selectedMetric);
        if (!series.hasData()) {
            return null;
        }
        Context context = getContext();
        if (series == paceSeries) {
            // Harmonic mean: total time over total distance, not the (slower) mean of pace samples.
            return context.getString(R.string.chart_average_pace,
                    series.formatValue(series.getHarmonicMean()),
                    context.getString(distanceUnitId()));
        }
        if (series == elevationSeries) {
            return context.getString(R.string.chart_range,
                    series.formatValue(series.getDataMin()),
                    series.formatValue(series.getDataMax()),
                    context.getString(getSelectedMetricUnitId()));
        }
        return context.getString(R.string.chart_average,
                series.formatValue(series.getAverage()),
                context.getString(getSelectedMetricUnitId()));
    }

    /**
     * The distance unit as plotted on the X axis when it is a distance axis.
     */
    private int distanceUnitId() {
        return switch (unitSystem) {
            case METRIC -> R.string.unit_kilometer;
            case IMPERIAL_FEET, IMPERIAL_METER -> R.string.unit_mile;
            case NAUTICAL_IMPERIAL -> R.string.unit_nautical_mile;
        };
    }

    /**
     * Returns true when the selected chart has enough data to show this metric.
     */
    public boolean hasDataFor(Metric metric) {
        return seriesFor(metric).hasData();
    }

    /**
     * Resolves a metric to its series for the current speed/pace preference. When the metric is
     * SPEED and no data exists for the preferred series, the other one is used.
     */
    private ChartValueSeries seriesFor(Metric metric) {
        if (metric == Metric.SPEED) {
            if (reportSpeed) {
                return speedSeries.hasData() || !paceSeries.hasData() ? speedSeries : paceSeries;
            }
            return paceSeries.hasData() || !speedSeries.hasData() ? paceSeries : speedSeries;
        }
        return switch (metric) {
            case ELEVATION -> elevationSeries;
            case HEART_RATE -> heartRateSeries;
            case CADENCE -> cadenceSeries;
            case POWER -> powerSeries;
            case SPEED -> speedSeries;
        };
    }

    private void applyMetricSelection() {
        for (ChartValueSeries series : seriesList) {
            series.setEnabled(false);
        }
        seriesFor(selectedMetric).setEnabled(true);
    }

    public void setShowPointer(boolean value) {
        showPointer = value;
    }

    public void addChartPoints(List<ChartPoint> dataPoints) {
        synchronized (chartPoints) {
            chartPoints.addAll(dataPoints);
            for (ChartPoint dataPoint : dataPoints) {
                xExtremityMonitor.update(dataPoint.x(chartByDistance));
                for (ChartValueSeries i : seriesList) {
                    i.update(dataPoint);
                }
            }
            updateDimensions();
            updateSeries();
        }
    }

    /**
     * Clears all data.
     */
    public void reset() {
        synchronized (chartPoints) {
            chartPoints.clear();
            xExtremityMonitor.reset();
            for (ChartValueSeries series : seriesList) {
                series.reset();
            }
            zoomLevel = 1;
            cancelInspectionHide();
            cancelFade();
            inspectionPoint = null;
            inspectionAlpha = 1f;
            scrubbing = false;
            updateDimensions();
        }
    }

    /**
     * Resets scroll.
     * To be called on the UI thread.
     */
    public void resetScroll() {
        scrollTo(0, 0);
    }

    private boolean canZoomIn() {
        return zoomLevel < MAX_ZOOM_LEVEL;
    }

    private boolean canZoomOut() {
        return zoomLevel > MIN_ZOOM_LEVEL;
    }

    private void zoomIn() {
        if (canZoomIn()) {
            zoomLevel++;
            updateSeries();
            invalidate();
        }
    }

    private void zoomOut() {
        if (canZoomOut()) {
            zoomLevel--;
            scroller.abortAnimation();
            int scrollX = getScrollX();
            int maxWidth = effectiveWidth * (zoomLevel - 1);
            if (scrollX > maxWidth) {
                scrollX = maxWidth;
                scrollTo(scrollX, 0);
            }
            updateSeries();
            invalidate();
        }
    }

    /**
     * Initiates flinging.
     *
     * @param velocityX velocity of fling in pixels per second
     */
    private void fling(int velocityX) {
        int maxWidth = effectiveWidth * (zoomLevel - 1);
        scroller.fling(getScrollX(), 0, velocityX, 0, 0, maxWidth, 0, 0);
        invalidate();
    }

    /**
     * Handle parent's view disallow touch event.
     *
     * @param disallow Does disallow parent touch event?
     */
    private void requestDisallowInterceptTouchEventInParent(boolean disallow) {
        ViewParent parent = getParent();
        if (parent != null) {
            parent.requestDisallowInterceptTouchEvent(disallow);
        }
    }

    /**
     * Scrolls the view horizontally by a given amount.
     *
     * @param deltaX the number of pixels to scroll
     */
    private void scrollBy(int deltaX) {
        int scrollX = getScrollX() + deltaX;
        if (scrollX <= 0) {
            scrollX = 0;
        }

        int maxWidth = effectiveWidth * (zoomLevel - 1);
        if (scrollX >= maxWidth) {
            scrollX = maxWidth;
        }

        scrollTo(scrollX, 0);
    }

    /**
     * Called by the parent to indicate that the mScrollX/Y values need to be
     * updated. Triggers a redraw during flinging.
     */
    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            int oldX = getScrollX();
            int x = scroller.getCurrX();
            scrollTo(x, 0);
            if (oldX != x) {
                onScrollChanged(x, 0, oldX, 0);
                postInvalidate();
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        boolean isZoom = detectorZoom.onTouchEvent(event);

        if (event.getPointerCount() == 1 && zoomLevel == MIN_ZOOM_LEVEL) {
            // Single-pointer at full zoom: tap to inspect, long-press to scrub. We intentionally
            // allow the parent pager to intercept until scrubbing starts, so left/right swipes
            // still switch tabs.
            detectorInspect.onTouchEvent(event);
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE && scrubbing) {
                updateInspection(event.getX());
            }
            if ((event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) && scrubbing) {
                scrubbing = false;
                requestDisallowInterceptTouchEventInParent(false);
                scheduleInspectionHide();
            }
            if (scrubbing) {
                requestDisallowInterceptTouchEventInParent(true);
            }
            return true;
        }

        boolean isScrollTab = detectorScrollFlingTab.onTouchEvent(event);

        // ChartView handles zoom gestures (more than one pointer) and all gestures when zoomed itself
        requestDisallowInterceptTouchEventInParent(event.getPointerCount() != 1 || zoomLevel != MIN_ZOOM_LEVEL);

        return isZoom || isScrollTab;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        updateEffectiveDimensionsIfChanged(View.MeasureSpec.getSize(widthMeasureSpec), View.MeasureSpec.getSize(heightMeasureSpec));
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        synchronized (chartPoints) {
            canvas.save();

            canvas.drawColor(backgroundColor);

            canvas.save();

            clipToGraphArea(canvas);
            drawGrid(canvas);
            drawDataSeries(canvas);
            drawInspectionMarkers(canvas);

            canvas.restore();

            drawXAxis(canvas);
            drawYAxis(canvas);

            canvas.restore();

            if (showPointer) {
                drawPointer(canvas);
            }

            drawInspectionTooltip(canvas);
        }
    }

    /**
     * Clips a canvas to the graph area.
     *
     * @param canvas the canvas
     */
    private void clipToGraphArea(Canvas canvas) {
        int x = getScrollX() + leftBorder;
        int y = topBorder;
        canvas.clipRect(x, y, x + effectiveWidth, y + effectiveHeight);
    }

    /**
     * Draws the data series.
     *
     * @param canvas the canvas
     */
    private void drawDataSeries(Canvas canvas) {
        float density = getResources().getDisplayMetrics().density;
        for (ChartValueSeries chartValueSeries : seriesList) {
            if (chartValueSeries.isEnabled() && chartValueSeries.hasData()) {
                chartValueSeries.updateFillGradient(topBorder, topBorder + effectiveHeight);
                // One metric is plotted at a time, so the area under it can always be filled.
                chartValueSeries.drawPath(canvas, true);

                // A dot on the newest sample says where the track currently is without a label.
                if (chartValueSeries.hasLastPoint()) {
                    float radius = 3.5f * density;
                    seriesDotPaint.setColor(chartValueSeries.getStrokeColor());
                    canvas.drawCircle(chartValueSeries.getLastX(), chartValueSeries.getLastY(),
                            radius + seriesDotRingPaint.getStrokeWidth() / 2f, seriesDotRingPaint);
                    canvas.drawCircle(chartValueSeries.getLastX(), chartValueSeries.getLastY(),
                            radius, seriesDotPaint);
                }
            }
        }
        drawOutOfRangeIndicators(canvas);
    }

    /**
     * Marks clipped pace/speed outliers at the plot edge. The axis uses the 5th-95th percentile,
     * so a stop or a sprint can sit outside it; the triangle says the data continues.
     */
    private void drawOutOfRangeIndicators(Canvas canvas) {
        float density = getResources().getDisplayMetrics().density;
        float right = getScrollX() + leftBorder + effectiveWidth - 6 * density;
        float top = topBorder + 6 * density;
        float bottom = topBorder + effectiveHeight - 6 * density;
        Path triangle = new Path();
        for (ChartValueSeries series : seriesList) {
            if (!series.isEnabled() || !series.hasData()) {
                continue;
            }
            boolean low = series.hasValuesBelowAxis();
            boolean high = series.hasValuesAboveAxis();
            if (!low && !high) {
                continue;
            }
            Paint paint = series.getMarkerPaint();
            if (high) {
                triangle.rewind();
                triangle.moveTo(right - 5 * density, top + 6 * density);
                triangle.lineTo(right + 5 * density, top + 6 * density);
                triangle.lineTo(right, top);
                triangle.close();
                canvas.drawPath(triangle, paint);
            }
            if (low) {
                triangle.rewind();
                triangle.moveTo(right - 5 * density, bottom - 6 * density);
                triangle.lineTo(right + 5 * density, bottom - 6 * density);
                triangle.lineTo(right, bottom);
                triangle.close();
                canvas.drawPath(triangle, paint);
            }
        }
    }

    /**
     * Draws the grid: horizontal bands only. Vertical rules made the plot read as a technical
     * instrument; the X tick labels already mark where the track is laid out.
     *
     * @param canvas the canvas
     */
    private void drawGrid(Canvas canvas) {
        float rightEdge = getX(maxX);
        for (int i = 0; i <= Y_AXIS_INTERVALS; i++) {
            double percentage = (double) i / Y_AXIS_INTERVALS;
            int range = effectiveHeight - 2 * yAxisOffset;
            int y = topBorder + yAxisOffset + (int) (percentage * range);
            canvas.drawLine(leftBorder, y, rightEdge, y, gridPaint);
        }
    }

    /**
     * Draws the X tick labels. There is no axis rule and no unit title: the ticks say where the
     * track is, and the first and last are anchored inside the plot so neither is clipped.
     *
     * @param canvas the canvas
     */
    private void drawXAxis(Canvas canvas) {
        double interval = getXAxisInterval();
        NumberFormat numberFormat = interval < 1 ? X_FRACTION_FORMAT : X_NUMBER_FORMAT;
        float lastLabelRight = Float.NEGATIVE_INFINITY;
        for (double marker : getXAxisMarkerPositions(interval)) {
            lastLabelRight = drawXAxisMarker(canvas, marker, numberFormat, lastLabelRight);
        }
    }

    /**
     * Draws one X tick label, centred on its tick and nudged inward when it would run past the
     * plot edge, so the first and last label are never clipped. Labels that would touch the
     * previously drawn one are skipped instead of piling up on narrow charts.
     *
     * @param canvas         the canvas
     * @param value          the value
     * @param numberFormat   the number format
     * @param lastLabelRight right edge of the previous label, or -infinity for the first one
     * @return the right edge of the drawn label, or lastLabelRight if it was skipped
     */
    private float drawXAxisMarker(Canvas canvas, double value, NumberFormat numberFormat, float lastLabelRight) {
        String marker = chartByDistance ? numberFormat.format(value) : StringUtils.formatElapsedTime(Duration.ofMillis((long) value));
        Rect rect = getRect(xAxisMarkerPaint, marker);
        float y = topBorder + effectiveHeight + spacer + rect.height();

        float left = getScrollX() + leftBorder;
        float right = left + effectiveWidth;
        float x = Math.min(Math.max(getX(value), left + rect.width() / 2f), right - rect.width() / 2f);
        if (x - rect.width() / 2f < lastLabelRight + spacer) {
            return lastLabelRight;
        }
        canvas.drawText(marker, x, y, xAxisMarkerPaint);
        return x + rect.width() / 2f;
    }

    private String getXAxisLabel() {
        Context context = getContext();
        if (chartByDistance) {
            return switch (unitSystem) {
                case METRIC -> context.getString(R.string.unit_kilometer);
                case IMPERIAL_FEET, IMPERIAL_METER -> context.getString(R.string.unit_mile);
                case NAUTICAL_IMPERIAL -> context.getString(R.string.unit_nautical_mile);
            };
        } else {
            return context.getString(R.string.description_time);
        }
    }

    private double getXAxisInterval() {
        double interval = maxX / zoomLevel / TARGET_X_AXIS_INTERVALS;
        if (interval < 1) {
            interval = .5;
        } else if (interval < 5) {
            interval = 2;
        } else if (interval < 10) {
            interval = 5;
        } else {
            interval = (interval / 10) * 10;
        }
        return interval;
    }

    private List<Double> getXAxisMarkerPositions(double interval) {
        List<Double> markers = new ArrayList<>();
        markers.add(0d);
        for (int i = 1; i * interval < maxX; i++) {
            markers.add(i * interval);
        }

        if (markers.size() < 2) {
            markers.add(maxX);
        }
        return markers;
    }

    /**
     * Draws the y axis.
     *
     * @param canvas the canvas
     */
    private void drawYAxis(Canvas canvas) {
        // No axis rule: the tick labels and the grid bands already place the line vertically.
        int markerXPosition = getScrollX() + leftBorder - spacer;
        // One metric is plotted at a time, so a single set of markers sits next to the axis.
        for (ChartValueSeries chartValueSeries : seriesList) {
            if (chartValueSeries.isEnabled() && chartValueSeries.hasData() || allowIfEmpty(chartValueSeries)) {
                drawYAxisMarkers(chartValueSeries, canvas, markerXPosition, 0);
            }
        }
    }

    /**
     * Draws the y axis markers for a chart value series.
     *
     * @param chartValueSeries the chart value series
     * @param canvas           the canvas
     * @param xPosition        the right most x position
     * @param yOffset          offset to apply to y position
     * @return the maximum marker width.
     */
    private float drawYAxisMarkers(ChartValueSeries chartValueSeries, Canvas canvas, int xPosition, int yOffset) {
        int interval = chartValueSeries.getInterval();
        float maxMarkerWidth = 0;
        for (int i = 0; i <= Y_AXIS_INTERVALS; i++) {
            maxMarkerWidth = Math.max(maxMarkerWidth, drawYAxisMarker(chartValueSeries, canvas, xPosition,
                    yOffset, i * interval + chartValueSeries.getMinMarkerValue()));
        }
        return maxMarkerWidth;
    }

    /**
     * Draws a y axis marker.
     *
     * @param chartValueSeries the chart value series
     * @param canvas           the canvas
     * @param xPosition        the right most x position
     * @param yOffset           offset to apply to y position
     * @param yValue           the y value
     * @return the marker width.
     */
    private float drawYAxisMarker(ChartValueSeries chartValueSeries, Canvas canvas, int xPosition, int yOffset, int yValue) {
        String marker = chartValueSeries.formatMarker(yValue);
        Paint paint = chartValueSeries.getMarkerPaint();
        Rect rect = getRect(paint, marker);
        int yPosition = getY(chartValueSeries, yValue) + (rect.height() / 2 + yOffset);
        canvas.drawText(marker, xPosition, yPosition, paint);
        return paint.measureText(marker);
    }

    private void drawPointer(Canvas canvas) {
        if (chartPoints.isEmpty()) {
            return;
        }
        ChartPoint last = chartPoints.getLast();

        ChartValueSeries firstChartValueSeries = null;
        for (ChartValueSeries chartValueSeries : seriesList) {
            if (chartValueSeries.isEnabled() && chartValueSeries.hasData() && chartValueSeries.isChartPointValid(last)) {
                firstChartValueSeries = chartValueSeries;
                break;
            }
        }
        if (firstChartValueSeries == null) {
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        float radius = 5 * density;
        int cx = getX(maxX);
        double value = firstChartValueSeries.extractDataFromChartPoint(last);
        int cy = (int) clampGraphY(getY(firstChartValueSeries, value), topBorder + effectiveHeight);

        seriesDotPaint.setColor(firstChartValueSeries.getStrokeColor());
        canvas.drawCircle(cx, cy, radius, seriesDotRingPaint);
        canvas.drawCircle(cx, cy, radius - seriesDotRingPaint.getStrokeWidth() / 2f, seriesDotPaint);
    }

    /**
     * Moves the inspection crosshair to the data point nearest to the touch x.
     */
    private void updateInspection(float touchX) {
        ChartPoint nearest = findNearestChartPoint(touchX);
        if (nearest == null) {
            return;
        }
        inspectionPoint = nearest;
        inspectionAlpha = 1f;
        cancelFade();
        cancelInspectionHide();
        invalidate();
    }

    /**
     * Tap behaviour: select the nearest point, or clear the selection when tapping the same point.
     */
    private void toggleInspection(float touchX) {
        ChartPoint nearest = findNearestChartPoint(touchX);
        if (nearest == null) {
            return;
        }
        boolean clear = nearest == inspectionPoint;
        inspectionPoint = clear ? null : nearest;
        inspectionAlpha = 1f;
        cancelFade();
        if (clear) {
            cancelInspectionHide();
        } else {
            scheduleInspectionHide();
        }
        invalidate();
    }

    /**
     * Clears the inspection crosshair immediately and cancels any pending fade.
     */
    private void clearInspection() {
        cancelInspectionHide();
        cancelFade();
        inspectionPoint = null;
        inspectionAlpha = 1f;
        invalidate();
    }

    private void scheduleInspectionHide() {
        cancelInspectionHide();
        if (inspectionPoint != null) {
            postDelayed(inspectionHideRunnable, INSPECTION_HIDE_DELAY_MS);
        }
    }

    private void cancelInspectionHide() {
        removeCallbacks(inspectionHideRunnable);
    }

    private void cancelFade() {
        if (inspectionFade != null) {
            inspectionFade.cancel();
            inspectionFade = null;
        }
    }

    private void startInspectionFade() {
        if (inspectionPoint == null) {
            return;
        }
        cancelFade();
        inspectionFade = ValueAnimator.ofFloat(inspectionAlpha, 0f);
        inspectionFade.setDuration(MotionUtils.resolveThemeDuration(getContext(),
                com.google.android.material.R.attr.motionDurationMedium1, (int) INSPECTION_FADE_MS));
        inspectionFade.addUpdateListener(animation -> {
            inspectionAlpha = (float) animation.getAnimatedValue();
            invalidate();
        });
        inspectionFade.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                inspectionPoint = null;
                inspectionAlpha = 1f;
                invalidate();
            }
        });
        inspectionFade.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelInspectionHide();
        cancelFade();
    }

    private ChartPoint findNearestChartPoint(float touchX) {
        double trackWidth = (double) effectiveWidth * zoomLevel;
        if (trackWidth <= 0 || maxX <= 0) {
            return null;
        }
        double contentX = touchX + getScrollX() - leftBorder;
        double xValue = (contentX / trackWidth) * maxX;
        xValue = Math.max(0, Math.min(maxX, xValue));

        ChartPoint nearest = null;
        double bestDistance = Double.MAX_VALUE;
        for (ChartPoint point : chartPoints) {
            double distance = Math.abs(point.x(chartByDistance) - xValue);
            if (distance < bestDistance) {
                bestDistance = distance;
                nearest = point;
            }
        }
        return nearest;
    }

    private String formatXValue(double value) {
        if (chartByDistance) {
            return X_FRACTION_FORMAT.format(value) + " " + getXAxisLabel();
        }
        return StringUtils.formatElapsedTime(Duration.ofMillis((long) value));
    }

    private void drawInspectionMarkers(Canvas canvas) {
        if (inspectionPoint == null) {
            return;
        }
        int x = getX(inspectionPoint.x(chartByDistance));
        if (x < getScrollX() + leftBorder || x > getScrollX() + leftBorder + effectiveWidth) {
            return;
        }
        int layer = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * inspectionAlpha));
        canvas.drawLine(x, topBorder, x, topBorder + effectiveHeight, crosshairPaint);

        float density = getResources().getDisplayMetrics().density;
        float radius = 4 * density;
        for (ChartValueSeries series : seriesList) {
            if (!series.isEnabled() || !series.hasData() || !series.isChartPointValid(inspectionPoint)) {
                continue;
            }
            double value = series.extractDataFromChartPoint(inspectionPoint);
            int y = (int) clampGraphY(getY(series, value), topBorder + effectiveHeight);
            seriesDotPaint.setColor(series.getStrokeColor());
            canvas.drawCircle(x, y, radius + seriesDotRingPaint.getStrokeWidth() / 2f, seriesDotRingPaint);
            canvas.drawCircle(x, y, radius, seriesDotPaint);
        }
        canvas.restoreToCount(layer);
    }

    private void drawInspectionTooltip(Canvas canvas) {
        if (inspectionPoint == null) {
            return;
        }
        int crosshairX = getX(inspectionPoint.x(chartByDistance));
        if (crosshairX < getScrollX() + leftBorder || crosshairX > getScrollX() + leftBorder + effectiveWidth) {
            return;
        }
        int layer = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * inspectionAlpha));

        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        lines.add(formatXValue(inspectionPoint.x(chartByDistance)));
        colors.add(ThemeUtils.getTextColorPrimary(getContext()));
        for (ChartValueSeries series : seriesList) {
            if (!series.isEnabled() || !series.hasData() || !series.isChartPointValid(inspectionPoint)) {
                continue;
            }
            Double value = series.extractTooltipValue(inspectionPoint);
            if (value == null) {
                // Raw sample missing (e.g. a stop): nothing honest to read out.
                continue;
            }
            lines.add(getContext().getString(series.getTitleId(unitSystem)) + "  " + series.formatValue(value));
            colors.add(series.getStrokeColor());
        }

        float density = getResources().getDisplayMetrics().density;
        float padding = 6 * density;
        float lineGap = 3 * density;
        float maxWidth = 0;
        for (int i = 0; i < lines.size(); i++) {
            Paint paint = i == 0 ? tooltipHeaderPaint : tooltipTextPaint;
            maxWidth = Math.max(maxWidth, paint.measureText(lines.get(i)));
        }

        float lineHeight = tooltipTextPaint.getFontSpacing() + lineGap;
        float width = maxWidth + 2 * padding;
        float height = tooltipHeaderPaint.getFontSpacing() + (lines.size() - 1) * lineHeight + 2 * padding;

        float left = crosshairX + 12 * density;
        float graphRight = getScrollX() + leftBorder + effectiveWidth;
        if (left + width > graphRight) {
            left = crosshairX - 12 * density - width;
        }
        left = Math.max(getScrollX() + leftBorder, left);
        float top = topBorder + 4 * density;
        RectF rect = new RectF(left, top, left + width, top + height);

        float corner = 8 * density;
        canvas.drawRoundRect(rect, corner, corner, tooltipBackgroundPaint);
        canvas.drawRoundRect(rect, corner, corner, tooltipBorderPaint);

        float textX = left + padding;
        float baseline = top + padding - tooltipHeaderPaint.ascent();
        canvas.drawText(lines.get(0), textX, baseline, tooltipHeaderPaint);
        for (int i = 1; i < lines.size(); i++) {
            baseline += lineHeight;
            tooltipTextPaint.setColor(colors.get(i));
            canvas.drawText(lines.get(i), textX, baseline, tooltipTextPaint);
        }
        canvas.restoreToCount(layer);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    /**
     * The path needs to be updated any time after the data or the dimensions change.
     */
    private void updateSeries() {
        synchronized (chartPoints) {
            seriesList.forEach(this::updateSerie);
        }
    }

    /**
     * Rebuilds one series' paths. Every run of samples becomes its own closed area for the fill,
     * and its own open line for the stroke: a sample the series cannot plot, or a pause longer
     * than {@link #PAUSE_GAP_MS}, ends the run, so the line breaks instead of drawing straight
     * across a stop. The newest point is remembered for the dot at the end of the line.
     */
    private void updateSerie(ChartValueSeries series) {
        final int yCorner = topBorder + effectiveHeight;
        final Path fill = series.getPath();
        final Path stroke = series.getStrokePath();

        fill.rewind();
        stroke.rewind();
        series.clearLastPoint();

        final List<float[]> run = new ArrayList<>();
        double lastTime = Double.NaN;
        for (ChartPoint point : chartPoints) {
            boolean valid = series.isChartPointValid(point);
            boolean paused = !Double.isNaN(lastTime) && point.time() - lastTime > PAUSE_GAP_MS;
            if (!valid || paused) {
                appendRun(fill, stroke, run, yCorner);
                run.clear();
                lastTime = Double.NaN;
            }
            if (!valid) {
                continue;
            }

            lastTime = point.time();
            double value = series.extractDataFromChartPoint(point);
            float x = getX(point.x(chartByDistance));
            float y = clampGraphY(getY(series, value), yCorner);
            run.add(new float[]{x, y});
            series.setLastPoint(x, y);
        }
        appendRun(fill, stroke, run, yCorner);
    }

    /**
     * Appends one run of points to both paths. The curve passes through every point, so peaks
     * are preserved, while control points derived from the neighbours round the corners. Control
     * points are clamped to the graph so the curve cannot overshoot the plot.
     *
     * <p>The fill is closed down to the baseline; the stroke stops at the last data point. That
     * separation is what keeps the stroke from tracing the fill's outline: a rule along the
     * baseline, and a wall down to it at every break in the data.
     */
    private void appendRun(Path fill, Path stroke, List<float[]> points, int yCorner) {
        if (points.isEmpty()) {
            return;
        }

        // Fill: start from the lower left corner, then up to the first data point.
        fill.moveTo(points.get(0)[0], yCorner);
        fill.lineTo(points.get(0)[0], points.get(0)[1]);
        // Stroke: start directly at the first data point, so no edge is traced down to the base.
        stroke.moveTo(points.get(0)[0], points.get(0)[1]);

        for (int i = 0; i < points.size() - 1; i++) {
            float[] p0 = points.get(Math.max(i - 1, 0));
            float[] p1 = points.get(i);
            float[] p2 = points.get(i + 1);
            float[] p3 = points.get(Math.min(i + 2, points.size() - 1));

            float c1x = p1[0] + (p2[0] - p0[0]) / 6f;
            float c1y = clampGraphY(p1[1] + (p2[1] - p0[1]) / 6f, yCorner);
            float c2x = p2[0] - (p3[0] - p1[0]) / 6f;
            float c2y = clampGraphY(p2[1] - (p3[1] - p1[1]) / 6f, yCorner);

            fill.cubicTo(c1x, c1y, c2x, c2y, p2[0], p2[1]);
            stroke.cubicTo(c1x, c1y, c2x, c2y, p2[0], p2[1]);
        }

        // Fill only: back down to the baseline and close the area.
        fill.lineTo(points.get(points.size() - 1)[0], yCorner);
        fill.close();
    }

    private float clampGraphY(float y, int yCorner) {
        return Math.max(topBorder, Math.min(yCorner, y));
    }

    /**
     * Updates the chart dimensions.
     */
    private void updateDimensions() {
        maxX = xExtremityMonitor.hasData() ? xExtremityMonitor.getMax() : 1.0;
        for (ChartValueSeries chartValueSeries : seriesList) {
            chartValueSeries.updateDimension();
        }
        float density = getResources().getDisplayMetrics().density;
        spacer = (int) (density * SPACER);
        yAxisOffset = (int) (density * Y_AXIS_OFFSET);

        // The metric name and unit live in the controls above the plot, so the plot itself can use
        // the full height instead of reserving a title band.
        topBorder = (int) (density * BORDER);
        // Room for one row of tick labels below the plot; there is no axis title any more.
        bottomBorder = (int) (density * BORDER + getRect(xAxisMarkerPaint, "1").height() + spacer);

        int allMarkerLength = 0;
        for (ChartValueSeries chartValueSeries : seriesList) {
            if (chartValueSeries.isEnabled() && chartValueSeries.hasData() || allowIfEmpty(chartValueSeries)) {
                allMarkerLength += getRect(chartValueSeries.getMarkerPaint(), chartValueSeries.getLargestMarker()).width() + spacer;
            }
        }

        leftBorder = (int) (density * BORDER + allMarkerLength);
        rightBorder = (int) (density * BORDER + spacer);
        updateEffectiveDimensions();
    }

    /**
     * Updates the effective dimensions.
     */
    private void updateEffectiveDimensions() {
        effectiveWidth = Math.max(0, width - leftBorder - rightBorder);
        effectiveHeight = Math.max(0, height - topBorder - bottomBorder - spacer);
    }

    /**
     * Updates the effective dimensions if changed.
     *
     * @param newWidth  the new width
     * @param newHeight the new height
     */
    private void updateEffectiveDimensionsIfChanged(int newWidth, int newHeight) {
        if (width != newWidth || height != newHeight) {
            width = newWidth;
            height = newHeight;
            updateEffectiveDimensions();
            updateSeries();
        }
    }

    /**
     * Gets the x position for a value.
     *
     * @param value the value
     */
    private int getX(double value) {
        if (value > maxX) {
            value = maxX;
        }
        double percentage = value / maxX;
        return leftBorder + (int) (percentage * effectiveWidth * zoomLevel);
    }

    /**
     * Gets the y position for a value in a chart value series
     *
     * @param chartValueSeries the chart value series
     * @param value            the value
     */
    private int getY(ChartValueSeries chartValueSeries, double value) {
        int effectiveSpread = chartValueSeries.getInterval() * Y_AXIS_INTERVALS;
        double percentage = (value - chartValueSeries.getMinMarkerValue()) / effectiveSpread;
        int rangeHeight = effectiveHeight - 2 * yAxisOffset;
        return topBorder + yAxisOffset + (int) ((1 - percentage) * rangeHeight);
    }

    /**
     * Gets a paint's Rect for a string.
     *
     * @param paint  the paint
     * @param string the string
     */
    private Rect getRect(Paint paint, String string) {
        Rect rect = new Rect();
        paint.getTextBounds(string, 0, string.length(), rect);
        return rect;
    }

    /**
     * Returns true if the index is allowed when the chartData is empty.
     */
    private boolean allowIfEmpty(ChartValueSeries chartValueSeries) {
        if (!chartPoints.isEmpty()) {
            return false;
        }

        return chartValueSeries.drawIfChartPointHasNoData();
    }
}

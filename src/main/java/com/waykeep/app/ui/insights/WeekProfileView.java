package com.waykeep.app.ui.insights;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.color.MaterialColors;
import com.waykeep.app.R;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;

/**
 * The home week profile: seven daily distances as a filled terrain silhouette, with the
 * weekly goal drawn as a dashed daily-pace line and today at the right edge.
 *
 * <p>Purely visual: the numbers live in the TextViews around it, and the caller sets the
 * content description. Empty days sit on the baseline, so rest days read as valleys and a
 * long run as a peak.</p>
 *
 * <p>ponytail: drawn left to right with the oldest day on the left; an RTL layout would need
 * the slot mapping (and letter order) mirrored.</p>
 */
public class WeekProfileView extends View {

    private static final int DAYS = 7;
    private static final double HEADROOM = 1.15;
    private static final int FILL_ALPHA = 0x59;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint goalPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint baselinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint letterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint todayLetterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path areaPath = new Path();

    private final double[] metersByDay = new double[DAYS];
    private final float density;
    private final int primaryColor;
    private double goalM;
    @Nullable
    private LocalDate today;

    public WeekProfileView(Context context) {
        this(context, null);
    }

    public WeekProfileView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public WeekProfileView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        density = getResources().getDisplayMetrics().density;
        primaryColor = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, 0);
        int onSurface = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, 0);
        int onSurfaceVariant = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0);
        int surface = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurface, 0);

        fillPaint.setStyle(Paint.Style.FILL);

        linePaint.setColor(primaryColor);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2 * density);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeCap(Paint.Cap.ROUND);

        markerPaint.setColor(primaryColor);
        markerPaint.setStyle(Paint.Style.FILL);
        markerHaloPaint.setColor(surface);
        markerHaloPaint.setStyle(Paint.Style.FILL);

        goalPaint.setColor(onSurfaceVariant);
        goalPaint.setAlpha(140);
        goalPaint.setStyle(Paint.Style.STROKE);
        goalPaint.setStrokeWidth(1.5f * density);
        goalPaint.setPathEffect(new DashPathEffect(new float[]{4 * density, 4 * density}, 0));

        baselinePaint.setColor(ContextCompat.getColor(context, R.color.track_outline_variant));
        baselinePaint.setStrokeWidth(density);

        letterPaint.setColor(onSurfaceVariant);
        letterPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10,
                getResources().getDisplayMetrics()));
        letterPaint.setTextAlign(Paint.Align.CENTER);
        letterPaint.setTypeface(getResources().getFont(R.font.inter));
        todayLetterPaint.set(letterPaint);
        todayLetterPaint.setColor(onSurface);
        todayLetterPaint.setTypeface(Typeface.create(letterPaint.getTypeface(), Typeface.BOLD));
    }

    /**
     * Updates the profile. {@code metersByDay} is indexed like
     * {@link com.waykeep.app.data.insights.WeekDays}: 0 is today, 6 is six days ago.
     */
    public void setValues(@NonNull double[] metersByDay, double weeklyGoalM, @NonNull LocalDate today) {
        for (int i = 0; i < DAYS; i++) {
            this.metersByDay[i] = i < metersByDay.length ? sanitize(metersByDay[i]) : 0;
        }
        goalM = sanitize(weeklyGoalM);
        this.today = today;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float chartBottom = chartBottom();
        fillPaint.setShader(new LinearGradient(0, getPaddingTop(), 0, chartBottom,
                withAlpha(primaryColor, FILL_ALPHA), withAlpha(primaryColor, 0),
                Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float left = getPaddingLeft();
        float right = getWidth() - getPaddingRight();
        float width = right - left;
        float chartBottom = chartBottom();
        float chartTop = getPaddingTop();
        float chartHeight = chartBottom - chartTop;
        if (width <= 0 || chartHeight <= 0) {
            return;
        }

        float slot = width / DAYS;
        double max = chartMax(metersByDay, goalM);

        canvas.drawLine(left, chartBottom, right, chartBottom, baselinePaint);

        linePath.reset();
        linePath.moveTo(left, yOf(metersByDay[DAYS - 1], max, chartBottom, chartHeight));
        for (int s = 0; s < DAYS; s++) {
            linePath.lineTo(left + (s + 0.5f) * slot,
                    yOf(metersByDay[DAYS - 1 - s], max, chartBottom, chartHeight));
        }
        linePath.lineTo(right, yOf(metersByDay[0], max, chartBottom, chartHeight));

        areaPath.set(linePath);
        areaPath.lineTo(right, chartBottom);
        areaPath.lineTo(left, chartBottom);
        areaPath.close();

        canvas.drawPath(areaPath, fillPaint);
        canvas.drawPath(linePath, linePaint);

        if (goalM > 0) {
            float goalY = yOf(goalM / DAYS, max, chartBottom, chartHeight);
            canvas.drawLine(left, goalY, right, goalY, goalPaint);
        }

        // Today sits at the right edge: a dot in a surface halo, like the lane's runner.
        float markerX = left + (DAYS - 0.5f) * slot;
        float markerY = yOf(metersByDay[0], max, chartBottom, chartHeight);
        canvas.drawCircle(markerX, markerY, 8 * density, markerHaloPaint);
        canvas.drawCircle(markerX, markerY, 5 * density, markerPaint);

        if (today != null) {
            float letterBaseline = getHeight() - getPaddingBottom() - letterPaint.descent();
            for (int s = 0; s < DAYS; s++) {
                String label = today.minusDays(DAYS - 1 - s).getDayOfWeek()
                        .getDisplayName(TextStyle.NARROW, Locale.getDefault());
                canvas.drawText(label, left + (s + 0.5f) * slot, letterBaseline,
                        s == DAYS - 1 ? todayLetterPaint : letterPaint);
            }
        }
    }

    private float chartBottom() {
        return getHeight() - getPaddingBottom() - letterPaint.getTextSize() - 4 * density;
    }

    /**
     * Upper bound of the chart: the tallest day or the daily goal pace, whichever is larger,
     * plus headroom so the peak never touches the top edge.
     */
    static double chartMax(@NonNull double[] metersByDay, double goalM) {
        double max = sanitize(goalM) / DAYS;
        for (double meters : metersByDay) {
            max = Math.max(max, sanitize(meters));
        }
        return max <= 0 ? 1 : max * HEADROOM;
    }

    private static float yOf(double meters, double max, float bottom, float height) {
        return bottom - (float) (sanitize(meters) / max * height);
    }

    private static double sanitize(double value) {
        return Double.isFinite(value) ? Math.max(0, value) : 0;
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }
}

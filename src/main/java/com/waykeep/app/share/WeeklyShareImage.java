package com.waykeep.app.share;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.Pair;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import com.waykeep.app.R;
import com.waykeep.app.data.insights.InsightSummary;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.util.StringUtils;

/**
 * Share card for the rolling seven-day summary. The headline matches Home, and a seven-row
 * logbook shows each day's distance so the week reads as a week rather than a single number.
 * Renders synchronously; call off the UI thread.
 */
public final class WeeklyShareImage {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM");
    private static final DateTimeFormatter ROW = DateTimeFormatter.ofPattern("EEE d", Locale.getDefault());

    private WeeklyShareImage() {
    }

    public static Bitmap render(@NonNull Context context, @NonNull InsightSummary summary,
                                @NonNull WeeklyShareStats.Week week,
                                @NonNull TrackShareImageGenerator.Background background,
                                int widthPx, int heightPx) {
        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setUnit(PreferencesUtils.getUnitSystem())
                .setDecimalPlaces(1)
                .build(context);

        boolean light = background == TrackShareImageGenerator.Background.LIGHT;
        boolean transparent = background == TrackShareImageGenerator.Background.TRANSPARENT;
        int ink = light ? 0xFF1A1A1A : 0xFFE8EDEA;
        int muted = light ? 0x99000000 : 0xB3FFFFFF;
        int accent = light ? 0xFF007A87 : 0xFF00E5FF;
        int lane = light ? 0xFFC9D3CD : transparent ? 0x59FFFFFF : 0xFF232B29;
        int divider = light ? 0x33000000 : 0x40FFFFFF;
        int cardFill = light ? 0x0D000000 : 0x17FFFFFF;
        int bar = light ? 0xFFAFC4BE : transparent ? 0xB3FFFFFF : 0xFF3A5B57;

        Typeface display = font(context, R.font.barlow_condensed_bold, Typeface.DEFAULT_BOLD);
        Typeface sans = font(context, R.font.inter, Typeface.DEFAULT);
        Typeface mono = font(context, R.font.jetbrains_mono, Typeface.MONOSPACE);

        Bitmap bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawBackground(context, canvas, background, widthPx, heightPx);

        // Scale by width so type stays the same size in 4:5, 1:1 and 9:16; only the vertical
        // space the logbook can use changes.
        float s = widthPx / 1080f;
        float pad = 64 * s;
        float left = pad;
        float right = widthPx - pad;
        float gridWidth = right - left;
        float top = pad;

        // Kicker, then the range the rows cover.
        Paint kickerPaint = textPaint(muted, 22 * s, mono, transparent);
        canvas.drawText(context.getString(R.string.share_weekly_title).toUpperCase(Locale.getDefault()),
                left, top + 20 * s, kickerPaint);
        top += 38 * s;

        List<WeeklyShareStats.Day> days = week.days();
        Paint titlePaint = textPaint(ink, 44 * s, Typeface.create(sans, Typeface.BOLD), transparent);
        String range = context.getString(R.string.weekly_share_range,
                days.get(0).date().format(DAY), days.get(days.size() - 1).date().format(DAY));
        canvas.drawText(range, left, top + 42 * s, titlePaint);
        top += 62 * s;

        // The headline stays the same rolling seven-day total Home shows.
        Paint heroPaint = textPaint(ink, 132 * s, display, transparent);
        Paint unitPaint = textPaint(muted, 40 * s, sans, transparent);
        Pair<String, String> distanceParts = formatter.getDistanceParts(summary.sevenDayDistance());
        canvas.drawText(distanceParts.first, left, top + 118 * s, heroPaint);
        canvas.drawText(distanceParts.second,
                left + heroPaint.measureText(distanceParts.first) + 12 * s, top + 118 * s, unitPaint);
        top += 132 * s;

        Paint metaPaint = textPaint(muted, 24 * s, mono, transparent);
        String meta = context.getResources().getQuantityString(
                R.plurals.monthly_recap_activity_count, week.activityCount(), week.activityCount())
                + " · " + context.getString(R.string.monthly_recap_meta_moving,
                StringUtils.formatElapsedTime(week.movingTime()));
        canvas.drawText(meta, left, top + 22 * s, metaPaint);
        top += 44 * s;

        if (summary.hasGoal()) {
            int percent = summary.goalPercent();
            Paint percentPaint = textPaint(accent, 23 * s, Typeface.create(sans, Typeface.BOLD), transparent);
            Paint goalPaint = textPaint(muted, 23 * s, sans, transparent);
            canvas.drawText(context.getString(R.string.monthly_recap_goal_percent, percent),
                    left, top + 22 * s, percentPaint);
            String goalText = context.getString(R.string.weekly_share_goal_value,
                    formatter.formatDistance(summary.weeklyGoal()));
            canvas.drawText(goalText, right - goalPaint.measureText(goalText), top + 22 * s, goalPaint);

            float barTop = top + 36 * s;
            Paint lanePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            lanePaint.setColor(lane);
            canvas.drawRoundRect(new RectF(left, barTop, right, barTop + 8 * s), 4 * s, 4 * s, lanePaint);
            Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            fillPaint.setColor(accent);
            float fillRight = left + gridWidth * Math.min(1f, percent / 100f);
            canvas.drawRoundRect(new RectF(left, barTop, fillRight, barTop + 8 * s), 4 * s, 4 * s, fillPaint);
            top += 60 * s;
        }

        // Bottom-up: brand, then the 2x2. The logbook fills the space between them.
        float brandBaseline = heightPx - pad;
        float statsHeight = 232 * s;
        float statsTop = brandBaseline - 40 * s - statsHeight;

        double maxDayM = 0;
        for (WeeklyShareStats.Day day : days) {
            maxDayM = Math.max(maxDayM, day.distance().toM());
        }

        float available = statsTop - top - 24 * s;
        float rowHeight = Math.max(40 * s, available / days.size());
        float blockTop = top + 24 * s;

        float labelWidth = 120 * s;
        float distanceWidth = 120 * s;
        float trackLeft = left + labelWidth;
        float trackRight = right - distanceWidth;
        float trackWidth = Math.max(1, trackRight - trackLeft);
        float trackHeight = Math.max(10 * s, Math.min(16 * s, rowHeight * 0.25f));

        Paint labelPaint = textPaint(ink, 21 * s, mono, transparent);
        Paint todayLabelPaint = textPaint(accent, 21 * s, Typeface.create(mono, Typeface.BOLD), transparent);
        Paint restLabelPaint = textPaint(muted, 21 * s, mono, transparent);
        Paint distancePaint = textPaint(ink, 21 * s, sans, transparent);
        distancePaint.setTextAlign(Paint.Align.RIGHT);
        Paint restDistancePaint = textPaint(muted, 21 * s, sans, transparent);
        restDistancePaint.setTextAlign(Paint.Align.RIGHT);
        Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        for (int i = 0; i < days.size(); i++) {
            WeeklyShareStats.Day day = days.get(i);
            double meters = day.distance().toM();
            boolean isToday = i == days.size() - 1;
            float centerY = blockTop + i * rowHeight + rowHeight / 2f;

            canvas.drawText(day.date().format(ROW), left, baseline(centerY, labelPaint),
                    isToday ? todayLabelPaint : meters > 0 ? labelPaint : restLabelPaint);

            float trackTop = centerY - trackHeight / 2f;
            trackPaint.setColor(lane);
            canvas.drawRoundRect(new RectF(trackLeft, trackTop, trackLeft + trackWidth,
                    trackTop + trackHeight), trackHeight / 2f, trackHeight / 2f, trackPaint);
            if (meters > 0 && maxDayM > 0) {
                float width = (float) (trackWidth * Math.min(1, meters / maxDayM));
                fillPaint.setColor(isToday ? accent : bar);
                canvas.drawRoundRect(new RectF(trackLeft, trackTop, trackLeft + width,
                        trackTop + trackHeight), trackHeight / 2f, trackHeight / 2f, fillPaint);
            }

            String value = meters > 0 ? formatter.formatDistance(day.distance())
                    : context.getString(R.string.monthly_recap_value_none);
            canvas.drawText(fitText(distancePaint, value, distanceWidth),
                    right, baseline(centerY, distancePaint),
                    meters > 0 ? distancePaint : restDistancePaint);
        }

        // Supporting numbers: one divided 2x2, same idiom as the monthly recap.
        RectF statsRect = new RectF(left, statsTop, right, statsTop + statsHeight);
        Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardPaint.setColor(cardFill);
        canvas.drawRoundRect(statsRect, 20 * s, 20 * s, cardPaint);
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2 * s);
        borderPaint.setColor(divider);
        canvas.drawRoundRect(statsRect, 20 * s, 20 * s, borderPaint);
        float midX = (left + right) / 2f;
        float midY = statsTop + statsHeight / 2f;
        canvas.drawLine(midX, statsTop, midX, statsTop + statsHeight, borderPaint);
        canvas.drawLine(left, midY, right, midY, borderPaint);

        int weeks = summary.weeklyStreak().consecutiveWeeks();
        String[] values = {
                String.valueOf(week.activeDays()),
                StringUtils.formatElapsedTime(week.movingTime()),
                formatter.formatDistance(summary.fourWeekWeeklyAverage()),
                weeks > 0 ? context.getString(R.string.weekly_share_streak_value, weeks)
                        : context.getString(R.string.monthly_recap_value_none)
        };
        String[] labels = {
                context.getString(R.string.weekly_share_active_days),
                context.getString(R.string.stats_moving_time),
                context.getString(R.string.weekly_share_four_week),
                context.getString(R.string.weekly_share_streak)
        };
        Paint valuePaint = textPaint(ink, 42 * s, display, transparent);
        Paint statLabelPaint = textPaint(muted, 20 * s, sans, transparent);
        float columnWidth = (right - left) / 2f;
        for (int i = 0; i < 4; i++) {
            float cellLeft = left + (i % 2) * columnWidth;
            float cellTop = statsTop + (i / 2) * (statsHeight / 2f);
            canvas.drawText(fitText(valuePaint, values[i], columnWidth - 48 * s),
                    cellLeft + 24 * s, cellTop + 68 * s, valuePaint);
            canvas.drawText(fitText(statLabelPaint, labels[i], columnWidth - 48 * s),
                    cellLeft + 24 * s, cellTop + 104 * s, statLabelPaint);
        }

        Paint brandPaint = textPaint(muted, 22 * s, mono, transparent);
        String brand = context.getString(R.string.app_name);
        canvas.drawText(brand, right - brandPaint.measureText(brand), brandBaseline, brandPaint);

        return bitmap;
    }

    private static float baseline(float centerY, Paint paint) {
        Paint.FontMetrics metrics = paint.getFontMetrics();
        return centerY - (metrics.ascent + metrics.descent) / 2f;
    }

    private static void drawBackground(Context context, Canvas canvas,
                                       TrackShareImageGenerator.Background background,
                                       int widthPx, int heightPx) {
        if (background == TrackShareImageGenerator.Background.TRANSPARENT) {
            return;
        }
        Paint paint = new Paint();
        if (background == TrackShareImageGenerator.Background.LIGHT) {
            paint.setShader(new LinearGradient(0, 0, 0, heightPx,
                    0xFFFFFFFF, 0xFFE4E4E4, Shader.TileMode.CLAMP));
        } else {
            paint.setShader(new LinearGradient(0, 0, 0, heightPx,
                    ContextCompat.getColor(context, R.color.thumb_gradient_start),
                    ContextCompat.getColor(context, R.color.thumb_gradient_end),
                    Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0, 0, widthPx, heightPx, paint);
    }

    private static Paint textPaint(int color, float size, Typeface typeface, boolean shadow) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setTypeface(typeface);
        if (shadow) {
            paint.setShadowLayer(4, 0, 2, 0xCC000000);
        }
        return paint;
    }

    private static Typeface font(Context context, int resId, Typeface fallback) {
        try {
            Typeface typeface = ResourcesCompat.getFont(context, resId);
            return typeface != null ? typeface : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static String fitText(Paint paint, String text, float maxWidth) {
        if (paint.measureText(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "…";
        int end = text.length();
        while (end > 1 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--;
        }
        return text.substring(0, end) + ellipsis;
    }
}

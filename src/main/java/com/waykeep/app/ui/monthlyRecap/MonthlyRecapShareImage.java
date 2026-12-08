package com.waykeep.app.ui.monthlyRecap;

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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.waykeep.app.R;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.settings.UnitSystem;
import com.waykeep.app.share.TrackShareImageGenerator;
import com.waykeep.app.util.StringUtils;

/**
 * Share card for the recap concept A: month distance leads, the heat calendar shows the month's
 * shape, and the same 2x2 supporting numbers sit below. Renders synchronously; call off the UI thread.
 */
public final class MonthlyRecapShareImage {

    private static final DateTimeFormatter MONTH_TITLE = DateTimeFormatter.ofPattern("MMMM yyyy");
    private static final int GAP = 10;

    private MonthlyRecapShareImage() {
    }

    public static Bitmap render(@NonNull Context context, @NonNull YearMonth month,
                                @NonNull List<Track> tracks,
                                @NonNull TrackShareImageGenerator.Background background,
                                int widthPx, int heightPx) {
        UnitSystem unitSystem = PreferencesUtils.getUnitSystem();
        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setUnit(unitSystem)
                .setDecimalPlaces(1)
                .build(context);

        Distance total = Distance.ZERO;
        long movingSeconds = 0;
        double gain = 0;
        boolean hasGain = false;
        Map<Integer, Distance> dayDistance = new HashMap<>();
        for (Track track : tracks) {
            Distance distance = track.statistics().totalDistance();
            total = total.plus(distance);
            movingSeconds += track.statistics().movingDuration().getSeconds();
            dayDistance.merge(track.startTime().getDayOfMonth(), distance, Distance::plus);
            if (track.statistics().altitudeGainLoss() != null) {
                gain += track.statistics().altitudeGainLoss().gain_m();
                hasGain = true;
            }
        }
        Distance best = Distance.ZERO;
        int bestDay = 0;
        double maxDayM = 0;
        for (Map.Entry<Integer, Distance> entry : dayDistance.entrySet()) {
            double dayM = entry.getValue().toM();
            if (dayM > maxDayM) {
                maxDayM = dayM;
            }
            if (entry.getValue().greaterThan(best)) {
                best = entry.getValue();
                bestDay = entry.getKey();
            }
        }

        boolean light = background == TrackShareImageGenerator.Background.LIGHT;
        boolean transparent = background == TrackShareImageGenerator.Background.TRANSPARENT;
        int ink = light ? 0xFF1A1A1A : 0xFFE8EDEA;
        int muted = light ? 0x99000000 : 0xB3FFFFFF;
        int accent = light ? 0xFF007A87 : 0xFF00E5FF;
        int lane = light ? 0xFFC9D3CD : 0xFF232B29;
        int outline = light ? 0x33000000 : 0x40FFFFFF;
        int cardFill = light ? 0x0D000000 : 0x17FFFFFF;
        int restFill = light ? 0xFFDFE6E1 : 0xFF121617;
        int heatText = light ? 0xFF17201C : 0xFFCFE6E4;
        int heatTextStrong = light ? 0xFFFFFFFF : 0xFF00161A;
        int[] heats = light
                ? new int[]{0xFFDAE8E6, 0xFFB3D2CF, 0xFF7FB8B8, 0xFF007A87}
                : new int[]{0xFF0F3433, 0xFF145055, 0xFF0E7C85, 0xFF00C2D1};

        Typeface display = font(context, R.font.barlow_condensed_bold, Typeface.DEFAULT_BOLD);
        Typeface sans = font(context, R.font.inter, Typeface.DEFAULT);
        Typeface mono = font(context, R.font.jetbrains_mono, Typeface.MONOSPACE);

        Bitmap bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawBackground(context, canvas, background, widthPx, heightPx);

        float pad = 64;
        float left = pad;
        float right = widthPx - pad;
        float gridWidth = right - left;
        float top = pad;

        Paint kickerPaint = textPaint(muted, 22, mono, transparent);
        Paint titlePaint = textPaint(ink, 44, Typeface.create(sans, Typeface.BOLD), transparent);
        Paint heroPaint = textPaint(ink, 150, display, transparent);
        Paint unitPaint = textPaint(muted, 42, sans, transparent);
        Paint metaPaint = textPaint(muted, 24, mono, transparent);

        canvas.drawText(context.getString(R.string.monthly_recap_title).toUpperCase(Locale.getDefault()),
                left, top + 20, kickerPaint);
        top += 44;
        canvas.drawText(month.format(MONTH_TITLE), left, top + 42, titlePaint);
        top += 66;

        Pair<String, String> distanceParts = formatter.getDistanceParts(total);
        canvas.drawText(distanceParts.first, left, top + 122, heroPaint);
        canvas.drawText(distanceParts.second, left + heroPaint.measureText(distanceParts.first) + 10,
                top + 122, unitPaint);
        top += 140;

        StringBuilder meta = new StringBuilder();
        meta.append(context.getResources().getQuantityString(
                R.plurals.monthly_recap_activity_count, tracks.size(), tracks.size()));
        meta.append(" · ").append(context.getString(R.string.monthly_recap_meta_moving,
                StringUtils.formatElapsedTime(java.time.Duration.ofSeconds(movingSeconds))));
        if (hasGain) {
            meta.append(" · ").append(context.getString(R.string.monthly_recap_meta_up,
                    StringUtils.formatAltitude(context, (float) gain, unitSystem)));
        }
        canvas.drawText(meta.toString(), left, top + 22, metaPaint);
        top += 44;

        double weeklyM = PreferencesUtils.getWeeklyGoalDistance().toM();
        if (weeklyM > 0) {
            double monthGoalM = weeklyM * month.lengthOfMonth() / 7.0;
            int percent = (int) Math.round(100.0 * total.toM() / monthGoalM);
            Paint percentPaint = textPaint(accent, 23, Typeface.create(sans, Typeface.BOLD), transparent);
            Paint goalPaint = textPaint(muted, 23, sans, transparent);
            canvas.drawText(context.getString(R.string.monthly_recap_goal_percent, percent),
                    left, top + 20, percentPaint);
            canvas.drawText(context.getString(R.string.monthly_recap_goal_of,
                            formatter.formatDistance(Distance.of(monthGoalM))),
                    left + percentPaint.measureText(
                            context.getString(R.string.monthly_recap_goal_percent, percent)) + 6,
                    top + 20, goalPaint);
            int days = daysIn(month);
            String daysText = context.getResources().getQuantityString(
                    R.plurals.monthly_recap_days_in, days, days);
            canvas.drawText(daysText, right - goalPaint.measureText(daysText), top + 20, goalPaint);

            float barTop = top + 34;
            Paint lanePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            lanePaint.setColor(lane);
            canvas.drawRoundRect(new RectF(left, barTop, right, barTop + 8), 4, 4, lanePaint);
            Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            fillPaint.setColor(accent);
            float fillRight = left + gridWidth * Math.min(1f, percent / 100f);
            canvas.drawRoundRect(new RectF(left, barTop, fillRight, barTop + 8), 4, 4, fillPaint);
            top += 58;
        }

        // Heat calendar: weekday header, then the real month grid.
        LocalDate first = month.atDay(1);
        int leading = first.getDayOfWeek().getValue() - 1;
        int cellCount = leading + month.lengthOfMonth();
        int rows = (cellCount + 6) / 7;
        LocalDate gridStart = first.minusDays(leading);

        Paint weekdayPaint = textPaint(muted, 20, mono, transparent);
        weekdayPaint.setTextAlign(Paint.Align.CENTER);
        float cellWidth = (gridWidth - 6f * GAP) / 7f;
        for (int i = 0; i < 7; i++) {
            String label = DayOfWeek.of(i + 1).getDisplayName(TextStyle.NARROW, Locale.getDefault());
            canvas.drawText(label, left + i * (cellWidth + GAP) + cellWidth / 2f, top + 18, weekdayPaint);
        }
        top += 34;

        float statsHeight = 190;
        float statsTop = heightPx - pad - 56 - statsHeight;
        float cellHeight = Math.min(96f, (statsTop - 40 - top - (rows - 1) * GAP) / rows);

        Paint dayPaint = textPaint(ink, 30, sans, transparent);
        dayPaint.setTextAlign(Paint.Align.CENTER);
        Paint todayStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        todayStroke.setStyle(Paint.Style.STROKE);
        todayStroke.setStrokeWidth(4);
        todayStroke.setColor(ink);
        Paint cellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        LocalDate today = LocalDate.now();
        for (int i = 0; i < rows * 7; i++) {
            LocalDate date = gridStart.plusDays(i);
            boolean inMonth = YearMonth.from(date).equals(month);
            boolean isToday = date.equals(today);
            boolean future = date.isAfter(today);
            Distance day = inMonth ? dayDistance.get(date.getDayOfMonth()) : null;
            boolean active = day != null && day.toM() > 0;
            int level = active ? heatLevel(day.toM(), maxDayM) : 0;

            float x = left + (i % 7) * (cellWidth + GAP);
            float y = top + (i / 7) * (cellHeight + GAP);
            RectF cell = new RectF(x, y, x + cellWidth, y + cellHeight);

            int fill = 0;
            int textColor = muted;
            if (inMonth && active) {
                fill = heats[level - 1];
                textColor = level >= 4 ? heatTextStrong : heatText;
            } else if (inMonth && !future) {
                fill = restFill;
            }
            if (fill != 0) {
                cellPaint.setColor(fill);
                canvas.drawRoundRect(cell, 16, 16, cellPaint);
            }
            if (isToday) {
                RectF ring = new RectF(cell);
                ring.inset(2, 2);
                canvas.drawRoundRect(ring, 14, 14, todayStroke);
                if (!active) {
                    textColor = ink;
                }
            }
            if (!inMonth) {
                textColor = withAlpha(muted, 0x72);
            } else if (future) {
                textColor = withAlpha(muted, 0x8C);
            }
            dayPaint.setColor(textColor);
            drawCentered(canvas, String.valueOf(date.getDayOfMonth()), cell.centerX(), cell.centerY(), dayPaint);
        }
        top += rows * cellHeight + (rows - 1) * GAP;

        // Supporting numbers: one divided 2x2.
        float statsLeft = left;
        float statsRight = right;
        Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardPaint.setColor(cardFill);
        canvas.drawRoundRect(new RectF(statsLeft, statsTop, statsRight, statsTop + statsHeight), 20, 20, cardPaint);
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2);
        borderPaint.setColor(outline);
        canvas.drawRoundRect(new RectF(statsLeft, statsTop, statsRight, statsTop + statsHeight), 20, 20, borderPaint);
        float midX = (statsLeft + statsRight) / 2f;
        float midY = statsTop + statsHeight / 2f;
        canvas.drawLine(midX, statsTop, midX, statsTop + statsHeight, borderPaint);
        canvas.drawLine(statsLeft, midY, statsRight, midY, borderPaint);

        Paint valuePaint = textPaint(ink, 44, display, transparent);
        Paint labelPaint = textPaint(muted, 21, sans, transparent);
        String elevation = hasGain
                ? StringUtils.formatAltitude(context, (float) gain, unitSystem)
                : context.getString(R.string.monthly_recap_value_none);
        String bestLabel = bestDay > 0
                ? context.getString(R.string.monthly_recap_best_day,
                month.atDay(bestDay).getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.getDefault())
                        + " " + bestDay)
                : context.getString(R.string.monthly_recap_best_day_none);
        String[] values = {
                String.valueOf(tracks.size()),
                StringUtils.formatElapsedTime(java.time.Duration.ofSeconds(movingSeconds)),
                elevation,
                bestDay > 0 ? formatter.formatDistance(best) : context.getString(R.string.monthly_recap_value_none)
        };
        String[] labels = {
                context.getString(R.string.monthly_recap_activities),
                context.getString(R.string.stats_moving_time),
                context.getString(R.string.monthly_recap_elevation_gain),
                bestLabel
        };
        float columnWidth = (statsRight - statsLeft) / 2f;
        for (int i = 0; i < 4; i++) {
            float cellLeft = statsLeft + (i % 2) * columnWidth;
            float cellTop = statsTop + (i / 2) * (statsHeight / 2f);
            canvas.drawText(fitText(valuePaint, values[i], columnWidth - 48),
                    cellLeft + 24, cellTop + 56, valuePaint);
            canvas.drawText(fitText(labelPaint, labels[i], columnWidth - 48),
                    cellLeft + 24, cellTop + 90, labelPaint);
        }

        Paint brandPaint = textPaint(muted, 22, mono, transparent);
        String brand = context.getString(R.string.app_name);
        canvas.drawText(brand, right - brandPaint.measureText(brand), heightPx - pad + 8, brandPaint);

        return bitmap;
    }

    private static int daysIn(YearMonth month) {
        YearMonth now = YearMonth.now();
        if (month.equals(now)) {
            return LocalDate.now().getDayOfMonth();
        }
        return month.isBefore(now) ? month.lengthOfMonth() : 0;
    }

    private static int heatLevel(double dayM, double maxM) {
        if (dayM <= 0 || maxM <= 0) {
            return 0;
        }
        double ratio = dayM / maxM;
        if (ratio <= 0.25) {
            return 1;
        }
        if (ratio <= 0.5) {
            return 2;
        }
        return ratio <= 0.75 ? 3 : 4;
    }

    private static void drawBackground(Context context, Canvas canvas,
                                       TrackShareImageGenerator.Background background,
                                       int widthPx, int heightPx) {
        if (background == TrackShareImageGenerator.Background.TRANSPARENT) {
            return;
        }
        Paint paint = new Paint();
        if (background == TrackShareImageGenerator.Background.LIGHT) {
            paint.setShader(new LinearGradient(0, 0, 0, heightPx, 0xFFFFFFFF, 0xFFE4E4E4, Shader.TileMode.CLAMP));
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

    private static void drawCentered(Canvas canvas, String text, float cx, float cy, Paint paint) {
        Paint.FontMetrics metrics = paint.getFontMetrics();
        canvas.drawText(text, cx, cy - (metrics.ascent + metrics.descent) / 2f, paint);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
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

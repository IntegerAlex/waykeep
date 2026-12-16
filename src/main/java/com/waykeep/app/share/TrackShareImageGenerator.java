package com.waykeep.app.share;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.Pair;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.waykeep.app.R;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.data.models.Speed;
import com.waykeep.app.data.models.SpeedFormatter;
import com.waykeep.app.data.models.Statistics;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.settings.UnitSystem;
import com.waykeep.app.util.RouteSampler;
import com.waykeep.app.util.StringUtils;

/**
 * Renders a Strava-style shareable stat card: route polyline plus key stats on a dark card.
 * Runs synchronously; callers must invoke off the UI thread.
 */
public class TrackShareImageGenerator {

    public enum Style {
        ROUTE_ONLY,
        STATS_CARD
    }

    public enum Background {
        DARK,
        LIGHT,
        TRANSPARENT,
        MAP_TINT
    }

    public record StatCard(@NonNull String value, @NonNull String label) {
    }

    /**
     * Resolved colors for one background. Text is derived per background, never user-picked.
     * The palette is the Waykeep share-card identity: midnight/off-white grounds, cyan route.
     */
    private record CardTheme(int textPrimary, int textSecondary, int cardFill, int placeholder, int route) {
    }

    // Share-card identity, fixed on purpose: an exported image does not follow the app theme.
    private static final int MIDNIGHT = 0xFF05090F;
    private static final int OFF_WHITE = 0xFFF6F4EF;
    private static final int CYAN_DARK = 0xFF00E5FF;
    private static final int CYAN_LIGHT = 0xFF007A87;

    private TrackShareImageGenerator() {
    }

    private static final String PREFS = "share_image_options";
    private static final String PREF_BACKGROUND = "background";
    private static final String PREF_INCLUDE_TITLE = "include_title";
    private static final String PREF_STATS = "stats";

    public static Background loadBackground(@NonNull Context context) {
        try {
            return Background.valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(PREF_BACKGROUND, Background.DARK.name()));
        } catch (IllegalArgumentException e) {
            return Background.DARK;
        }
    }

    public static void saveBackground(@NonNull Context context, @NonNull Background background) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(PREF_BACKGROUND, background.name()).apply();
    }

    public static boolean loadIncludeTitle(@NonNull Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(PREF_INCLUDE_TITLE, ShareHeader.DEFAULT_INCLUDE_TITLE);
    }

    public static void saveIncludeTitle(@NonNull Context context, boolean includeTitle) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(PREF_INCLUDE_TITLE, includeTitle).apply();
    }

    /**
     * The stats this track can offer, in display order: the three headline numbers, plus
     * elevation when the track has altitude data. Heart rate is never offered
     * ({@link ShareStatsPolicy#includeHeartRate()}).
     */
    public static List<ShareStat> availableStats(@NonNull Track track) {
        List<ShareStat> stats = new java.util.ArrayList<>(
                List.of(ShareStat.DISTANCE, ShareStat.MOVING_TIME, ShareStat.PACE));
        if (track.statistics().altitudeGainLoss() != null) {
            stats.add(ShareStat.ELEVATION);
        }
        return stats;
    }

    private static final Set<ShareStat> DEFAULT_STATS =
            java.util.EnumSet.of(ShareStat.DISTANCE, ShareStat.MOVING_TIME, ShareStat.PACE);

    public static Set<ShareStat> loadStats(@NonNull Context context) {
        Set<String> stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(PREF_STATS, null);
        if (stored == null) {
            return java.util.EnumSet.copyOf(DEFAULT_STATS);
        }
        return parseStats(stored);
    }

    /**
     * Stored names to stats, in display order. Unknown names are ignored (a stat can be
     * removed in a later version); an empty result falls back to the defaults.
     */
    static Set<ShareStat> parseStats(@NonNull Set<String> stored) {
        Set<ShareStat> stats = java.util.EnumSet.noneOf(ShareStat.class);
        for (String name : stored) {
            try {
                stats.add(ShareStat.valueOf(name));
            } catch (IllegalArgumentException ignored) {
                // Unknown stat from another version.
            }
        }
        return stats.isEmpty() ? java.util.EnumSet.copyOf(DEFAULT_STATS) : stats;
    }

    public static void saveStats(@NonNull Context context, @NonNull Set<ShareStat> stats) {
        Set<String> names = new java.util.HashSet<>();
        for (ShareStat stat : stats) {
            names.add(stat.name());
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet(PREF_STATS, names).apply();
    }

    public static List<StatCard> buildStats(@NonNull Context context, @NonNull Track track) {
        return buildStats(context, track, null);
    }

    /**
     * @param selectedStats which stats to keep, or null for all available ones
     */
    public static List<StatCard> buildStats(@NonNull Context context, @NonNull Track track,
                                            @Nullable Set<ShareStat> selectedStats) {
        Statistics stats = track.statistics();
        UnitSystem unitSystem = PreferencesUtils.getUnitSystem();
        boolean reportSpeed = PreferencesUtils.isReportSpeed(track);
        List<ShareStat> available = availableStats(track);

        List<StatCard> cards = new java.util.ArrayList<>();
        DistanceFormatter distanceFormatter = DistanceFormatter.Builder().setUnit(unitSystem).build(context);
        if (isSelected(ShareStat.DISTANCE, available, selectedStats)) {
            cards.add(new StatCard(
                    distanceFormatter.formatDistance(stats.totalDistance()),
                    context.getString(R.string.stats_distance)));
        }

        if (isSelected(ShareStat.MOVING_TIME, available, selectedStats)) {
            cards.add(new StatCard(
                    StringUtils.formatElapsedTime(stats.movingDuration()),
                    context.getString(R.string.stats_moving_time)));
        }

        if (isSelected(ShareStat.PACE, available, selectedStats)) {
            Speed moving = stats.getAverageMovingSpeed();
            SpeedFormatter paceFormatter = SpeedFormatter.Builder()
                    .setUnit(unitSystem)
                    .setReportSpeedOrPace(reportSpeed)
                    .build(context);
            Pair<String, String> paceParts = paceFormatter.getSpeedParts(moving);
            cards.add(new StatCard(
                    context.getString(R.string.speed_with_unit, paceParts.first, paceParts.second),
                    context.getString(reportSpeed ? R.string.stats_speed : R.string.stats_pace)));
        }

        if (isSelected(ShareStat.ELEVATION, available, selectedStats)) {
            Pair<String, String> altitudeParts = StringUtils.getAltitudeParts(
                    context, (float) stats.altitudeGainLoss().gain_m(), unitSystem);
            cards.add(new StatCard(
                    context.getString(R.string.altitude_with_unit, altitudeParts.first, altitudeParts.second),
                    context.getString(R.string.share_image_stat_elevation_gain)));
        }
        return cards;
    }

    private static boolean isSelected(ShareStat stat, List<ShareStat> available,
                                      @Nullable Set<ShareStat> selectedStats) {
        return available.contains(stat) && (selectedStats == null || selectedStats.contains(stat));
    }

    /**
     * @param widthPx  target width, e.g. 1080
     * @param heightPx target height, e.g. 1350 (4:5) or 1920 (9:16)
     */
    public static Bitmap render(@NonNull Context context, @NonNull Track track,
                               @NonNull RouteSampler.Route route, @NonNull Style style,
                               @NonNull Background background, boolean includeTitle,
                               int widthPx, int heightPx) {
        return render(context, track, route, style, background, includeTitle, null, widthPx, heightPx);
    }

    /**
     * @param selectedStats which stats to keep, or null for all available ones
     */
    public static Bitmap render(@NonNull Context context, @NonNull Track track,
                               @NonNull RouteSampler.Route route, @NonNull Style style,
                               @NonNull Background background, boolean includeTitle,
                               @Nullable Set<ShareStat> selectedStats, int widthPx, int heightPx) {
        String subtitle = ShareHeader.timestamp(track.startTime());
        List<StatCard> cards = style == Style.STATS_CARD ? buildStats(context, track, selectedStats) : List.of();
        return renderCard(context, ShareHeader.title(track.name(), includeTitle), subtitle, route.points(), cards,
                style == Style.ROUTE_ONLY, background,
                background == Background.MAP_TINT ? MapTileFetcher.attribution() : null,
                widthPx, heightPx);
    }

    /**
     * Renders a stats-only card (e.g. monthly recap): title, subtitle, stat grid, no route.
     */
    public static Bitmap renderStats(@NonNull Context context, @NonNull String title,
                                    @NonNull String subtitle, @NonNull List<StatCard> cards,
                                    @NonNull Background background, int widthPx, int heightPx) {
        return renderCard(context, title, subtitle, List.of(), cards, false, background, null, widthPx, heightPx);
    }

    private static CardTheme themeFor(Background background) {
        return switch (background) {
            case LIGHT -> new CardTheme(0xFF0B1218, 0xFF68737A, 0x14000000, 0x5968737A, CYAN_LIGHT);
            case TRANSPARENT -> new CardTheme(0xFFFFFFFF, 0xE6FFFFFF, 0x40000000, 0x59FFFFFF, CYAN_DARK);
            case DARK, MAP_TINT -> new CardTheme(0xFFEDF4F5, 0xFF7C8F99, 0x26FFFFFF, 0x59FFFFFF, CYAN_DARK);
        };
    }

    private static void drawBackground(@NonNull Context context, @NonNull Canvas canvas,
                                      @NonNull Background background, int widthPx, int heightPx, float density) {
        if (background == Background.TRANSPARENT) {
            return;
        }
        Paint paint = new Paint();
        paint.setColor(background == Background.LIGHT ? OFF_WHITE : MIDNIGHT);
        canvas.drawRect(0, 0, widthPx, heightPx, paint);
    }

    /**
     * Darkens the basemap so the title and stat values stay readable: light at the top,
     * nearly opaque behind the stats grid.
     */
    private static void drawMapScrim(@NonNull Canvas canvas, int widthPx, int heightPx) {
        Paint paint = new Paint();
        paint.setShader(new LinearGradient(0, 0, 0, heightPx, 0x66000000, 0xD9000000, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, widthPx, heightPx, paint);
    }

    private static Bitmap renderCard(@NonNull Context context, @NonNull String title,
                                    @NonNull String subtitle, @NonNull List<RouteSampler.LatLon> routePoints,
                                    @NonNull List<StatCard> cards, boolean routeOnly,
                                    @NonNull Background background, @Nullable String attribution,
                                    int widthPx, int heightPx) {
        float density = context.getResources().getDisplayMetrics().density;
        float scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;
        CardTheme theme = themeFor(background);

        Bitmap bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        float padding = 48 * density;

        // Header layout: optional title, timestamp. The brand lockup sits at the bottom edge.
        float mastheadSize = 19 * scaledDensity;
        float markSize = mastheadSize * 1.2f;
        float brandBand = Math.max(markSize, mastheadSize) + 20 * scaledDensity;
        float titleSize = 46 * scaledDensity;
        float stampSize = 14 * scaledDensity;
        float y = padding;
        float titleTop = y;
        if (!title.isEmpty()) {
            y += titleSize + 12 * scaledDensity;
        }
        float stampTop = y;
        y += stampSize + 24 * scaledDensity;

        // Layout first: the map is fetched for the whole card, but the route stays in the
        // composition area above the stats.
        float routeTop = y;
        float statsBottom = heightPx - padding - brandBand;
        // The route fills down to the stats row (up to the grid's max cell height), so no
        // dead band opens between the two; on short cards the grid compresses instead.
        float routeBottom = routeOnly || cards.isEmpty()
                ? statsBottom
                : Math.max(heightPx * 0.52f, statsBottom - 170 * density - 24 * density);

        // MAP_TINT is a full-bleed background like LIGHT/DARK, not a thumbnail inside the card.
        Bitmap mapBitmap = null;
        MapTileFetcher.Fit mapFit = null;
        if (background == Background.MAP_TINT && !routePoints.isEmpty() && routeBottom > routeTop) {
            try {
                MapTileFetcher.MapResult map = MapTileFetcher.render(context, routePoints, widthPx, heightPx,
                        0, Math.round(routeTop), widthPx, Math.round(routeBottom - routeTop));
                if (map != null) {
                    mapBitmap = map.bitmap;
                    mapFit = map.fit;
                }
            } catch (RuntimeException ignored) {
                // Fall back to the plain gradient: a share card must never fail to render.
            }
        }

        drawBackground(context, canvas, background, widthPx, heightPx, density);
        if (mapBitmap != null) {
            canvas.drawBitmap(mapBitmap, 0, 0, null);
            mapBitmap.recycle();
            drawMapScrim(canvas, widthPx, heightPx);
            drawRouteMercator(canvas, routePoints, mapFit, 0, 0, theme.route(), density);
        }

        boolean shadowed = background == Background.TRANSPARENT;
        Typeface barlow = ResourcesCompat.getFont(context, R.font.barlow_condensed_bold);
        Typeface inter = ResourcesCompat.getFont(context, R.font.inter);
        if (barlow == null) {
            barlow = Typeface.create(Typeface.DEFAULT, Typeface.BOLD);
        }
        if (inter == null) {
            inter = Typeface.DEFAULT;
        }

        Paint titlePaint = textPaint(theme.textPrimary(), titleSize, barlow, shadowed, density);
        if (!title.isEmpty()) {
            canvas.drawText(fitText(titlePaint, title.toUpperCase(Locale.ENGLISH), widthPx - 2 * padding, 24 * scaledDensity),
                    padding, titleTop + titleSize, titlePaint);
        }

        Paint subtitlePaint = textPaint(theme.textSecondary(), stampSize, inter, shadowed, density);
        canvas.drawText(fitText(subtitlePaint, subtitle, widthPx - 2 * padding, 10 * scaledDensity),
                padding, stampTop + stampSize, subtitlePaint);

        if (!routePoints.isEmpty() || routeOnly) {
            if (mapBitmap == null) {
                drawRoute(canvas, routePoints, padding, routeTop, widthPx - padding, routeBottom,
                        theme.route(), theme.placeholder(), density);
            }
            y = routeBottom + 24 * density;
        }

        if (!cards.isEmpty()) {
            drawStatsGrid(canvas, cards, padding, y,
                    widthPx - padding, statsBottom, theme, barlow, inter, scaledDensity, density, shadowed);
        }

        Paint brandPaint = textPaint(theme.textPrimary(), mastheadSize, barlow, shadowed, density);
        brandPaint.setLetterSpacing(0.16f);
        drawWordmark(canvas, theme, context.getString(R.string.app_name).toUpperCase(Locale.ENGLISH),
                padding, heightPx - padding - markSize, mastheadSize, brandPaint, shadowed, density);

        if (attribution != null) {
            Paint attributionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            attributionPaint.setColor(theme.textSecondary());
            attributionPaint.setTextSize(10 * scaledDensity);
            if (background == Background.TRANSPARENT) {
                attributionPaint.setShadowLayer(4 * density, 0, 2 * density, 0xCC000000);
            }
            canvas.drawText(attribution, widthPx - padding - attributionPaint.measureText(attribution),
                    heightPx - padding, attributionPaint);
        }

        return bitmap;
    }

    private static void drawRoute(Canvas canvas, List<RouteSampler.LatLon> points,
                                 float left, float top, float right, float bottom,
                                 int color, int placeholderColor, float density) {
        if (points.size() < 2) {
            Paint empty = new Paint(Paint.ANTI_ALIAS_FLAG);
            empty.setColor(placeholderColor);
            empty.setTextSize(18 * density);
            empty.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("—", (left + right) / 2f, (top + bottom) / 2f, empty);
            return;
        }

        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        double minLon = Double.MAX_VALUE, maxLon = -Double.MAX_VALUE;
        for (RouteSampler.LatLon p : points) {
            minLat = Math.min(minLat, p.latitude());
            maxLat = Math.max(maxLat, p.latitude());
            minLon = Math.min(minLon, p.longitude());
            maxLon = Math.max(maxLon, p.longitude());
        }

        double midLatRad = Math.toRadians((minLat + maxLat) / 2.0);
        double lonScale = Math.cos(midLatRad);
        double routeWidth = Math.max((maxLon - minLon) * lonScale, 1e-9);
        double routeHeight = Math.max(maxLat - minLat, 1e-9);
        double scale = Math.min((right - left) / routeWidth, (bottom - top) / routeHeight);

        float offsetX = (float) ((left + right - routeWidth * scale) / 2.0);
        float offsetY = (float) ((top + bottom - routeHeight * scale) / 2.0);

        Path path = new Path();
        for (int i = 0; i < points.size(); i++) {
            float x = (float) (offsetX + (points.get(i).longitude() - minLon) * lonScale * scale);
            float y = (float) (offsetY + (maxLat - points.get(i).latitude()) * scale);
            if (i == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }

        // Soft glow under the line.
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setStrokeJoin(Paint.Join.ROUND);
        glow.setColor(color);
        glow.setAlpha(45);
        glow.setStrokeWidth(5 * density);
        canvas.drawPath(path, glow);

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        paint.setStrokeWidth(1.6f * density);
        canvas.drawPath(path, paint);
    }

    /**
     * Draws the route in the same mercator projection as a fetched tile backdrop,
     * with a light casing so it reads on top of real streets.
     */
    private static void drawRouteMercator(Canvas canvas, List<RouteSampler.LatLon> points,
                                         MapTileFetcher.Fit fit, float left, float top,
                                         int color, float density) {
        Path path = new Path();
        float startX = 0;
        float startY = 0;
        for (int i = 0; i < points.size(); i++) {
            double[] m = MapTileFetcher.mercatorPx(points.get(i).longitude(), points.get(i).latitude(), fit.zoom);
            float x = (float) (left + m[0] * fit.scale + fit.offX);
            float y = (float) (top + m[1] * fit.scale + fit.offY);
            if (i == 0) {
                path.moveTo(x, y);
                startX = x;
                startY = y;
            } else {
                path.lineTo(x, y);
            }
        }

        Paint casing = new Paint(Paint.ANTI_ALIAS_FLAG);
        casing.setStyle(Paint.Style.STROKE);
        casing.setStrokeCap(Paint.Cap.ROUND);
        casing.setStrokeJoin(Paint.Join.ROUND);
        casing.setColor(0xE6FFFFFF);
        casing.setStrokeWidth(6 * density);
        canvas.drawPath(path, casing);

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        paint.setStrokeWidth(3 * density);
        canvas.drawPath(path, paint);

        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setStyle(Paint.Style.FILL);
        dot.setColor(color);
        canvas.drawCircle(startX, startY, 4 * density, dot);
    }

    /**
     * Stats as a race-results table: Barlow Condensed values over lowercase labels, one
     * centered cell per column, always a single row. Spacing alone separates the cells -
     * no rules, no boxes. One shared value size keeps the row consistent.
     */
    private static void drawStatsGrid(Canvas canvas, List<StatCard> cards,
                                     float left, float top, float right, float bottom,
                                     CardTheme theme, Typeface barlow, Typeface inter,
                                     float scaledDensity, float density, boolean shadowed) {
        if (cards.isEmpty()) {
            return;
        }
        int columns = cards.size();
        float gap = 12 * density;
        float cellWidth = (right - left - gap * (columns - 1)) / columns;
        float cellHeight = Math.min(bottom - top, 170 * density);
        // Sit the row on the bottom edge so it hugs the brand lockup instead of floating.
        float contentTop = bottom - cellHeight;

        Paint valuePaint = textPaint(theme.textPrimary(), 34 * scaledDensity, barlow, shadowed, density);
        Paint unitPaint = textPaint(theme.textPrimary(), 15 * scaledDensity, barlow, shadowed, density);
        Paint labelPaint = textPaint(theme.textSecondary(), 11 * scaledDensity, inter, shadowed, density);

        // Share the tightest cell's size so no two values in the row differ in size.
        float sharedScale = 1f;
        for (StatCard card : cards) {
            sharedScale = Math.min(sharedScale,
                    cellScale(card.value(), cellWidth, valuePaint, unitPaint, scaledDensity, density));
        }

        for (int i = 0; i < cards.size(); i++) {
            float cellLeft = left + i * (cellWidth + gap);
            drawStatCell(canvas, cards.get(i), cellLeft, contentTop, cellWidth, cellHeight,
                    sharedScale, valuePaint, unitPaint, labelPaint, scaledDensity, density);
        }
    }

    /**
     * How much the value type has to shrink to fit one cell, 1 when it fits at full size.
     */
    private static float cellScale(String text, float width, Paint valuePaint, Paint unitPaint,
                                   float scaledDensity, float density) {
        float numberSize = valuePaint.getTextSize();
        float unitSize = unitPaint.getTextSize();
        float minNumberSize = 16 * scaledDensity;
        float unitGap = 5 * density;
        float scale = 1f;
        for (String candidate : statValueCandidates(text)) {
            String[] parts = splitValueUnit(candidate);
            valuePaint.setTextSize(numberSize);
            unitPaint.setTextSize(unitSize);
            float candidateWidth = valuePaint.measureText(parts[0])
                    + (parts[1].isEmpty() ? 0 : unitGap + unitPaint.measureText(parts[1]));
            if (candidateWidth <= width) {
                return scale;
            }
            scale = Math.min(1f, Math.max(minNumberSize / numberSize, width / candidateWidth));
        }
        return scale;
    }

    /**
     * One stat: number and unit share a baseline, the unit set smaller; the label sits under
     * them. The unit is never chopped: shorter forms are tried first, then the cell shrinks.
     */
    private static void drawStatCell(Canvas canvas, StatCard card, float left, float top,
                                    float width, float height, float sharedScale,
                                    Paint valuePaint, Paint unitPaint,
                                    Paint labelPaint, float scaledDensity, float density) {
        float numberSize = valuePaint.getTextSize();
        float unitSize = unitPaint.getTextSize();
        float unitGap = 5 * density;

        String number = null;
        String unit = null;
        float scale = sharedScale;
        for (String candidate : statValueCandidates(card.value())) {
            String[] parts = splitValueUnit(candidate);
            valuePaint.setTextSize(numberSize * sharedScale);
            unitPaint.setTextSize(unitSize * sharedScale);
            float candidateWidth = valuePaint.measureText(parts[0])
                    + (parts[1].isEmpty() ? 0 : unitGap + unitPaint.measureText(parts[1]));
            if (candidateWidth <= width) {
                number = parts[0];
                unit = parts[1];
                break;
            }
            if (number == null) {
                // Remember the fullest form so it can be shrunk further when nothing fits.
                number = parts[0];
                unit = parts[1];
                scale = Math.min(sharedScale, Math.max(0.6f * sharedScale, width / candidateWidth * sharedScale));
            }
        }
        valuePaint.setTextSize(numberSize * scale);
        unitPaint.setTextSize(unitSize * scale);

        float numberWidth = valuePaint.measureText(number);
        float unitWidth = unit.isEmpty() ? 0 : unitGap + unitPaint.measureText(unit);
        if (numberWidth + unitWidth > width) {
            number = ellipsize(number, valuePaint, width);
            numberWidth = valuePaint.measureText(number);
        }
        float centerX = left + width / 2f;
        float startX = centerX - (numberWidth + unitWidth) / 2f;
        float baseline = top + height / 2f - 2 * density;
        canvas.drawText(number, startX, baseline, valuePaint);
        if (!unit.isEmpty()) {
            canvas.drawText(unit, startX + numberWidth + unitGap, baseline, unitPaint);
        }
        String label = card.label().toLowerCase(Locale.ENGLISH);
        canvas.drawText(label, centerX - labelPaint.measureText(label) / 2f,
                baseline + 18 * scaledDensity, labelPaint);
    }

    /**
     * Splits "142 bpm" into number and unit. A trailing token that starts with a digit
     * ("1h 04m") belongs to the value, not the unit.
     */
    static String[] splitValueUnit(String text) {
        int split = text.lastIndexOf(' ');
        if (split > 0 && split < text.length() - 1 && Character.isLetter(text.charAt(split + 1))) {
            return new String[]{text.substring(0, split), text.substring(split + 1)};
        }
        return new String[]{text, ""};
    }

    private static Paint textPaint(int color, float size, Typeface typeface, boolean shadowed, float density) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setTypeface(typeface);
        if (shadowed) {
            // Keeps text readable over any photo in the transparent export.
            paint.setShadowLayer(4 * density, 0, 2 * density, 0xCC000000);
        }
        return paint;
    }

    /**
     * The Waykeep lockup: the route-W mark beside the wordmark. The mark is drawn from a
     * 100x100 design box so it scales with the wordmark text. The start is a filled dot,
     * the finish an open ring.
     */
    private static void drawWordmark(Canvas canvas, CardTheme theme, String wordmark,
                                     float left, float top, float textSize, Paint wordmarkPaint,
                                     boolean shadowed, float density) {
        float markSize = textSize * 1.2f;
        float s = markSize / 100f;

        Paint markPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        markPaint.setColor(theme.textPrimary());
        markPaint.setStyle(Paint.Style.STROKE);
        markPaint.setStrokeCap(Paint.Cap.ROUND);
        markPaint.setStrokeJoin(Paint.Join.ROUND);
        markPaint.setStrokeWidth(7.5f * s);
        if (shadowed) {
            markPaint.setShadowLayer(4 * density, 0, 2 * density, 0xCC000000);
        }

        Path path = new Path();
        path.moveTo(left + 12 * s, top + 30 * s);
        path.lineTo(left + 30 * s, top + 74 * s);
        path.lineTo(left + 46 * s, top + 44 * s);
        path.lineTo(left + 62 * s, top + 78 * s);
        path.lineTo(left + 88 * s, top + 28 * s);
        canvas.drawPath(path, markPaint);

        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(theme.textPrimary());
        dot.setStyle(Paint.Style.FILL);
        canvas.drawCircle(left + 12 * s, top + 30 * s, 6.5f * s, dot);
        markPaint.setStrokeWidth(3.5f * s);
        canvas.drawCircle(left + 88 * s, top + 28 * s, 5.5f * s, markPaint);

        Paint.FontMetrics metrics = wordmarkPaint.getFontMetrics();
        float baseline = top + markSize / 2f - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(wordmark, left + markSize + textSize * 0.45f, baseline, wordmarkPaint);
    }

    /**
     * Fits text into maxWidth by shrinking the paint's text size first, and only
     * ellipsizes when even the floor size cannot hold the text. Keeps units and
     * activity types readable instead of chopping them ("6:10 min/…").
     * Mutates the paint's text size to the fitted size; call sites reset it.
     */
    private static String fitText(Paint paint, String text, float maxWidth, float minSize) {
        if (text == null) {
            return "";
        }
        float size = paint.getTextSize();
        float width = paint.measureText(text);
        if (width <= maxWidth) {
            return text;
        }
        paint.setTextSize(fittedSize(size, width, maxWidth, minSize));
        if (paint.measureText(text) <= maxWidth) {
            return text;
        }
        paint.setTextSize(minSize);
        return ellipsize(text, paint, maxWidth);
    }

    /**
     * Progressively shorter forms of a stat value, most complete first: the full text, then
     * the value with the pace unit's leading token ("min/km" -> "min"), then the value alone.
     * Only minute-based units are shortened: "12.3 km/h" must never become "12.3 km".
     */
    static java.util.List<String> statValueCandidates(String text) {
        java.util.List<String> candidates = new java.util.ArrayList<>();
        candidates.add(text);
        int split = text.lastIndexOf(' ');
        if (split <= 0) {
            return candidates;
        }
        String value = text.substring(0, split);
        String unit = text.substring(split + 1);
        int slash = unit.indexOf('/');
        if (slash > 0 && unit.substring(0, slash).endsWith("min")) {
            candidates.add(value + " " + unit.substring(0, slash));
        }
        candidates.add(value);
        return candidates;
    }

    /**
     * One-shot shrink: the largest size ≤ textSize whose linearly-scaled width fits
     * maxWidth, never below minSize. Callers must re-measure; if the text still
     * overflows at minSize it must be ellipsized.
     */
    static float fittedSize(float textSize, float measuredWidth, float maxWidth, float minSize) {
        if (measuredWidth <= maxWidth) {
            return textSize;
        }
        return Math.max(minSize, (float) Math.floor(textSize * maxWidth / measuredWidth));
    }

    private static String ellipsize(String text, Paint paint, float maxWidth) {
        if (text == null) {
            return "";
        }
        if (paint.measureText(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "…";
        int end = text.length();
        while (end > 0 && paint.measureText(text, 0, end) + paint.measureText(ellipsis) > maxWidth) {
            end--;
        }
        return text.substring(0, Math.max(end, 0)) + ellipsis;
    }
}

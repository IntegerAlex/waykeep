package com.waykeep.app.ui.trackmap;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.waykeep.app.R;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.TrackPointIterator;
import com.waykeep.app.data.models.Position;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.data.models.TrackPoint;
import com.waykeep.app.settings.PreferencesUtils;

/**
 * Renders a lightweight route thumbnail (no basemap) for a recorded track and caches it.
 * <p>
 * Reads track points on a background executor, draws the polyline onto a {@link Bitmap}, and
 * posts it back on the main thread. Results are cached in an {@link LruCache} keyed by
 * trackId + requested size + route color, so scrolling the feed does not re-query SQLite and
 * a color change renders fresh thumbnails instead of reusing the previous color.
 */
public class TrackThumbnailLoader {

    /** Target number of points used to draw the route (downsampled). */
    private static final int MAX_POINTS = 300;

    /** Slow end of the pace ramp; fast segments keep the route colour. */
    private static final int PACE_RAMP_SLOW_COLOR = 0xFFA7B3AD;

    private static final double METERS_PER_DEGREE = 111_320;

    private final ContentProviderUtils contentProviderUtils;
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cache;
    private final Context appContext;
    private final int strokeWidthPx;
    private final int paddingPx;

    public interface Callback {
        void onThumbnail(@Nullable Bitmap bitmap);
    }

    public TrackThumbnailLoader(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.contentProviderUtils = new ContentProviderUtils(appContext);

        float density = appContext.getResources().getDisplayMetrics().density;
        this.strokeWidthPx = Math.max(2, Math.round(3 * density));
        this.paddingPx = Math.round(12 * density);

        int maxSize = Math.min(4 * 1024 * 1024, (int) (Runtime.getRuntime().maxMemory() / 16));
        this.cache = new LruCache<>(maxSize) {
            @Override
            protected int sizeOf(@NonNull String key, @NonNull Bitmap value) {
                return value.getAllocationByteCount();
            }
        };
    }

    public void load(@NonNull Track.Id trackId, int widthPx, int heightPx, @NonNull Callback callback) {
        load(trackId, widthPx, heightPx, paddingPx, strokeWidthPx, false, null, callback);
    }

    /**
     * Loads a route with an explicit inset and stroke. The hero uses a larger inset and stroke
     * so the entire shape sits clearly inside the frame instead of touching its edges.
     */
    public void load(@NonNull Track.Id trackId, int widthPx, int heightPx, int insetPx,
                     int strokePx, @NonNull Callback callback) {
        load(trackId, widthPx, heightPx, insetPx, strokePx, false, null, callback);
    }

    /**
     * Loads the route coloured by pace: fast segments keep the route colour, slow ones fade
     * toward muted ink. The start marker stays in the route colour.
     */
    public void loadPaceColored(@NonNull Track.Id trackId, int widthPx, int heightPx, int insetPx,
                                int strokePx, @NonNull Callback callback) {
        load(trackId, widthPx, heightPx, insetPx, strokePx, true, null, callback);
    }

    /**
     * Pace-coloured route with a pin at {@code pinPosition} - used where the route is shown
     * as context for one point (a marker detail).
     */
    public void loadWithPin(@NonNull Track.Id trackId, int widthPx, int heightPx, int insetPx,
                            int strokePx, @NonNull Position pinPosition, @NonNull Callback callback) {
        load(trackId, widthPx, heightPx, insetPx, strokePx, true, pinPosition, callback);
    }

    private void load(@NonNull Track.Id trackId, int widthPx, int heightPx, int insetPx,
                      int strokePx, boolean paceColored, @Nullable Position pinPosition,
                      @NonNull Callback callback) {
        if (widthPx <= 0 || heightPx <= 0) {
            callback.onThumbnail(null);
            return;
        }

        RouteColor routeColor = PreferencesUtils.getRouteColor();
        int strokeColor = ContextCompat.getColor(appContext, routeColor.colorRes());
        String pin = pinPosition != null && pinPosition.hasLocation()
                ? ":" + Math.round(pinPosition.latitude() * 1e5) + "," + Math.round(pinPosition.longitude() * 1e5)
                : "";
        String key = trackId.id() + ":" + widthPx + "x" + heightPx + ":" + routeColor.name()
                + ":" + insetPx + ":" + strokePx + (paceColored ? ":pace" : "") + pin;
        Bitmap cached = cache.get(key);
        if (cached != null) {
            callback.onThumbnail(cached);
            return;
        }

        EXECUTOR.execute(() -> {
            Bitmap bitmap = render(trackId, widthPx, heightPx, strokeColor, insetPx, strokePx,
                    paceColored, pinPosition);
            if (bitmap != null) {
                cache.put(key, bitmap);
            }
            MAIN_HANDLER.post(() -> callback.onThumbnail(bitmap));
        });
    }

    public void evictAll() {
        cache.evictAll();
    }

    private Bitmap render(Track.Id trackId, int widthPx, int heightPx, int strokeColor,
                          int paddingPx, int strokeWidthPx, boolean paceColored,
                          @Nullable Position pinPosition) {
        List<double[]> points = new ArrayList<>();
        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        double minLon = Double.MAX_VALUE, maxLon = -Double.MAX_VALUE;

        try (TrackPointIterator iterator = contentProviderUtils.getTrackPointIterator(trackId, null)) {
            int total = iterator.getCount();
            int samplingFrequency = 1 + total / MAX_POINTS;
            int index = 0;
            while (iterator.hasNext()) {
                TrackPoint trackPoint = iterator.next();
                if (index++ % samplingFrequency != 0) {
                    continue;
                }
                if (!trackPoint.position().hasLocation()) {
                    continue;
                }
                double lat = trackPoint.position().latitude();
                double lon = trackPoint.position().longitude();
                points.add(new double[]{lat, lon, trackPoint.getTime().toEpochMilli()});
                minLat = Math.min(minLat, lat);
                maxLat = Math.max(maxLat, lat);
                minLon = Math.min(minLon, lon);
                maxLon = Math.max(maxLon, lon);
            }
        } catch (RuntimeException e) {
            return null;
        }

        if (points.size() < 2) {
            return null;
        }

        // Degrees -> roughly meters so the route is not distorted by longitude convergence.
        double midLatRad = Math.toRadians((minLat + maxLat) / 2.0);
        double lonScale = Math.cos(midLatRad);

        double routeWidth = (maxLon - minLon) * lonScale;
        double routeHeight = maxLat - minLat;

        double scaleX = (widthPx - 2.0 * paddingPx) / Math.max(routeWidth, 1e-9);
        double scaleY = (heightPx - 2.0 * paddingPx) / Math.max(routeHeight, 1e-9);
        double scale = Math.min(scaleX, scaleY);

        float offsetX = (float) ((widthPx - routeWidth * scale) / 2.0);
        float offsetY = (float) ((heightPx - routeHeight * scale) / 2.0);

        Path path = new Path();
        float[] xs = new float[points.size()];
        float[] ys = new float[points.size()];
        double[] times = new double[points.size()];
        for (int i = 0; i < points.size(); i++) {
            double lat = points.get(i)[0];
            double lon = points.get(i)[1];
            xs[i] = (float) (offsetX + (lon - minLon) * lonScale * scale);
            ys[i] = (float) (offsetY + (maxLat - lat) * scale);
            times[i] = points.get(i)[2];
            if (i == 0) {
                path.moveTo(xs[i], ys[i]);
            } else {
                path.lineTo(xs[i], ys[i]);
            }
        }

        Bitmap bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(strokeWidthPx);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(strokeColor);
        if (paceColored) {
            drawPaceSegments(canvas, paint, xs, ys, times, METERS_PER_DEGREE / scale, strokeColor);
        } else {
            canvas.drawPath(path, paint);
        }

        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setStyle(Paint.Style.FILL);
        dot.setColor(strokeColor);
        canvas.drawCircle(xs[0], ys[0], strokeWidthPx, dot);

        if (pinPosition != null && pinPosition.hasLocation()) {
            drawPin(canvas, (float) (offsetX + (pinPosition.longitude() - minLon) * lonScale * scale),
                    (float) (offsetY + (maxLat - pinPosition.latitude()) * scale));
        }

        return bitmap;
    }

    /** Marker pin: asphalt halo, light ring, accent dot - readable on any route colour. */
    private void drawPin(Canvas canvas, float x, float y) {
        float density = appContext.getResources().getDisplayMetrics().density;
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        halo.setStyle(Paint.Style.FILL);
        halo.setColor(0xFF0E1623);
        canvas.drawCircle(x, y, 8 * density, halo);

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.FILL);
        ring.setColor(0xFFE8EDEA);
        canvas.drawCircle(x, y, 5.5f * density, ring);

        Paint pin = new Paint(Paint.ANTI_ALIAS_FLAG);
        pin.setStyle(Paint.Style.FILL);
        pin.setColor(appContext.getColor(R.color.waykeep_cyan));
        canvas.drawCircle(x, y, 3.5f * density, pin);
    }

    /**
     * Draws each segment in a colour from the pace ramp. Percentiles (10th/90th) set the ends
     * so one outlier cannot wash out the whole route.
     */
    private static void drawPaceSegments(Canvas canvas, Paint paint, float[] xs, float[] ys,
                                         double[] times, double metersPerPixel, int strokeColor) {
        int segments = xs.length - 1;
        double[] paces = new double[segments];
        int valid = 0;
        for (int i = 0; i < segments; i++) {
            double meters = Math.hypot(xs[i + 1] - xs[i], ys[i + 1] - ys[i]) * metersPerPixel;
            paces[i] = PaceRamp.secondsPerKm(meters, (long) (times[i + 1] - times[i]));
            if (!Double.isNaN(paces[i])) {
                valid++;
            }
        }
        double[] sorted = new double[valid];
        for (int i = 0, j = 0; i < segments; i++) {
            if (!Double.isNaN(paces[i])) {
                sorted[j++] = paces[i];
            }
        }
        Arrays.sort(sorted);
        double fast = PaceRamp.percentile(sorted, 0.10);
        double slow = PaceRamp.percentile(sorted, 0.90);

        for (int i = 0; i < segments; i++) {
            if (Double.isNaN(paces[i])) {
                continue;
            }
            paint.setColor(PaceRamp.blend(strokeColor, PACE_RAMP_SLOW_COLOR,
                    PaceRamp.fraction(paces[i], fast, slow)));
            canvas.drawLine(xs[i], ys[i], xs[i + 1], ys[i + 1], paint);
        }
    }

    /**
     * Convenience size helper: the feed hero is ~168dp tall and as wide as the screen.
     */
    public static int heroHeightPx(@NonNull Context context) {
        return Math.round(168 * context.getResources().getDisplayMetrics().density);
    }
}

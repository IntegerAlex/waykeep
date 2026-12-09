package com.waykeep.app.share;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.util.Pair;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.waykeep.app.R;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.TrackPointIterator;
import com.waykeep.app.data.ShareContentProvider;
import com.waykeep.app.data.models.AltitudeExtremities;
import com.waykeep.app.data.models.AltitudeGainLoss;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.HeartRate;
import com.waykeep.app.data.models.HeartRateZones;
import com.waykeep.app.data.models.Marker;
import com.waykeep.app.data.models.Power;
import com.waykeep.app.data.models.Speed;
import com.waykeep.app.data.models.Statistics;
import com.waykeep.app.data.models.Position;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.data.models.TrackPoint;
import com.waykeep.app.io.file.TrackFileFormat;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.settings.UnitSystem;
import com.waykeep.app.ui.intervals.IntervalStatisticsUpdater;

public class ShareUtils {

    private static final String TAG = ShareUtils.class.getSimpleName();

    /** Points sent to the AI: enough for pacing trends, small enough to paste anywhere. */
    static final int AI_MAX_POINTS = 600;

    private ShareUtils() {
    }


    /**
     * Creates an intent to share a track file with an app.
     *
     * @param context  the context
     * @param trackIds the track ids
     */
    public static Intent newShareFileIntent(Context context, Track.Id... trackIds) {
        if (trackIds.length == 0) {
            throw new RuntimeException("Need to share at least one track.");
        }

        ContentProviderUtils contentProviderUtils = new ContentProviderUtils(context);

        String trackDescription = "";
        if (trackIds.length == 1) {
            Track track = contentProviderUtils.getTrack(trackIds[0]);
            trackDescription = track == null ? "" : new TrackShareSummaryGenerator(context).generateTrackDescription(track);
        }

        String mime = "";
        ArrayList<Uri> uris = new ArrayList<>();
        for (Track.Id trackId : trackIds) {
            Track track = contentProviderUtils.getTrack(trackId);
            if (track == null) {
                Log.e(TAG, "TrackId " + trackId.id() + " could not be resolved.");
                continue;
            }

            TrackFileFormat format = PreferencesUtils.getExportTrackFileFormat();
            String trackName = PreferencesUtils.getTrackFileformatGenerator().format(track, format);
            Pair<Uri, String> uriAndMime = ShareContentProvider.createURI(trackId, trackName, format);

            uris.add(uriAndMime.first);
            mime = uriAndMime.second;
        }

        // #2405: single track must use ACTION_SEND with one EXTRA_STREAM, otherwise apps whose
        // filter only accepts ACTION_SEND_MULTIPLE for application/* (e.g. Signal) are excluded
        // from the chooser.
        Intent intent = uris.size() == 1
                ? new Intent(Intent.ACTION_SEND)
                        .putExtra(Intent.EXTRA_STREAM, uris.get(0))
                : new Intent(Intent.ACTION_SEND_MULTIPLE)
                        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);

        intent.setType(mime)
                .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_track_subject))
                .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.share_track_share_file_body, trackDescription));
        grantRead(intent, uris);
        return intent;
    }

    /**
     * The chooser for a share whose stream URIs the receiver must be able to read.
     *
     * <p>A grant on the send intent alone is not enough for every chooser, so the chooser
     * carries the read permission as well.</p>
     */
    @NonNull
    public static Intent newShareChooser(@NonNull Intent target) {
        Intent chooser = Intent.createChooser(target, null);
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return chooser;
    }

    /**
     * Grants read access to every stream URI.
     *
     * <p>The grant follows {@link ClipData}, so the URIs are mirrored there: the chooser
     * forwards ClipData, not {@link Intent#EXTRA_STREAM}.</p>
     */
    private static void grantRead(@NonNull Intent intent, @NonNull List<Uri> uris) {
        if (uris.isEmpty()) {
            return;
        }
        ClipData clipData = ClipData.newRawUri(null, uris.get(0));
        for (int i = 1; i < uris.size(); i++) {
            clipData.addItem(new ClipData.Item(uris.get(i)));
        }
        intent.setClipData(clipData);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    /**
     * The chooser for sharing one generated PNG.
     *
     * <p>The URI is also set as {@link ClipData}: the chooser forwards ClipData, not
     * {@link Intent#EXTRA_STREAM}, to the receiving app. Without it the app gets no read grant
     * for the URI and reports "unable to share".</p>
     */
    @NonNull
    public static Intent newShareImageChooser(@NonNull Uri uri, @NonNull String subject,
                                             @NonNull String text) {
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, subject)
                .putExtra(Intent.EXTRA_TEXT, text);
        grantRead(send, List.of(uri));
        return newShareChooser(send);
    }

    /**
     * Builds a compact, text-only analysis payload for an AI app.
     * No file/stream is needed: everything goes out as plain text so every
     * chatbot that accepts text (ChatGPT, Claude, Gemini) can read it.
     */
    @NonNull
    public static String buildAiAnalysisText(@NonNull Context context, @NonNull Track.Id trackId) {
        ContentProviderUtils contentProviderUtils = new ContentProviderUtils(context);
        Track track = contentProviderUtils.getTrack(trackId);
        if (track == null) {
            return context.getString(R.string.share_ai_prompt, "unknown");
        }

        List<TrackPoint> points = new ArrayList<>();
        try (TrackPointIterator it = contentProviderUtils.getTrackPointIterator(trackId, null)) {
            while (it.hasNext()) {
                points.add(it.next());
            }
        }

        return formatAiAnalysis(
                context.getString(R.string.share_ai_prompt, track.activityTypeLocalized()),
                track.name(),
                track.activityTypeLocalized(),
                track.statistics(),
                points,
                PreferencesUtils.getUnitSystem(),
                PreferencesUtils.getHeartRateZones());
    }

    /**
     * Formats the analysis payload. Precomputed splits and zone times give the model
     * facts it can reason about; the downsampled points only add route shape. Units
     * follow the app setting, so the model does not have to convert on every answer.
     */
    @NonNull
    static String formatAiAnalysis(@NonNull String prompt,
                                   @NonNull String name,
                                   @NonNull String activity,
                                   @NonNull Statistics statistics,
                                   @NonNull List<TrackPoint> points,
                                   @NonNull UnitSystem unitSystem,
                                   @NonNull HeartRateZones heartRateZones) {
        String distanceUnit = distanceUnit(unitSystem);
        String elevationUnit = elevationUnit(unitSystem);

        StringBuilder out = new StringBuilder(4096);
        out.append(prompt).append("\n\n");

        out.append("Activity summary:\n");
        out.append("- name: ").append(name).append('\n');
        out.append("- activity: ").append(activity).append('\n');
        out.append("- start: ").append(statistics.startTime()).append('\n');
        out.append("- distance: ").append(decimal(statistics.totalDistance().toKM_Miles(unitSystem)))
                .append(' ').append(distanceUnit).append('\n');
        out.append("- total time: ").append(clock(statistics.totalDuration())).append('\n');
        out.append("- moving time: ").append(clock(statistics.movingDuration())).append('\n');
        out.append("- average pace: ").append(pace(statistics.getAverageSpeed(), unitSystem)).append('\n');
        out.append("- moving pace: ").append(pace(statistics.getAverageMovingSpeed(), unitSystem)).append('\n');
        out.append("- best pace: ").append(pace(statistics.maxSpeed(), unitSystem)).append('\n');

        AltitudeGainLoss gainLoss = statistics.altitudeGainLoss();
        if (gainLoss != null) {
            out.append("- elevation gain: ").append(decimal(elevation(gainLoss.gain_m(), elevationUnit)))
                    .append(' ').append(elevationUnit).append('\n');
            out.append("- elevation loss: ").append(decimal(elevation(gainLoss.loss_m(), elevationUnit)))
                    .append(' ').append(elevationUnit).append('\n');
        }
        AltitudeExtremities extremities = statistics.altitudeExtremities();
        if (extremities != null) {
            out.append("- elevation range: ").append(decimal(elevation(extremities.min_m(), elevationUnit)))
                    .append(" to ").append(decimal(elevation(extremities.max_m(), elevationUnit)))
                    .append(' ').append(elevationUnit).append('\n');
        }
        HeartRate averageHeartRate = statistics.avgHeartRate();
        if (averageHeartRate != null && averageHeartRate.isValid()) {
            out.append("- average heart rate: ").append(Math.round(averageHeartRate.getBPM())).append(" bpm\n");
        }

        int maxHeartRate = 0;
        long[] zoneSeconds = new long[6];
        double cadenceSum = 0;
        int cadenceCount = 0;
        double powerSum = 0;
        int powerCount = 0;
        for (int i = 0; i < points.size(); i++) {
            TrackPoint point = points.get(i);
            HeartRate heartRate = point.heartRate();
            if (heartRate != null && heartRate.isValid()) {
                maxHeartRate = Math.max(maxHeartRate, Math.round(heartRate.getBPM()));
                if (heartRateZones != null && i + 1 < points.size()) {
                    Instant from = point.position().time();
                    Instant to = points.get(i + 1).position().time();
                    if (from != null && to != null) {
                        long seconds = Duration.between(from, to).getSeconds();
                        // Ignore pauses and gaps so a coffee stop is not counted as zone time.
                        if (seconds > 0 && seconds <= 60) {
                            zoneSeconds[heartRateZones.getZone(heartRate)] += seconds;
                        }
                    }
                }
            }
            if (point.cadence() != null && point.cadence().getRPM() > 0) {
                cadenceSum += point.cadence().getRPM();
                cadenceCount++;
            }
            if (point.power() != null && point.power().getW() > 0) {
                powerSum += point.power().getW();
                powerCount++;
            }
        }
        if (maxHeartRate > 0) {
            out.append("- maximum heart rate: ").append(maxHeartRate).append(" bpm\n");
        }
        if (zoneSeconds[1] + zoneSeconds[2] + zoneSeconds[3] + zoneSeconds[4] + zoneSeconds[5] > 0) {
            out.append("- time in heart-rate zones: ");
            for (int zone = 1; zone <= 5; zone++) {
                if (zone > 1) {
                    out.append(", ");
                }
                out.append('z').append(zone).append(' ').append(clock(Duration.ofSeconds(zoneSeconds[zone])));
            }
            out.append('\n');
        }
        if (cadenceCount > 0) {
            out.append("- average cadence: ").append(Math.round(cadenceSum / cadenceCount)).append(" rpm\n");
        }
        Power averagePower = statistics.avgPower();
        if (averagePower != null && averagePower.getW() > 0) {
            out.append("- average power: ").append(Math.round(averagePower.getW())).append(" W\n");
        } else if (powerCount > 0) {
            out.append("- average power: ").append(Math.round(powerSum / powerCount)).append(" W\n");
        }

        boolean hasDistance = points.stream().anyMatch(point ->
                point.sensorDistance() != null || point.position().hasLocation());
        if (hasDistance) {
            IntervalStatisticsUpdater splits = new IntervalStatisticsUpdater(Distance.one(unitSystem), true);
            splits.addTrackPoints(points.iterator());
            List<Statistics> splitList = splits.getIntervalList();
            boolean hasSplits = splitList.stream().anyMatch(split -> !split.totalDistance().isZero());
            if (hasSplits) {
                out.append("\nSplits (1 ").append(distanceUnit).append(" each):\n");
                int index = 1;
                for (Statistics split : splitList) {
                    if (split.totalDistance().isZero()) {
                        continue;
                    }
                    // Interval statistics only carry total duration and distance
                    // (moving duration and speed are null there), so derive the pace.
                    out.append(index++).append(". ")
                            .append(decimal(split.totalDistance().toKM_Miles(unitSystem))).append(' ')
                            .append(distanceUnit).append(", ")
                            .append(clock(split.totalDuration())).append(", ")
                            .append(pace(Speed.of(split.totalDistance(), split.totalDuration()), unitSystem));
                    if (split.altitudeGainLoss() != null) {
                        out.append(", +")
                                .append(decimal(elevation(split.altitudeGainLoss().gain_m(), elevationUnit)))
                                .append(' ').append(elevationUnit).append(" up");
                    }
                    out.append('\n');
                }
            }
        }

        int total = points.size();
        int stride = Math.max(1, (total + AI_MAX_POINTS - 1) / AI_MAX_POINTS);
        out.append("\nTrack points (downsampled ").append(total).append(" -> ")
                .append((total + stride - 1) / stride)
                .append("), columns: seq,t_sec,dist_").append(distanceUnit)
                .append(",lat,lon,alt_").append(elevationUnit).append(",hr\n");
        Instant base = statistics.startTime();
        Distance cumulative = Distance.ZERO;
        TrackPoint previous = null;
        int seq = 0;
        for (int i = 0; i < total; i++) {
            TrackPoint point = points.get(i);
            if (previous != null && point.position().hasLocation() && previous.position().hasLocation()) {
                cumulative = cumulative.plus(point.distanceToPrevious(previous));
            }
            previous = point;

            if (i % stride != 0) {
                continue;
            }
            Position position = point.position();
            if (!position.hasLocation() || position.time() == null) {
                continue;
            }
            long seconds = Duration.between(base, position.time()).getSeconds();
            out.append(seq++).append(',').append(seconds).append(',')
                    .append(decimal(cumulative.toKM_Miles(unitSystem))).append(',')
                    .append(String.format(Locale.US, "%.5f", position.latitude())).append(',')
                    .append(String.format(Locale.US, "%.5f", position.longitude())).append(',')
                    .append(position.hasAltitude()
                            ? String.format(Locale.US, "%.1f", elevation(position.altitude().toM(), elevationUnit))
                            : "")
                    .append(',')
                    .append(point.heartRate() != null
                            ? String.valueOf(Math.round(point.heartRate().getBPM()))
                            : "")
                    .append('\n');
        }

        return out.toString();
    }

    private static String distanceUnit(UnitSystem unitSystem) {
        return switch (unitSystem) {
            case METRIC -> "km";
            case IMPERIAL_FEET, IMPERIAL_METER -> "mi";
            case NAUTICAL_IMPERIAL -> "nmi";
        };
    }

    private static String elevationUnit(UnitSystem unitSystem) {
        return switch (unitSystem) {
            case METRIC, IMPERIAL_METER -> "m";
            case IMPERIAL_FEET, NAUTICAL_IMPERIAL -> "ft";
        };
    }

    private static double elevation(double meters, String unit) {
        return "ft".equals(unit) ? meters / 0.3048 : meters;
    }

    private static String decimal(double value) {
        return String.format(Locale.US, "%.2f", value);
    }

    /** mm:ss, or h:mm:ss past an hour. */
    private static String clock(Duration duration) {
        long seconds = Math.max(0, duration.getSeconds());
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long rest = seconds % 60;
        return hours > 0
                ? String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest)
                : String.format(Locale.US, "%d:%02d", minutes, rest);
    }

    private static String pace(Speed speed, UnitSystem unitSystem) {
        if (speed == null || speed.isZero()) {
            return "n/a";
        }
        Duration pace = speed.toPace(unitSystem);
        return clock(pace) + " /" + distanceUnit(unitSystem);
    }

    /**
     * Creates an intent to share a track file with an app.
     *
     * @param context   the context
     * @param markerIds the marker ids
     * @return an Intent or null (if nothing can be shared).
     */
    @Nullable
    public static Intent newShareFileIntent(Context context, Marker.Id... markerIds) {
        if (markerIds.length == 0) {
            throw new RuntimeException("Need to share at least one marker.");
        }

        String mime = null;

        ContentProviderUtils contentProviderUtils = new ContentProviderUtils(context);
        ArrayList<Uri> uris = new ArrayList<>();
        for (Marker.Id markerId : markerIds) {
            Marker marker = contentProviderUtils.getMarker(markerId);
            if (marker == null) {
                Log.e(TAG, "MarkerId " + markerId.id() + " could not be resolved.");
                continue;
            }
            if (marker.photoUrl() == null) {
                Log.e(TAG, "MarkerId " + markerId.id() + " has no picture.");
                continue;
            }

            mime = context.getContentResolver().getType(marker.photoUrl());

            uris.add(marker.photoUrl());
        }

        if (uris.isEmpty()) {
            return null;
        }

        /*
         * Because the #166 bug, when you import KMZ tracks then it creates file:/// from markers with photo.
         * The photos should be content:/// not file:/// because getType(uri) always returns null for file:///
         * In .setType, to avoid side effects because the #166 bug described above it checks if mime is null.
         * If it is then it hardcode "images/*".
         */
        Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType(mime != null ? mime : "image/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_image_subject))
                .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.share_image_body));
        grantRead(intent, uris);
        return intent;
    }

}

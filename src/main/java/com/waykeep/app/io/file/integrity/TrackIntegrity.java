package com.waykeep.app.io.file.integrity;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Bounded KMZ/KML checks and Waykeep's own plausibility verdict.
 *
 * <p>Everything here is a heuristic: it detects corrupt, hostile or obviously impossible files,
 * but a "clean" verdict is not proof that an activity happened (a phone in a car can look clean).
 * No schema, database or network access is performed.
 */
public final class TrackIntegrity {

    public static final long MAX_ARCHIVE_BYTES = 25L * 1024 * 1024;
    public static final int MAX_ENTRIES = 512;
    public static final int MAX_XML_DEPTH = 64;
    public static final int MAX_DECOMPRESSION_RATIO = 100;
    /** Absolute cap on one entry's uncompressed size; was archive size * ratio = 2.5 GB. */
    public static final long MAX_UNCOMPRESSED_ENTRY_BYTES = MAX_ARCHIVE_BYTES;
    /** Absolute cap on doc.kml, bounding the byte[] materialised before KML analysis. */
    public static final int MAX_KML_BYTES = 8 * 1024 * 1024;
    /** Bound on retained track points so KML analysis cannot grow without limit. */
    public static final int MAX_TRACK_POINTS = 250_000;
    /** A single stationary duplicate is normal GPS jitter; only a sustained frozen run is flagged. */
    private static final int MAX_CONSECUTIVE_ZERO_SEGMENTS = 3;
    private static final long MAX_ZERO_SPAN_MILLIS = 10_000L;
    /**
     * GPS positional accuracy is a few metres, so an instantaneous speed computed over a very
     * short displacement is dominated by jitter (real device tracks show 10-20 m jumps in 1-2 s).
     * Only apply the activity-type pace ceiling to segments long enough for the speed to be
     * meaningful. The teleport ceiling ({@link #MAX_JUMP_SPEED_MPS}) still applies to every segment.
     */
    private static final double MIN_PACE_DISTANCE_M = 30.0;

    private static final int BUFFER_SIZE = 8192;
    // Android's XmlPullParser omits the CDSECT constant; Android reports CDATA as TEXT,
    // while the full XMLPull API uses 5 for it. Handle both.
    private static final int CDATA_EVENT = 5;
    private static final double EARTH_RADIUS_M = 6_371_000.0;
    /** Beyond this speed a segment is a teleport, not a measurement (≈360 km/h). */
    private static final double MAX_JUMP_SPEED_MPS = 100.0;

    private TrackIntegrity() {
    }

    /**
     * Returns a list of problems with a KMZ; an empty list means the archive is bounded and sound.
     * Every entry is drained to EOF so {@link ZipInputStream} verifies its CRC.
     */
    public static List<String> checkArchive(byte[] kmzBytes) {
        List<String> errors = new ArrayList<>();
        if (kmzBytes == null || kmzBytes.length == 0) {
            errors.add("empty archive");
            return errors;
        }
        if (kmzBytes.length > MAX_ARCHIVE_BYTES) {
            errors.add("archive exceeds " + MAX_ARCHIVE_BYTES + " bytes");
            return errors;
        }
        // A truncated stream can end without the inflater noticing; the EOCD record cannot lie.
        if (!hasEndRecord(kmzBytes)) {
            errors.add("truncated archive");
            return errors;
        }

        long maxUncompressed = MAX_UNCOMPRESSED_ENTRY_BYTES;
        CountingInputStream counting = new CountingInputStream(new ByteArrayInputStream(kmzBytes));
        try (ZipInputStream zip = new ZipInputStream(counting)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int entries = 0;
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) {
                    errors.add("archive exceeds " + MAX_ENTRIES + " entries");
                    return errors;
                }
                String name = entry.getName();
                if (unsafeName(name)) {
                    errors.add("unsafe entry name: " + name);
                    return errors;
                }

                long compressedBefore = counting.count();
                long uncompressed = 0;
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    uncompressed += read;
                    if (uncompressed > maxUncompressed) {
                        errors.add("uncompressed entry exceeds " + MAX_UNCOMPRESSED_ENTRY_BYTES
                                + " bytes for " + name);
                        return errors;
                    }
                }
                // ZipInputStream may have buffered a few bytes of the next header; the slack is
                // negligible next to a real bomb and can only make the ratio look smaller.
                long compressed = Math.max(1, counting.count() - compressedBefore);
                if (uncompressed / compressed > MAX_DECOMPRESSION_RATIO) {
                    errors.add("decompression ratio exceeded for " + name);
                    return errors;
                }
            }
        } catch (IOException e) {
            errors.add("malformed archive: " + e.getMessage());
        }
        return errors;
    }

    /** Parses a KML document and returns a {@code clean} or {@code suspicious} verdict. */
    public static Plausibility analyseKml(byte[] kmlBytes) {
        return analyseKml(kmlBytes, MAX_TRACK_POINTS);
    }

    /**
     * Visible for testing: a small {@code maxPoints} exercises the point bound without a giant
     * fixture. Each {@code <when>} is paired with the following {@code <coord>} in document order;
     * an empty {@code <coord/>} is a valid no-fix marker and is skipped without shifting later
     * pairs. Points and their activity type are grouped per {@code <Track>}, so a fast track
     * followed by a slower one is judged with each track's own pace ceiling, not the last one.
     * Retained samples are bounded by {@code maxPoints}, so a large KML cannot exhaust memory.
     */
    static Plausibility analyseKml(byte[] kmlBytes, int maxPoints) {
        List<String> reasons = new ArrayList<>();
        List<TrackData> tracks = new ArrayList<>();
        String currentActivityType = null;
        TrackData current = null;
        Instant pendingTime = null; // a <when> awaiting its <coord>, paired in document order
        int sampleBudget = maxPoints * 2; // each point contributes a <when> and a <coord>
        int samples = 0;
        int whenCount = 0;
        int coordCount = 0;
        boolean capped = false;

        // XmlPullParserFactory returns the same XmlPullParser implementation as
        // android.util.Xml.newPullParser() on-device, but also works in pure-JVM unit tests.
        try {
            XmlPullParser parser = XmlPullParserFactory.newInstance().newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            parser.setInput(new ByteArrayInputStream(kmlBytes == null ? new byte[0] : kmlBytes), null);

            int depth = 0;
            int trackDepth = 0;
            String capture = null;
            String dataName = null;
            StringBuilder text = new StringBuilder();
            boolean tooDeep = false;

            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                switch (event) {
                    case XmlPullParser.START_TAG -> {
                        if (++depth > MAX_XML_DEPTH) {
                            tooDeep = true;
                        }
                        String name = parser.getName();
                        if ("Track".equals(name)) {
                            trackDepth++;
                            if (trackDepth == 1) {
                                current = new TrackData(currentActivityType);
                                tracks.add(current);
                                pendingTime = null;
                            }
                        }
                        if ("Data".equals(name) || "SimpleArrayData".equals(name)) {
                            dataName = parser.getAttributeValue(null, "name");
                        }
                        if (trackDepth > 0 && "when".equals(name)) {
                            capture = "when";
                            text.setLength(0);
                        } else if (trackDepth > 0 && "coord".equals(name)) {
                            capture = "coord";
                            text.setLength(0);
                        } else if ("value".equals(name) && dataName != null) {
                            capture = "value";
                            text.setLength(0);
                        }
                    }
                    case XmlPullParser.TEXT, CDATA_EVENT -> {
                        if (capture != null) {
                            text.append(parser.getText());
                        }
                    }
                    case XmlPullParser.END_TAG -> {
                        String name = parser.getName();
                        if ("when".equals(capture) && "when".equals(name)) {
                            if (++samples > sampleBudget) {
                                capped = true;
                            } else {
                                whenCount++;
                                Instant instant = parseInstant(text.toString().trim());
                                if (instant == null) {
                                    add(reasons, "unparseable track timestamp");
                                    pendingTime = null;
                                } else {
                                    pendingTime = instant;
                                }
                            }
                        } else if ("coord".equals(capture) && "coord".equals(name)) {
                            if (++samples > sampleBudget) {
                                capped = true;
                            } else {
                                coordCount++;
                                String coordText = text.toString().trim();
                                if (coordText.isEmpty()) {
                                    // A valid KML 2.3 no-fix marker: skip this <when>/<coord/>
                                    // pair so later timestamps stay aligned with their coordinates.
                                } else {
                                    LatLng point = parseCoord(coordText);
                                    if (point == null) {
                                        add(reasons, "unparseable track coordinate");
                                    } else if (pendingTime != null && current != null) {
                                        current.samples.add(new Sample(pendingTime, point));
                                    }
                                }
                                pendingTime = null;
                            }
                        } else if ("value".equals(capture) && "value".equals(name)
                                && "activityType".equals(dataName)) {
                            String value = text.toString().trim();
                            currentActivityType = value;
                            if (current != null) {
                                current.activityType = value;
                            }
                        }
                        if ("Track".equals(name)) {
                            trackDepth--;
                            if (trackDepth == 0) {
                                current = null;
                                pendingTime = null;
                            }
                        }
                        if ("Data".equals(name) || "SimpleArrayData".equals(name)) {
                            dataName = null;
                        }
                        capture = null;
                        text.setLength(0);
                        depth--;
                    }
                    default -> {
                        // Comments, processing instructions and whitespace are not track data.
                    }
                }
                if (capped || tooDeep) {
                    break;
                }
                event = parser.next();
            }
            if (tooDeep) {
                add(reasons, "XML depth exceeds " + MAX_XML_DEPTH);
            }
            if (capped) {
                add(reasons, "track exceeds " + maxPoints + " analysable points");
            }
        } catch (XmlPullParserException | IOException | RuntimeException e) {
            add(reasons, "malformed KML");
        }

        if (!capped && whenCount != coordCount) {
            add(reasons, "mismatched timestamps and coordinates");
        }

        int totalSamples = 0;
        boolean moved = false;
        for (TrackData track : tracks) {
            totalSamples += track.samples.size();
            for (int i = 1; i < track.samples.size(); i++) {
                if (track.samples.get(i).time.isBefore(track.samples.get(i - 1).time)) {
                    add(reasons, "track time goes backwards");
                    break;
                }
            }
            for (Sample sample : track.samples) {
                LatLng point = sample.point;
                if (point.lat() < -90 || point.lat() > 90 || point.lng() < -180 || point.lng() > 180) {
                    add(reasons, "latitude/longitude out of range");
                    break;
                }
            }
            double ceiling = paceCeiling(track.activityType);
            int zeroStreak = 0;
            long zeroSpanMillis = 0;
            for (int i = 1; i < track.samples.size(); i++) {
                Sample previous = track.samples.get(i - 1);
                Sample sample = track.samples.get(i);
                long millis = Duration.between(previous.time, sample.time).toMillis();
                double distance = distanceMeters(previous.point, sample.point);
                moved |= distance > 0;
                if (distance == 0) {
                    zeroStreak++;
                    zeroSpanMillis += Math.max(0L, millis);
                    // GPS repeats a coordinate while briefly stationary; only a sustained run of
                    // zero-length segments (more than 3, or spanning over 10 s) is suspicious.
                    if (zeroStreak > MAX_CONSECUTIVE_ZERO_SEGMENTS
                            || zeroSpanMillis > MAX_ZERO_SPAN_MILLIS) {
                        add(reasons, "duplicate or zero-length segment");
                    }
                } else {
                    zeroStreak = 0;
                    zeroSpanMillis = 0;
                }
                if (millis <= 0) {
                    if (distance > 0) {
                        add(reasons, "non-positive segment duration");
                    }
                    continue;
                }
                double speed = distance * 1000.0 / millis;
                if (speed > MAX_JUMP_SPEED_MPS) {
                    add(reasons, "teleport jump between track points");
                } else if (track.activityType != null && distance >= MIN_PACE_DISTANCE_M
                        && speed > ceiling) {
                    // A short, fast segment is usually GPS noise, not a car; require a meaningful
                    // displacement before judging the pace implausible for the activity type.
                    add(reasons, "implausible pace for " + track.activityType);
                }
            }
        }
        if (totalSamples == 0) {
            add(reasons, "no timestamped track points");
        }
        if (!moved && totalSamples > 1) {
            add(reasons, "no movement recorded");
        }

        return new Plausibility(reasons.isEmpty() ? "clean" : "suspicious", reasons);
    }

    /** Samples (paired timestamp + coordinate) and activity type of one {@code <Track>}. */
    private static final class TrackData {
        String activityType;
        final List<Sample> samples = new ArrayList<>();

        TrackData(String activityType) {
            this.activityType = activityType;
        }
    }

    /** One track point: its {@code <when>} paired with the following {@code <coord>}. */
    private static final class Sample {
        final Instant time;
        final LatLng point;

        Sample(Instant time, LatLng point) {
            this.time = time;
            this.point = point;
        }
    }

    private static void add(List<String> reasons, String reason) {
        if (!reasons.contains(reason)) {
            reasons.add(reason);
        }
    }

    private static double paceCeiling(String activityType) {
        if (activityType == null) {
            return MAX_JUMP_SPEED_MPS;
        }
        String type = activityType.toLowerCase(Locale.ROOT);
        if (type.contains("walk") || type.contains("hike") || type.contains("run")) {
            return 6.0;
        }
        if (type.contains("bike") || type.contains("cycl")) {
            return 20.0;
        }
        return MAX_JUMP_SPEED_MPS;
    }

    private static double distanceMeters(LatLng a, LatLng b) {
        double dLat = Math.toRadians(b.lat() - a.lat());
        double dLng = Math.toRadians(b.lng() - a.lng());
        double lat1 = Math.toRadians(a.lat());
        double lat2 = Math.toRadians(b.lat());
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1.0, Math.sqrt(h)));
    }

    private static Instant parseInstant(String value) {
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static LatLng parseCoord(String value) {
        String[] parts = value.split("\\s+");
        if (parts.length < 2) {
            return null;
        }
        try {
            // KML stores longitude first, then latitude.
            double lng = Double.parseDouble(parts[0]);
            double lat = Double.parseDouble(parts[1]);
            if (!Double.isFinite(lat) || !Double.isFinite(lng)) {
                return null;
            }
            return new LatLng(lat, lng);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean unsafeName(String name) {
        return name.contains("..")
                || name.startsWith("/")
                || (name.length() >= 2 && Character.isLetter(name.charAt(0)) && name.charAt(1) == ':');
    }

    /** Locates a valid ZIP end-of-central-directory record, allowing for a 64 KiB comment. */
    private static boolean hasEndRecord(byte[] bytes) {
        int min = Math.max(0, bytes.length - 22 - 0xffff);
        for (int i = bytes.length - 22; i >= min; i--) {
            if ((bytes[i] & 0xff) == 0x50 && (bytes[i + 1] & 0xff) == 0x4b
                    && (bytes[i + 2] & 0xff) == 0x05 && (bytes[i + 3] & 0xff) == 0x06) {
                int commentLength = (bytes[i + 20] & 0xff) | ((bytes[i + 21] & 0xff) << 8);
                if (i + 22 + commentLength == bytes.length) {
                    return true;
                }
            }
        }
        return false;
    }

    private record LatLng(double lat, double lng) {
    }

    /** Counts bytes actually consumed from the archive, for the decompression-ratio check. */
    private static final class CountingInputStream extends InputStream {
        private final InputStream delegate;
        private long count;

        private CountingInputStream(InputStream delegate) {
            this.delegate = delegate;
        }

        @Override
        public int read() throws IOException {
            int value = delegate.read();
            if (value >= 0) {
                count++;
            }
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = delegate.read(buffer, offset, length);
            if (read > 0) {
                count += read;
            }
            return read;
        }

        private long count() {
            return count;
        }
    }
}

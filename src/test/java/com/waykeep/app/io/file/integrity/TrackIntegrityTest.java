package com.waykeep.app.io.file.integrity;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Bounded ZIP checks and the (heuristic, non-authoritative) track plausibility verdict. */
public class TrackIntegrityTest {

    private static final String KML = "<kml><Document><Placemark><name>track</name></Placemark></Document></kml>";

    @Test public void truncatedArchiveReturnsErrors() throws IOException {
        assertTrue(TrackIntegrity.checkArchive(Arrays.copyOf(fixtureKmz(), 40)).size() > 0);
    }

    @Test public void plausibilityIgnoresMockSignal() {
        String kml = kmlWithPoints("2026-01-01T08:00:00Z,22.0,78.0;2026-01-01T08:01:00Z,22.0001,78.0001");
        assertEquals("clean", TrackIntegrity.analyseKml(kml.getBytes(UTF_8)).verdict());
    }

    @Test public void impossibleJumpIsSuspicious() {
        String kml = kmlWithPoints("2026-01-01T08:00:00Z,22.0,78.0;2026-01-01T08:00:01Z,23.0,79.0");
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("suspicious", p.verdict());
        assertFalse(p.reasons().isEmpty());
    }

    @Test public void pathTraversalEntryIsRejected() throws IOException {
        assertTrue(TrackIntegrity.checkArchive(kmzWithEntry("../evil.kml")).size() > 0);
    }

    @Test public void validArchiveHasNoErrors() throws IOException {
        assertTrue(TrackIntegrity.checkArchive(fixtureKmz()).isEmpty());
    }

    @Test public void oversizedArchiveIsRejected() {
        byte[] tooBig = new byte[(int) (TrackIntegrity.MAX_ARCHIVE_BYTES + 1)];
        assertTrue(TrackIntegrity.checkArchive(tooBig).size() > 0);
    }

    @Test public void tooManyEntriesAreRejected() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i <= TrackIntegrity.MAX_ENTRIES; i++) {
                put(zip, "e" + i + ".txt", new byte[0]);
            }
        }
        assertTrue(TrackIntegrity.checkArchive(out.toByteArray()).size() > 0);
    }

    @Test public void leadingSlashAndDriveLetterAreRejected() throws IOException {
        assertTrue(TrackIntegrity.checkArchive(kmzWithEntry("/etc/passwd")).size() > 0);
        assertTrue(TrackIntegrity.checkArchive(kmzWithEntry("C:/evil.kml")).size() > 0);
    }

    @Test public void compressionBombIsRejected() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "bomb.bin", new byte[4 * 1024 * 1024]); // all zeros -> extreme ratio
        }
        assertTrue(TrackIntegrity.checkArchive(out.toByteArray()).size() > 0);
    }

    @Test public void corruptedCrcIsDetected() throws IOException {
        byte[] payload = KML.getBytes(UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            ZipEntry entry = new ZipEntry("doc.kml");
            entry.setMethod(ZipEntry.STORED);
            entry.setSize(payload.length);
            entry.setCompressedSize(payload.length);
            CRC32 crc = new CRC32();
            crc.update(payload);
            entry.setCrc(crc.getValue());
            zip.putNextEntry(entry);
            zip.write(payload);
            zip.closeEntry();
        }
        byte[] kmz = out.toByteArray();
        // Flip a byte inside the stored KML payload; ZipInputStream checks CRC at EOF.
        int kmlOffset = indexOf(kmz, "track".getBytes(UTF_8));
        assertTrue(kmlOffset >= 0);
        kmz[kmlOffset] = 'X';
        assertTrue(TrackIntegrity.checkArchive(kmz).size() > 0);
    }

    @Test public void malformedKmlReturnsSuspiciousWithoutThrowing() {
        Plausibility p = TrackIntegrity.analyseKml("<kml><Document>".getBytes(UTF_8));
        assertEquals("suspicious", p.verdict());
        assertFalse(p.reasons().isEmpty());
    }

    @Test public void missingTrackPointsAreSuspicious() {
        Plausibility p = TrackIntegrity.analyseKml(KML.getBytes(UTF_8));
        assertEquals("suspicious", p.verdict());
    }

    @Test public void nonMonotonicTimeIsSuspicious() {
        String kml = kmlWithPoints("2026-01-01T08:01:00Z,22.0,78.0;2026-01-01T08:00:00Z,22.0001,78.0001");
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("suspicious", p.verdict());
    }

    @Test public void invalidCoordinatesAreSuspicious() {
        String kml = kmlWithPoints("2026-01-01T08:00:00Z,122.0,78.0;2026-01-01T08:01:00Z,22.0001,78.0001");
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("suspicious", p.verdict());
    }

    @Test public void activityTypePaceCeilingIsEnforced() {
        // ~0.00072 deg latitude in 10 s ~= 80 m / 10 s = 8 m/s, above the 6 m/s running ceiling.
        String kml = kmlWithPoints("2026-01-01T08:00:00Z,22.0,78.0;2026-01-01T08:00:10Z,22.00072,78.0", "running");
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("suspicious", p.verdict());
        assertTrue(hasReasonContaining(p, "implausible pace"));
    }

    @Test public void walkingPaceIsClean() {
        // ~0.00018 deg latitude in 10 s ~= 20 m / 10 s = 2 m/s, below the walking ceiling.
        String kml = kmlWithPoints("2026-01-01T08:00:00Z,22.0,78.0;2026-01-01T08:00:10Z,22.00018,78.0", "walking");
        assertEquals("clean", TrackIntegrity.analyseKml(kml.getBytes(UTF_8)).verdict());
    }

    @Test public void gxPrefixedTrackIsParsed() {
        String kml = "<kml xmlns=\"http://www.opengis.net/kml/2.3\" xmlns:gx=\"http://www.google.com/kml/ext/2.2\">"
                + "<Document><Placemark><name>track</name><gx:MultiTrack><gx:Track>"
                + "<when>2026-01-01T08:00:00Z</when><gx:coord>78.0 22.0 0</gx:coord>"
                + "<when>2026-01-01T08:01:00Z</when><gx:coord>78.0001 22.0001 0</gx:coord>"
                + "</gx:Track></gx:MultiTrack></Placemark></Document></kml>";
        assertEquals("clean", TrackIntegrity.analyseKml(kml.getBytes(UTF_8)).verdict());
    }

    @Test public void perTrackActivityTypeIsUsedForPaceCeiling() {
        // A fast running segment followed by a (last, so previously "winning") cycling track.
        // Flattening points and keeping only the last activity type hides the run with cycling's
        // 20 m/s ceiling; grouped per track, the run is judged with its own 6 m/s ceiling.
        String run = "<when>2026-01-01T08:00:00Z</when><coord>78.0 22.0</coord>"
                + "<when>2026-01-01T08:00:10Z</when><coord>78.0 22.00072</coord>"; // ~8 m/s
        String ride = "<when>2026-01-01T09:00:00Z</when><coord>78.0 22.0</coord>"
                + "<when>2026-01-01T09:00:10Z</when><coord>78.0 22.00018</coord>"; // ~2 m/s
        String kml = "<kml><Document>"
                + "<Placemark><name>run</name><Data name=\"activityType\"><value>running</value></Data>"
                + "<MultiTrack><Track>" + run + "</Track></MultiTrack></Placemark>"
                + "<Placemark><name>ride</name><Data name=\"activityType\"><value>cycling</value></Data>"
                + "<MultiTrack><Track>" + ride + "</Track></MultiTrack></Placemark>"
                + "</Document></kml>";
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("suspicious", p.verdict());
        assertTrue(hasReasonContaining(p, "implausible pace for running"));
    }

    // Real KML 2.3 shape: CDATA activityType, <when>/<coord> pairs, and a no-fix <coord/>.
    @Test public void emptyCoordFollowedByValidPointsWithStreetRunningIsClean() {
        String kml = realShapeKml(
                "2026-10-29T07:44:20.078+05:30", "",                             // no-fix <coord/>
                "2026-10-29T07:44:22.017+05:30", "73.918161 18.549393 506.47",
                "2026-10-29T07:44:24.897+05:30", "73.918170 18.549400 506.47");
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("reasons: " + p.reasons(), "clean", p.verdict());
        assertFalse(hasReasonContaining(p, "unparseable track coordinate"));
        assertFalse(hasReasonContaining(p, "mismatched"));
    }

    @Test public void movingTrackWithOneStationaryDuplicateIsClean() {
        String kml = realShapeKml(
                "2026-10-29T07:44:20Z", "73.918161 18.549393 506.47",
                "2026-10-29T07:44:22Z", "73.918200 18.549400 506.47",   // move
                "2026-10-29T07:44:24Z", "73.918200 18.549400 506.47",   // one stationary duplicate
                "2026-10-29T07:44:26Z", "73.918240 18.549410 506.47");  // move
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("reasons: " + p.reasons(), "clean", p.verdict());
    }

    @Test public void sustainedStationaryMovementIsSuspicious() {
        // Four consecutive zero-length segments spanning 12 s, surrounded by movement.
        String kml = realShapeKml(
                "2026-10-29T07:44:20Z", "73.918161 18.549393 506.47",
                "2026-10-29T07:44:23Z", "73.918200 18.549400 506.47",   // move
                "2026-10-29T07:44:26Z", "73.918200 18.549400 506.47",   // zero 1
                "2026-10-29T07:44:29Z", "73.918200 18.549400 506.47",   // zero 2
                "2026-10-29T07:44:32Z", "73.918200 18.549400 506.47",   // zero 3
                "2026-10-29T07:44:35Z", "73.918200 18.549400 506.47",   // zero 4 (streak > 3)
                "2026-10-29T07:44:38Z", "73.918240 18.549410 506.47");  // move
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("suspicious", p.verdict());
        assertTrue(hasReasonContaining(p, "zero-length"));
    }

    @Test public void shortGpsJitterSegmentDoesNotTripPaceCeiling() {
        // ~12 m in 1 s = 12 m/s instantaneously, but that displacement is within GPS positional
        // noise; a strict 6 m/s running ceiling must not flag such short jitter segments.
        String kml = realShapeKml(
                "2026-10-29T07:44:20Z", "78.0 22.0 0",
                "2026-10-29T07:44:21Z", "78.0 22.00011 0",
                "2026-10-29T07:44:22Z", "78.0 22.00022 0");
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("reasons: " + p.reasons(), "clean", p.verdict());
    }

    @Test public void cdataActivityTypeStillSelectsPaceCeiling() {
        // Confirms the CDATA <value> is captured by the JVM parser: with street running's 6 m/s
        // ceiling this ~80 m / 10 s segment must be flagged. If activityType were null (CDATA
        // dropped) the ceiling would be MAX_JUMP_SPEED_MPS and this would be clean.
        String kml = realShapeKml(
                "2026-10-29T07:44:20Z", "78.0 22.0 0",
                "2026-10-29T07:44:30Z", "78.0 22.00072 0");
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("suspicious", p.verdict());
        assertTrue(hasReasonContaining(p, "implausible pace for street running"));
    }

    @Test public void unparseableNonEmptyCoordinateIsSuspicious() {
        String kml = realShapeKml(
                "2026-10-29T07:44:20Z", "73.918161 18.549393 506.47",
                "2026-10-29T07:44:22Z", "not a valid coordinate",
                "2026-10-29T07:44:24Z", "73.918200 18.549400 506.47");
        Plausibility p = TrackIntegrity.analyseKml(kml.getBytes(UTF_8));
        assertEquals("suspicious", p.verdict());
        assertTrue(hasReasonContaining(p, "unparseable track coordinate"));
    }

    /** The real 2.42 km debug-APK export must be judged clean (43 KB doc.kml, no KMZ committed). */
    @Test public void realDeviceExportDocKmlIsClean() throws IOException {
        byte[] kml;
        try (InputStream in = getClass().getResourceAsStream("/device-export.kml")) {
            assertNotNull("src/test/resources/device-export.kml fixture", in);
            kml = in.readAllBytes();
        }
        Plausibility p = TrackIntegrity.analyseKml(kml);
        assertEquals("reasons: " + p.reasons(), "clean", p.verdict());
    }

    @Test public void whollyStationaryTrackIsSuspicious() {
        String spec = "2026-01-01T08:00:00Z,22.0,78.0;2026-01-01T08:00:10Z,22.0,78.0;"
                + "2026-01-01T08:00:20Z,22.0,78.0";
        assertEquals("suspicious",
                TrackIntegrity.analyseKml(kmlWithPoints(spec).getBytes(UTF_8)).verdict());
    }

    @Test public void kmlPointLimitIsBounded() {
        String spec = "2026-01-01T08:00:00Z,22.0,78.0;2026-01-01T08:01:00Z,22.0001,78.0001;"
                + "2026-01-01T08:02:00Z,22.0002,78.0002";
        byte[] kml = kmlWithPoints(spec).getBytes(UTF_8);
        // Small injected cap: 2 points -> 4 samples, so 6 samples must be refused.
        Plausibility capped = TrackIntegrity.analyseKml(kml, 2);
        assertEquals("suspicious", capped.verdict());
        assertTrue(hasReasonContaining(capped, "analysable points"));
        // The production cap is generous enough to analyse this small track cleanly.
        assertEquals("clean", TrackIntegrity.analyseKml(kml).verdict());
    }

    /** Builds a real-shape KML 2.3 Track: CDATA activityType and alternating when/coord pairs. */
    private static String realShapeKml(String... whenCoords) {
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
        b.append("<kml xmlns=\"http://www.opengis.net/kml/2.3\"><Document><Placemark><name>track</name>");
        b.append("<Data name=\"activityType\"><value><![CDATA[street running]]></value></Data>");
        b.append("<MultiTrack><Track>");
        for (int i = 0; i < whenCoords.length; i += 2) {
            b.append("<when>").append(whenCoords[i]).append("</when>");
            String coord = whenCoords[i + 1];
            if (coord.isEmpty()) {
                b.append("<coord/>");
            } else {
                b.append("<coord>").append(coord).append("</coord>");
            }
        }
        return b.append("</Track></MultiTrack></Placemark></Document></kml>").toString();
    }

    private static boolean hasReasonContaining(Plausibility p, String fragment) {
        for (String reason : p.reasons()) {
            if (reason.contains(fragment)) {
                return true;
            }
        }
        return false;
    }

    private static byte[] fixtureKmz() throws IOException {
        return kmzWithEntry("doc.kml");
    }

    private static byte[] kmzWithEntry(String name) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, name, KML.getBytes(UTF_8));
            put(zip, "images/1.jpg", new byte[] {1, 2, 3, 4});
        }
        return out.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static String kmlWithPoints(String spec) {
        return kmlWithPoints(spec, null);
    }

    private static String kmlWithPoints(String spec, String activityType) {
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
        b.append("<kml xmlns=\"http://www.opengis.net/kml/2.3\"><Document><Placemark><name>track</name>");
        if (activityType != null) {
            b.append("<Data name=\"activityType\"><value>").append(activityType).append("</value></Data>");
        }
        b.append("<MultiTrack><Track>");
        for (String point : spec.split(";")) {
            String[] parts = point.split(",");
            b.append("<when>").append(parts[0]).append("</when>");
            // Real KML stores "longitude latitude altitude"; the spec uses "lat,lng".
            b.append("<coord>").append(parts[2]).append(' ').append(parts[1]).append("</coord>");
        }
        return b.append("</Track></MultiTrack></Placemark></Document></kml>").toString();
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }
}

package com.waykeep.app.io.file.exporter;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.waykeep.app.data.models.Track;
import com.waykeep.app.io.file.integrity.KMZManifest;
import com.waykeep.app.io.file.integrity.TrackIntegrity;
import com.waykeep.app.io.file.integrity.TrackSigner;
import com.waykeep.app.io.file.integrity.TrackSigner.SigningException;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.UnaryOperator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Pure-JVM coverage of the signing phase; the Android Keystore backend is never loaded. */
public class KMZExportSigningTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String ORIGINAL_KML =
            "<kml><Document><Placemark><name>track</name></Placemark></Document></kml>";

    private static final TrackSigner.Signed FIXED = new TrackSigner.Signed(
            "c2lnbmF0dXJl", "cHVibGljS2V5", List.of("Y2VydDE="), true, "2026-11-30T12:00:00Z");

    private static final class FakeBackend implements TrackSigner.SigningBackend {
        @Override
        public TrackSigner.Signed sign(byte[] manifestBytes) {
            return FIXED;
        }
    }

    private KMZTrackExporter exporter;
    private File cacheDir;

    @Before
    public void setUp() throws IOException {
        exporter = new KMZTrackExporter(null, null, false);
        cacheDir = tmp.newFolder("cache");
    }

    @Test
    public void signedExportContainsBothFiles() throws Exception {
        byte[] out = exportWith(new FakeBackend());
        assertTrue(zipContains(out, "waykeep/manifest.json"));
        assertTrue(zipContains(out, "waykeep/attestation.json"));
        assertEquals("doc.kml bytes", ORIGINAL_KML, readEntry(out, "doc.kml"));

        byte[] expectedManifest = KMZManifest.fromKmz(unsignedKmz(),
                TrackIntegrity.analyseKml(ORIGINAL_KML.getBytes(UTF_8))).bytes();
        assertArrayEquals(expectedManifest, readEntryBytes(out, "waykeep/manifest.json"));
        JSONObject attestation = new JSONObject(readEntry(out, "waykeep/attestation.json"));
        assertEquals("v1.2.0", attestation.getString("appVersion"));
        assertEquals("c2lnbmF0dXJl", attestation.getString("signature"));

        Set<String> names = entryNames(out);
        assertEquals(4, names.size()); // doc.kml, images/1.jpg and exactly the two waykeep files
        assertTrue(names.containsAll(Set.of("doc.kml", "images/1.jpg",
                "waykeep/manifest.json", "waykeep/attestation.json")));
        assertNull(exporter.lastSigningWarning());
    }

    @Test
    public void noHardwareKeyExportsUnsignedWithWarning() throws Exception {
        byte[] out = exportWith(bytes -> { throw new SigningException("software key"); });
        assertFalse(zipContains(out, "waykeep/manifest.json"));
        assertFalse(zipContains(out, "waykeep/attestation.json"));
        assertEquals("doc.kml bytes", ORIGINAL_KML, readEntry(out, "doc.kml"));
        assertNotNull(exporter.lastSigningWarning());
    }

    @Test
    public void signerNeverBreaksExport() throws Exception {
        byte[] out = exportWith(bytes -> { throw new IllegalStateException("backend blew up"); });
        assertTrue(zipContains(out, "doc.kml"));
        assertNotNull(exporter.lastSigningWarning());
    }

    @Test
    public void manifestMismatchRetriesThenFallsBack() throws Exception {
        byte[] out = exportWithCorruptedStagingOnce();
        assertTrue(zipContains(out, "doc.kml"));
        assertFalse(zipContains(out, "waykeep/manifest.json"));
        assertNotNull(exporter.lastSigningWarning());
    }

    @Test
    public void writeTrackReturnsUnsignedArchiveWhenStagingFails() throws Exception {
        // A null Context makes cacheDir staging fail, so this drives writeTrack's own fallback,
        // not just the finalizeWithSigning seam used by the four tests above.
        KMZTrackExporter e2e = new KMZTrackExporter(null, null, false) {
            @Override
            boolean writeEntries(List<Track> tracks, ZipOutputStream zip)
                    throws InterruptedException, IOException {
                put(zip, KMZTrackExporter.KMZ_KML_FILE, ORIGINAL_KML.getBytes(UTF_8));
                return true;
            }
        };

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(e2e.writeTrack(List.of(), out));
        byte[] archive = out.toByteArray();
        assertTrue(zipContains(archive, "doc.kml"));
        assertEquals(ORIGINAL_KML, readEntry(archive, "doc.kml"));
        assertFalse(zipContains(archive, "waykeep/manifest.json"));
        assertNotNull(e2e.lastSigningWarning());
    }

    private byte[] exportWith(TrackSigner.SigningBackend backend) throws IOException {
        return exportWith(new TrackSigner(backend), UnaryOperator.identity());
    }

    private byte[] exportWithCorruptedStagingOnce() throws IOException {
        AtomicBoolean corrupted = new AtomicBoolean(false);
        UnaryOperator<byte[]> stagingCopy = bytes -> {
            if (corrupted.compareAndSet(false, true)) {
                return flipKmlByte(bytes);
            }
            return bytes;
        };
        return exportWith(new TrackSigner(new FakeBackend()), stagingCopy);
    }

    private byte[] exportWith(TrackSigner signer, UnaryOperator<byte[]> stagingCopy) throws IOException {
        return exporter.finalizeWithSigning(unsignedKmz(), signer, "v1.2.0", cacheDir, stagingCopy);
    }

    private static byte[] unsignedKmz() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "doc.kml", ORIGINAL_KML.getBytes(UTF_8));
            put(zip, "images/1.jpg", new byte[] {1, 2, 3, 4});
        }
        return out.toByteArray();
    }

    /** Same-length change inside doc.kml: the ZIP stays parseable but the manifest hash/CRC fails. */
    private static byte[] flipKmlByte(byte[] kmz) {
        byte[] needle = "track".getBytes(UTF_8);
        byte[] copy = kmz.clone();
        for (int i = 0; i <= copy.length - needle.length; i++) {
            boolean match = true;
            for (int j = 0; j < needle.length; j++) {
                if (copy[i + j] != needle[j]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                copy[i + 2] = 'u'; // "track" -> "truck"
                return copy;
            }
        }
        throw new IllegalStateException("doc.kml fixture has no 'track' text");
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static boolean zipContains(byte[] kmz, String name) throws IOException {
        return entryNames(kmz).contains(name);
    }

    private static Set<String> entryNames(byte[] kmz) throws IOException {
        Set<String> names = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(kmz))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                names.add(entry.getName());
                zip.readAllBytes(); // drain so the CRC is checked
            }
        }
        return names;
    }

    private static byte[] readEntryBytes(byte[] kmz, String name) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(kmz))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (name.equals(entry.getName())) {
                    return zip.readAllBytes();
                }
            }
        }
        throw new IOException("missing entry " + name);
    }

    private static String readEntry(byte[] kmz, String name) throws IOException {
        return new String(readEntryBytes(kmz, name), UTF_8);
    }
}

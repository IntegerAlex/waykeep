package com.waykeep.app.io.file.integrity;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.waykeep.app.io.file.integrity.KMZManifest.Manifest;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** The manifest bytes are a signed contract: field order and hex casing are part of the format. */
public class KMZManifestTest {

    private static final String KML = "<kml><Document><Placemark><name>track</name></Placemark></Document></kml>";

    private static Plausibility p(String verdict) {
        return new Plausibility(verdict, List.of());
    }

    @Test
    public void manifestIsDeterministic() throws Exception {
        byte[] kmz = fixtureKmz();
        assertArrayEquals(
                KMZManifest.fromKmz(kmz, p("clean")).bytes(),
                KMZManifest.fromKmz(kmz, p("clean")).bytes());
    }

    @Test
    public void flippedKmlByteBreaksManifest() throws Exception {
        Manifest a = KMZManifest.fromKmz(fixtureKmz(), p("clean"));
        Manifest b = KMZManifest.fromKmz(fixtureKmzWithChangedKml(), p("clean"));
        assertFalse(Arrays.equals(a.bytes(), b.bytes()));
    }

    @Test
    public void extraEntryBreaksManifest() throws Exception {
        Manifest a = KMZManifest.fromKmz(fixtureKmz(), p("clean"));
        Manifest b = KMZManifest.fromKmz(fixtureKmzPlusExtraEntry(), p("clean"));
        assertNotEquals(a.entryCount(), b.entryCount());
    }

    @Test
    public void plausibilityIsInsideSignedBytes() throws Exception {
        String clean = new String(KMZManifest.fromKmz(fixtureKmz(), p("clean")).bytes(), UTF_8);
        String flagged = new String(KMZManifest.fromKmz(fixtureKmz(), p("suspicious")).bytes(), UTF_8);
        assertTrue(clean.contains("\"verdict\":\"clean\""));
        assertTrue(flagged.contains("\"verdict\":\"suspicious\""));
    }

    @Test
    public void parseReadsBackExactBytesAndCounts() throws Exception {
        Manifest built = KMZManifest.fromKmz(fixtureKmz(), p("clean"));
        Manifest parsed = KMZManifest.parse(built.bytes());
        assertArrayEquals(built.bytes(), parsed.bytes());
        assertEquals(built.entryCount(), parsed.entryCount());
        assertEquals(built.totalBytes(), parsed.totalBytes());
    }

    @Test
    public void canonicalFieldOrderAndVersionAreStable() throws Exception {
        String json = new String(KMZManifest.fromKmz(fixtureKmz(), p("clean")).bytes(), UTF_8);
        assertTrue(json.startsWith("{\"formatVersion\":1,\"entryCount\":2,\"totalBytes\":"));
        assertTrue(json.contains("\"files\":[{\"name\":\"doc.kml\",\"size\":"));
        assertTrue(json.endsWith("\"plausibility\":{\"verdict\":\"clean\",\"reasons\":[]}}"));
    }

    @Test
    public void waykeepEntriesAreExcludedFromManifest() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "doc.kml", KML.getBytes(UTF_8));
            put(zip, "images/1.jpg", new byte[] {1, 2, 3, 4});
            put(zip, "waykeep/manifest.json", "{}".getBytes(UTF_8));
        }
        Manifest manifest = KMZManifest.fromKmz(out.toByteArray(), p("clean"));
        assertEquals(2, manifest.entryCount());
        assertFalse(new String(manifest.bytes(), UTF_8).contains("waykeep/"));
    }

    private static byte[] fixtureKmz() throws IOException {
        return kmz(KML, false);
    }

    private static byte[] fixtureKmzWithChangedKml() throws IOException {
        return kmz(KML.replace("<name>track</name>", "<name>truck</name>"), false);
    }

    private static byte[] fixtureKmzPlusExtraEntry() throws IOException {
        return kmz(KML, true);
    }

    private static byte[] kmz(String kml, boolean extraEntry) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "doc.kml", kml.getBytes(UTF_8));
            put(zip, "images/1.jpg", new byte[] {1, 2, 3, 4});
            if (extraEntry) {
                put(zip, "notes.txt", "hello".getBytes(UTF_8));
            }
        }
        return out.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }
}

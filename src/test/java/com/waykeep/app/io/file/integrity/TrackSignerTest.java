package com.waykeep.app.io.file.integrity;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.waykeep.app.io.file.integrity.KMZManifest.Manifest;
import com.waykeep.app.io.file.integrity.TrackSigner.Signed;

import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The backend is injected, so these pure-JVM tests never touch Android Keystore. The Android
 * backend is the one that enforces hardware backing; {@code attest} just serialises its result.
 */
public class TrackSignerTest {

    private static final String KML = "<kml><Document><Placemark><name>track</name></Placemark></Document></kml>";

    private static final Signed FIXED = new Signed(
            "c2lnbmF0dXJl", "cHVibGljS2V5", List.of("Y2VydDE=", "Y2VydDI="),
            true, "2026-11-30T12:00:00Z");

    private static final class FakeBackend implements TrackSigner.SigningBackend {
        @Override
        public Signed sign(byte[] manifestBytes) {
            return FIXED;
        }
    }

    private static Manifest manifest() throws IOException {
        return KMZManifest.fromKmz(fixtureKmz(), new Plausibility("clean", List.of()));
    }

    @Test
    public void attestationCoversExactManifestBytes() throws Exception {
        Manifest m = manifest();
        String json = new TrackSigner(new FakeBackend()).attest(m, "v1.2.0");
        assertTrue(json.contains("\"signature\""));
        assertTrue(json.contains("\"hardwareBacked\":true"));
        assertFalse(json.contains("plausibility")); // it lives in the manifest, not here
    }

    @Test(expected = TrackSigner.SigningException.class)
    public void backendFailureThrowsSigningException() throws Exception {
        Manifest m = manifest();
        new TrackSigner(bytes -> { throw new TrackSigner.SigningException("no key"); })
                .attest(m, "v1.2.0");
    }

    @Test
    public void backendReceivesExactManifestBytes() throws Exception {
        Manifest m = manifest();
        AtomicReference<byte[]> captured = new AtomicReference<>();
        new TrackSigner(bytes -> { captured.set(bytes); return FIXED; }).attest(m, "v1.2.0");
        assertArrayEquals(m.bytes(), captured.get());
    }

    @Test
    public void attestationHasDocumentedFieldsWithoutPlausibility() throws Exception {
        String json = new TrackSigner(new FakeBackend()).attest(manifest(), "v1.2.0");
        JSONObject o = new JSONObject(json);
        assertEquals(1, o.getInt("formatVersion"));
        assertEquals("c2lnbmF0dXJl", o.getString("signature"));
        assertEquals("cHVibGljS2V5", o.getString("publicKey"));
        assertEquals(2, o.getJSONArray("certificateChain").length());
        assertEquals("Y2VydDE=", o.getJSONArray("certificateChain").getString(0));
        assertEquals("v1.2.0", o.getString("appVersion"));
        assertEquals("2026-11-30T12:00:00Z", o.getString("attestedAt"));
        assertTrue(o.getBoolean("hardwareBacked"));
        assertFalse(o.has("plausibility"));
    }

    @Test
    public void softwareKeyIsSerializedAsFalse() throws Exception {
        // The hardware requirement is enforced by the injected Android backend (it throws);
        // attest is a pure serialiser and reports whatever the backend decided.
        Signed software = new Signed(FIXED.signatureBase64(), FIXED.publicKeyBase64(),
                FIXED.certificateChainBase64(), false, FIXED.attestedAt());
        String json = new TrackSigner(bytes -> software).attest(manifest(), "v1.2.0");
        assertTrue(json.contains("\"hardwareBacked\":false"));
    }

    private static byte[] fixtureKmz() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "doc.kml", KML.getBytes(UTF_8));
            put(zip, "images/1.jpg", new byte[] {1, 2, 3, 4});
        }
        return out.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }
}

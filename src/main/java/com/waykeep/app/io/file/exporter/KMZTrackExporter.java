/*
 * Copyright 2013 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */

package com.waykeep.app.io.file.exporter;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import com.waykeep.app.BuildConfig;
import com.waykeep.app.R;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.MarkerIterator;
import com.waykeep.app.data.RunMemoryStore;
import com.waykeep.app.data.backup.MemoriesCodec;
import com.waykeep.app.data.models.Marker;
import com.waykeep.app.data.models.RunMemory;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.io.file.integrity.KMZManifest;
import com.waykeep.app.io.file.integrity.KMZManifest.Manifest;
import com.waykeep.app.io.file.integrity.TrackIntegrity;
import com.waykeep.app.io.file.integrity.TrackSigner;
import com.waykeep.app.ui.markers.MarkerUtils;
import com.waykeep.app.util.FileUtils;

/**
 * KMZ track exporter.
 *
 * @author Jimmy Shih
 */
public class KMZTrackExporter implements TrackExporter {

    private static final String KMZ_IMAGES_DIR = "images";
    public static final String KMZ_KML_FILE = "doc.kml";

    private static final String TAG = KMZTrackExporter.class.getSimpleName();
    private static final int BUFFER_SIZE = 4096;

    private final ContentProviderUtils contentProviderUtils;
    private final KMLTrackExporter fileTrackExporter;

    private final Context context;

    public KMZTrackExporter(Context context, ContentProviderUtils contentProviderUtils, boolean exportPhotos) {
        this.context = context;
        this.contentProviderUtils = contentProviderUtils;
        this.fileTrackExporter =  new KMLTrackExporter(context, contentProviderUtils, exportPhotos);
    }

    private static final String WAYKEEP_PREFIX = "waykeep/";
    private static final String MANIFEST_ENTRY = WAYKEEP_PREFIX + "manifest.json";
    private static final String ATTESTATION_ENTRY = WAYKEEP_PREFIX + "attestation.json";
    /** Mirrors R.string.export_unsigned_warning for pure-JVM tests that have no Context. */
    private static final String UNSIGNED_WARNING_FALLBACK =
            "Exported without verification — this device could not sign the file.";

    private volatile String lastSigningWarning;

    /** Null unless the last export had to fall back to an unsigned KMZ. */
    public String lastSigningWarning() {
        return lastSigningWarning;
    }

    @Override
    public boolean writeTrack(List<Track> tracks, @NonNull OutputStream outputStream) {
        lastSigningWarning = null;
        File unsignedFile = null;
        try {
            byte[] unsigned;
            try {
                unsignedFile = File.createTempFile("kmz-unsigned-", ".kmz", context.getCacheDir());
                try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(unsignedFile))) {
                    if (!writeEntries(tracks, zip)) {
                        return false;
                    }
                }
                // Reading the staged copy back is part of staging: a failure here must use the
                // same unsigned fallback as a failure to create or write the staging file.
                unsigned = readAll(unsignedFile);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            } catch (Exception e) {
                // Staging is a signing precondition; if it fails, keep the legacy direct path.
                // The caller owns the stream: finalise the ZIP with finish() but never close it,
                // matching the normal path below, which only flushes.
                setUnsignedWarning();
                ZipOutputStream zip = new ZipOutputStream(outputStream);
                boolean ok = writeEntries(tracks, zip);
                zip.finish();
                outputStream.flush();
                return ok;
            }

            byte[] finished;
            try {
                TrackSigner signer = TrackSigner.android(context);
                finished = finalizeWithSigning(unsigned, signer, BuildConfig.VERSION_NAME,
                        context.getCacheDir(), UnaryOperator.identity());
            } catch (Exception e) {
                // Even signer setup must not lose an otherwise sound unsigned archive.
                setUnsignedWarning();
                finished = unsigned;
            }

            // The caller owns the stream: flush it, but do not claim an atomic rename here.
            outputStream.write(finished);
            outputStream.flush();
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            Log.e(TAG, "Interrupted while writing track", e);
            return false;
        } catch (Exception e) {
            Log.e(TAG, "Unable to write track", e);
            return false;
        } finally {
            delete(unsignedFile);
        }
    }

    /** Package-private so a JVM test can supply a canned KML without an Android ContentProvider. */
    boolean writeEntries(List<Track> tracks, ZipOutputStream zipOutputStream)
            throws InterruptedException, IOException {
        // Add kml file
        ZipEntry zipEntry = new ZipEntry(KMZ_KML_FILE);
        zipOutputStream.putNextEntry(zipEntry);

        boolean success = fileTrackExporter.writeTrack(tracks, zipOutputStream);
        zipOutputStream.closeEntry();
        if (!success) {
            Log.e(TAG, "Unable to write kml in kmz");
            return false;
        }

        // Add photos
        if (fileTrackExporter.isExportPhotos()) addImages(context, tracks, zipOutputStream);

        // Add run memories: moods always, photos only when photos are exported.
        addMemories(tracks, zipOutputStream);
        return true;
    }

    /**
     * Signs a staged unsigned KMZ and returns the bytes ready for the caller's stream.
     * Package-private so pure-JVM tests can inject a fake signer and a staging copy that alters
     * the archive; production always passes an identity copy. Any failure returns unsigned bytes
     * and sets {@link #lastSigningWarning()} instead of throwing into the export flow.
     */
    byte[] finalizeWithSigning(byte[] unsignedKmz, TrackSigner signer, String appVersion,
                               File cacheDir, UnaryOperator<byte[]> stagingCopy) {
        lastSigningWarning = null;
        try {
            if (!TrackIntegrity.checkArchive(unsignedKmz).isEmpty()) {
                throw new IOException("unsigned staging archive failed checks");
            }
            byte[] kml = readEntry(unsignedKmz, KMZ_KML_FILE);
            if (kml == null) {
                throw new IOException("unsigned staging archive has no doc.kml");
            }
            Manifest manifest = KMZManifest.fromKmz(unsignedKmz, TrackIntegrity.analyseKml(kml));
            String attestation = signer.attest(manifest, appVersion);

            // The staging copy is what actually gets packaged. Production copies it unchanged;
            // tests can simulate an archive altered between signing and verification.
            byte[] stagedBytes = stagingCopy.apply(unsignedKmz);

            for (int attempt = 0; attempt < 2; attempt++) {
                File finalFile = File.createTempFile("kmz-final-", ".kmz", cacheDir);
                try {
                    writeFinalArchive(finalFile, stagedBytes, manifest.bytes(), attestation);
                    // Reopen from disk: never trust the bytes just written in memory.
                    byte[] reopened = readAll(finalFile);
                    if (matchesManifest(reopened, manifest.bytes())) {
                        return reopened;
                    }
                } finally {
                    delete(finalFile);
                }
            }
        } catch (Exception | OutOfMemoryError e) {
            // Signing must never break an export, including a KML that still exhausts memory.
        }
        setUnsignedWarning();
        return unsignedKmz;
    }

    private void setUnsignedWarning() {
        // The resource is authoritative on device; the literal keeps pure-JVM tests independent
        // of a mocked Context and mirrors the value in res/values/strings.xml. Warning construction
        // is itself guarded: it must never turn a sound unsigned export into a failed one.
        String warning = UNSIGNED_WARNING_FALLBACK;
        if (context != null) {
            try {
                warning = context.getString(R.string.export_unsigned_warning);
            } catch (Exception | LinkageError ignored) {
                // Keep the literal; losing a warning is better than losing the export.
            }
        }
        lastSigningWarning = warning;
    }

    private static void writeFinalArchive(File file, byte[] unsignedKmz, byte[] manifestBytes,
                                          String attestation) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(unsignedKmz))) {
                byte[] buffer = new byte[BUFFER_SIZE];
                ZipEntry entry;
                while ((entry = input.getNextEntry()) != null) {
                    zip.putNextEntry(new ZipEntry(entry.getName()));
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        zip.write(buffer, 0, count);
                    }
                    zip.closeEntry();
                }
            }
            putEntry(zip, MANIFEST_ENTRY, manifestBytes);
            putEntry(zip, ATTESTATION_ENTRY, attestation.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void putEntry(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    /** Checks hashes and the exact entry set against the signed manifest. */
    private static boolean matchesManifest(byte[] finalKmz, byte[] manifestBytes) {
        try {
            // The two signing entries can push a staging archive that passed its own checks over
            // the verifier's limits; reject it here so we fall back to unsigned instead of
            // returning a signed archive the verifier would reject.
            if (finalKmz.length > TrackIntegrity.MAX_ARCHIVE_BYTES) {
                return false;
            }
            JSONObject root = new JSONObject(new String(manifestBytes, StandardCharsets.UTF_8));
            JSONArray files = root.getJSONArray("files");
            Map<String, JSONObject> expected = new HashMap<>();
            for (int i = 0; i < files.length(); i++) {
                JSONObject file = files.getJSONObject(i);
                expected.put(file.getString("name"), file);
            }

            Set<String> seen = new HashSet<>();
            ByteArrayOutputStream storedManifest = new ByteArrayOutputStream();
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[BUFFER_SIZE];
            int entryCount = 0;
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(finalKmz))) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (++entryCount > TrackIntegrity.MAX_ENTRIES) {
                        return false; // signing entries pushed the entry count over the cap
                    }
                    String name = entry.getName();
                    if (!seen.add(name)) {
                        return false; // duplicate entry
                    }
                    JSONObject file = expected.get(name);
                    if (file != null) {
                        digest.reset();
                    }
                    long size = 0;
                    int count;
                    while ((count = zip.read(buffer)) != -1) {
                        if (file != null) {
                            digest.update(buffer, 0, count);
                            size += count;
                        }
                        if (MANIFEST_ENTRY.equals(name)) {
                            storedManifest.write(buffer, 0, count);
                        }
                    }
                    if (file != null) {
                        if (size != file.getLong("size")
                                || !hex(digest.digest()).equals(file.getString("sha256"))) {
                            return false;
                        }
                    } else if (!MANIFEST_ENTRY.equals(name) && !ATTESTATION_ENTRY.equals(name)) {
                        return false; // entry that was never signed
                    }
                }
            }
            return seen.containsAll(expected.keySet())
                    && seen.contains(MANIFEST_ENTRY)
                    && seen.contains(ATTESTATION_ENTRY)
                    && Arrays.equals(manifestBytes, storedManifest.toByteArray());
        } catch (Exception e) {
            return false; // bad JSON, bad CRC or a malformed archive
        }
    }

    private static String hex(byte[] bytes) {
        char[] chars = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xff;
            chars[i * 2] = Character.forDigit(value >>> 4, 16);
            chars[i * 2 + 1] = Character.forDigit(value & 0x0f, 16);
        }
        return new String(chars);
    }

    private static byte[] readEntry(byte[] kmz, String name) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(kmz))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (name.equals(entry.getName())) {
                    // doc.kml is the one entry we materialise in full: bound it so a large but
                    // permitted KML cannot exhaust memory before the plausibility check.
                    byte[] kml = readBounded(zip, TrackIntegrity.MAX_KML_BYTES);
                    if (kml == null) {
                        throw new IOException("doc.kml exceeds " + TrackIntegrity.MAX_KML_BYTES
                                + " uncompressed bytes");
                    }
                    return kml;
                }
            }
        }
        return null;
    }

    /** Reads at most {@code limit} bytes; returns null if the entry is larger. */
    private static byte[] readBounded(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[BUFFER_SIZE];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (out.size() + count > limit) {
                return null;
            }
            out.write(buffer, 0, count);
        }
        return out.toByteArray();
    }

    private static byte[] readAll(File file) throws IOException {
        try (FileInputStream input = new FileInputStream(file)) {
            return readAll(input);
        }
    }

    private static byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[BUFFER_SIZE];
        int count;
        while ((count = input.read(buffer)) != -1) {
            out.write(buffer, 0, count);
        }
        return out.toByteArray();
    }

    private static void delete(File file) {
        if (file != null && !file.delete()) {
            file.deleteOnExit();
        }
    }

    private void addImages(Context context, List<Track> tracks, ZipOutputStream zipOutputStream) throws InterruptedException, IOException {
        for (Track track : tracks) {
            try (MarkerIterator markerIterator = contentProviderUtils.getMarkerIterator(track.id())) {
                while (markerIterator.hasNext()) {
                    if (Thread.interrupted()) throw new InterruptedException();

                    Marker marker = markerIterator.next();
                    if (marker.photoUrl() != null) {
                        Uri uriPhoto = marker.photoUrl();
                        boolean existsPhoto = MarkerUtils.buildInternalPhotoFile(context, track.id(), uriPhoto) != null;
                        if (existsPhoto) {
                            addImage(context, zipOutputStream, uriPhoto, marker);
                        }
                    }
                }
            }
        }
    }

    private void addImage(Context context, ZipOutputStream zipOutputStream, Uri uri, Marker marker) throws IOException {
        try (InputStream inputStream = context.getContentResolver().openInputStream(uri)) {
            ZipEntry zipEntry = new ZipEntry(buildKmzImageFilePath(marker));
            zipOutputStream.putNextEntry(zipEntry);

            if (inputStream == null) throw new FileNotFoundException();

            readToOutputStream(inputStream, zipOutputStream);
            zipOutputStream.closeEntry();

            Log.i(TAG, "added an image to zip");
        } catch (FileNotFoundException e) {
            Log.e(TAG, "could not get image via FileProvider via uri " + uri);
        }
    }

    private void readToOutputStream(InputStream inputStream, OutputStream outputStream) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int byteCount;
        while ((byteCount = inputStream.read(buffer)) != -1) {
            outputStream.write(buffer, 0, byteCount);
        }
    }

    /**
     * Builds and returns the path for the image that will be saved inside KMZ_IMAGES_DIR for the marker.
     */
    public static String buildKmzImageFilePath(Marker marker) {
        String ext = FileUtils.getExtension(marker.photoUrl());
        ext = ext == null ? "" : "." + ext;
        return KMZ_IMAGES_DIR + File.separatorChar + FileUtils.sanitizeFileName(marker.id().id() + ext);
    }

    private static final String KMZ_MEMORIES_DIR = "memories";
    private static final String KMZ_MEMORIES_MANIFEST = "memories.json";

    /**
     * Writes run memories (mood per track + optional photos) as a self-contained
     * {@code memories.json} plus {@code memories/<uuid>.<ext>} files. Older app
     * versions ignore both, and old backups without them import unchanged.
     */
    private void addMemories(List<Track> tracks, ZipOutputStream zipOutputStream) throws IOException {
        RunMemoryStore memoryStore = new RunMemoryStore(context);
        List<MemoriesCodec.Entry> entries = new ArrayList<>();
        for (Track track : tracks) {
            RunMemory memory = memoryStore.get(track.id());
            if (memory == null) {
                continue;
            }
            List<String> kmzPhotoPaths = new ArrayList<>();
            if (fileTrackExporter.isExportPhotos()) {
                File photoDir = FileUtils.getPhotoDir(context, track.id());
                int index = 0;
                for (String photoName : memory.photoNames()) {
                    File photoFile = new File(photoDir, photoName);
                    if (photoFile.isFile()) {
                        String ext = photoName.lastIndexOf('.') >= 0
                                ? photoName.substring(photoName.lastIndexOf('.')) : ".jpg";
                        String kmzPath = KMZ_MEMORIES_DIR + File.separatorChar + track.uuid() + "-" + index + ext;
                        addFile(zipOutputStream, photoFile, kmzPath);
                        kmzPhotoPaths.add(kmzPath);
                    }
                    index++;
                }
            }
            entries.add(new MemoriesCodec.Entry(track.uuid().toString(), memory.mood(), kmzPhotoPaths));
        }

        if (entries.isEmpty()) {
            return;
        }
        zipOutputStream.putNextEntry(new ZipEntry(KMZ_MEMORIES_MANIFEST));
        zipOutputStream.write(MemoriesCodec.encode(entries).getBytes(StandardCharsets.UTF_8));
        zipOutputStream.closeEntry();
    }

    private void addFile(ZipOutputStream zipOutputStream, File file, String zipPath) throws IOException {
        try (InputStream inputStream = new FileInputStream(file)) {
            zipOutputStream.putNextEntry(new ZipEntry(zipPath));
            readToOutputStream(inputStream, zipOutputStream);
            zipOutputStream.closeEntry();
        } catch (FileNotFoundException e) {
            Log.e(TAG, "could not add file to zip: " + zipPath);
        }
    }
}
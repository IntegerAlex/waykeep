package com.waykeep.app.io.file.integrity;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Canonical KMZ manifest (format version 1). The UTF-8 bytes returned by {@link #fromKmz} are the
 * exact bytes the app signs, so field order, hex casing and the "waykeep/" exclusion are part of
 * the format and must not change without bumping the version.
 */
public final class KMZManifest {

    private static final int FORMAT_VERSION = 1;
    private static final String WAYKEEP_PREFIX = "waykeep/";
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private KMZManifest() {
    }

    /** {@code bytes} is the exact UTF-8 JSON that gets signed. */
    public record Manifest(byte[] bytes, int entryCount, long totalBytes) {
    }

    /** Hashes every non-{@code waykeep/} entry of a KMZ and builds the canonical JSON. */
    public static Manifest fromKmz(byte[] kmzBytes, Plausibility plausibility) throws IOException {
        MessageDigest sha256;
        try {
            sha256 = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 unavailable", e);
        }

        List<FileEntry> files = new ArrayList<>();
        long totalBytes = 0;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(kmzBytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                // Always drain the entry: ZipInputStream only checks the CRC at EOF.
                boolean included = !entry.getName().startsWith(WAYKEEP_PREFIX);
                sha256.reset();
                long size = 0;
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    if (included) {
                        sha256.update(buffer, 0, read);
                        size += read;
                    }
                }
                if (included) {
                    files.add(new FileEntry(entry.getName(), size, toHex(sha256.digest())));
                    totalBytes += size;
                }
            }
        }
        files.sort(Comparator.comparing(FileEntry::name));

        byte[] json = buildJson(files, totalBytes, plausibility).getBytes(StandardCharsets.UTF_8);
        return new Manifest(json, files.size(), totalBytes);
    }

    /** Reads the counts back from an existing manifest, keeping the original signed bytes. */
    public static Manifest parse(byte[] manifestBytes) throws IOException {
        try {
            JSONObject root = new JSONObject(new String(manifestBytes, StandardCharsets.UTF_8));
            return new Manifest(manifestBytes, root.getInt("entryCount"), root.getLong("totalBytes"));
        } catch (JSONException e) {
            throw new IOException("Malformed KMZ manifest", e);
        }
    }

    private static String buildJson(List<FileEntry> files, long totalBytes, Plausibility plausibility) {
        StringBuilder json = new StringBuilder();
        json.append("{\"formatVersion\":").append(FORMAT_VERSION)
                .append(",\"entryCount\":").append(files.size())
                .append(",\"totalBytes\":").append(totalBytes)
                .append(",\"files\":[");
        for (int i = 0; i < files.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            FileEntry file = files.get(i);
            json.append("{\"name\":").append(JSONObject.quote(file.name()))
                    .append(",\"size\":").append(file.size())
                    .append(",\"sha256\":").append(JSONObject.quote(file.sha256())).append('}');
        }
        json.append("],\"plausibility\":{\"verdict\":").append(JSONObject.quote(plausibility.verdict()))
                .append(",\"reasons\":[");
        List<String> reasons = plausibility.reasons();
        for (int i = 0; i < reasons.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append(JSONObject.quote(reasons.get(i)));
        }
        return json.append("]}}").toString();
    }

    private static String toHex(byte[] bytes) {
        char[] hex = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xff;
            hex[i * 2] = HEX[value >>> 4];
            hex[i * 2 + 1] = HEX[value & 0x0f];
        }
        return new String(hex);
    }

    private record FileEntry(String name, long size, String sha256) {
    }
}

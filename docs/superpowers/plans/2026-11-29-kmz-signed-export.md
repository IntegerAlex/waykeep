# KMZ Signed Export Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make every KMZ exported by Waykeep carry a canonical SHA-256 manifest and, where the device has a hardware-backed key, an attested ECDSA signature whose signed payload includes the track plausibility verdict, with unsigned fallback on any failure.

**Architecture:** New plain-Java helpers under `io.file.integrity` build the manifest, compute the plausibility verdict and sign it via Android Keystore. `KMZTrackExporter` stages a normal KMZ in app-private storage, appends the two `waykeep/` files, then copies the result to the caller's `OutputStream`; any signing failure produces the original unsigned archive plus a warning. No new dependency, no schema change.

**Tech Stack:** Java 17, Android SDK 26+, `java.util.zip`, `android.util.Xml`, `java.security`, Android Keystore, JUnit 4 (`junit:junit:4.13.2`, `org.json:json:20240303`).

**Spec:** `docs/superpowers/specs/2026-11-29-kmz-integrity-and-peer-verification-design.md`

## Global Constraints

- `minSdk 26`, Java `sourceCompatibility`/`targetCompatibility` 17, `compileSdk`/`targetSdk` 37.
- No new app dependency; no Kotlin; `viewBinding = true`, never `findViewById`.
- All product flavors use a prefix: verify with `:testIrreproducibleDebugUnitTest` and `:compileIrreproducibleDebugJavaWithJavac`.
- No SQLite on the main thread; all ZIP/crypto work on an executor.
- No change to `doc.kml` or `memories.json` bytes, no DB migration, no mock-provider signal in v1.
- Every signing failure degrades to unsigned export with a warning; never throw into the export flow.
- Format version starts at 1; `plausibility` lives inside `manifest.json`, never in `attestation.json`.

## Review Focus

- A device whose Keystore has no hardware-backed key must still export the track, unsigned, with a warning — Task 4 test `noHardwareKeyExportsUnsignedWithWarning`.
- A truncated or corrupt staged archive must produce unsigned export, not a crash — Task 2 test `truncatedArchiveReturnsErrors`.
- Flipping a byte in `doc.kml` after signing must break manifest verification — Task 1 test `flippedKmlByteBreaksManifest`.
- Adding or removing an archive entry must be detected, not just editing — Task 1 test `extraEntryBreaksManifest`.
- `isFromMockProvider()` is absent from v1 plausibility; a KMZ with no mock metadata must still verify — Task 2 test `plausibilityIgnoresMockSignal`.

---

### Task 1: Canonical manifest

**Files:**
- Create: `src/main/java/com/waykeep/app/io/file/integrity/Plausibility.java`
- Create: `src/main/java/com/waykeep/app/io/file/integrity/KMZManifest.java`
- Test: `src/test/java/com/waykeep/app/io/file/integrity/KMZManifestTest.java`

**Interfaces:**
- Produces: `record Plausibility(String verdict, List<String> reasons)` in its own file, consumed by every later task.
- Produces: `final class KMZManifest` with nested `record Manifest(byte[] bytes, int entryCount, long totalBytes)`, `static Manifest fromKmz(byte[] kmzBytes, Plausibility plausibility) throws IOException`, and `static Manifest parse(byte[] manifestBytes) throws IOException`. `Manifest.bytes` is the exact UTF-8 JSON that gets signed.

- [ ] **Step 1: Write the failing tests**

```java
private static Plausibility p(String verdict) { return new Plausibility(verdict, List.of()); }

@Test public void manifestIsDeterministic() throws Exception {
  byte[] kmz = fixtureKmz(); // helper in the test: ZIP with doc.kml and images/1.jpg
  assertArrayEquals(
    KMZManifest.fromKmz(kmz, p("clean")).bytes(),
    KMZManifest.fromKmz(kmz, p("clean")).bytes());
}
@Test public void flippedKmlByteBreaksManifest() throws Exception {
  Manifest a = KMZManifest.fromKmz(fixtureKmz(), p("clean"));
  Manifest b = KMZManifest.fromKmz(fixtureKmzWithChangedKml(), p("clean"));
  assertFalse(Arrays.equals(a.bytes(), b.bytes()));
}
@Test public void extraEntryBreaksManifest() throws Exception {
  Manifest a = KMZManifest.fromKmz(fixtureKmz(), p("clean"));
  Manifest b = KMZManifest.fromKmz(fixtureKmzPlusExtraEntry(), p("clean"));
  assertNotEquals(a.entryCount(), b.entryCount());
}
@Test public void plausibilityIsInsideSignedBytes() throws Exception {
  String clean = new String(KMZManifest.fromKmz(fixtureKmz(), p("clean")).bytes(), UTF_8);
  String flagged = new String(KMZManifest.fromKmz(fixtureKmz(), p("suspicious")).bytes(), UTF_8);
  assertTrue(clean.contains("\"verdict\":\"clean\""));
  assertTrue(flagged.contains("\"verdict\":\"suspicious\""));
}
```

Test helpers used in all task snippets (`fixtureKmz()`, `fixtureKmzWithChangedKml()`, `fixtureKmzPlusExtraEntry()`, `FakeBackend`, `kmlWithPoints(...)`, `kmzWithEntry(...)`, `exportWith(...)`, `exportWithThrowingBackend()`, `exportWithCorruptedStagingOnce()`, `zipContains(...)`, `readEntry(...)`, `originalKml()`) are local to their test class. `FakeBackend` returns a fixed `TrackSigner.Signed`, so JVM tests never touch Android Keystore.

- [ ] **Step 2: Run the tests**

Run: `cd /home/akshat/Projects/OpenTracks && ./gradlew :testIrreproducibleDebugUnitTest --tests '*KMZManifestTest'`
Expected: FAIL — class does not exist.

- [ ] **Step 3: Define `Plausibility` and implement `KMZManifest`**

Create the record `Plausibility(String verdict, List<String> reasons)` in `Plausibility.java`. Then:

Use `ZipInputStream`; read every entry to EOF so CRC is enforced; hash with `MessageDigest.getInstance("SHA-256")`; emit compact JSON with keys in fixed order: `formatVersion`, `entryCount`, `totalBytes`, `files` (sorted by name, each `name`/`size`/`sha256`), `plausibility` (`verdict`, `reasons`). Skip entries whose name starts with `waykeep/`. `parse` reads the same fields without recomputing.

- [ ] **Step 4: Re-run the tests** — Expected: PASS.
- [ ] **Step 5: Commit** — `git add` the two files; `git commit -m "feat: canonical KMZ manifest with signed plausibility"`.

---

### Task 2: Bounded archive checks and plausibility

**Files:**
- Create: `src/main/java/com/waykeep/app/io/file/integrity/TrackIntegrity.java`
- Test: `src/test/java/com/waykeep/app/io/file/integrity/TrackIntegrityTest.java`

**Interfaces:**
- Consumes: `Plausibility` from Task 1.
- Produces: `static Plausibility analyseKml(byte[] kmlBytes)`, `static List<String> checkArchive(byte[] kmzBytes)` (empty list means OK). Constants `MAX_ARCHIVE_BYTES = 25L * 1024 * 1024`, `MAX_ENTRIES = 512`, `MAX_XML_DEPTH = 64`, `MAX_DECOMPRESSION_RATIO = 100`.

- [ ] **Step 1: Write the failing tests**

```java
@Test public void truncatedArchiveReturnsErrors() {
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
@Test public void pathTraversalEntryIsRejected() {
  assertTrue(TrackIntegrity.checkArchive(kmzWithEntry("../evil.kml")).size() > 0);
}
```

- [ ] **Step 2: Run tests** — `./gradlew :testIrreproducibleDebugUnitTest --tests '*TrackIntegrityTest'` — Expected: FAIL.
- [ ] **Step 3: Implement `TrackIntegrity`**

`checkArchive`: enforce size/entry/ratio caps, reject `..`, leading `/`, drive letters; read every entry to EOF so CRC is checked. `analyseKml`: `XmlPullParser`, require timestamped track points, monotonic time, valid lat/lng; compute per-segment distance/time and flag jumps and implausible pace for the activity type; no schema or DB reads.

- [ ] **Step 4: Re-run tests** — Expected: PASS.
- [ ] **Step 5: Run compile check** — `./gradlew :compileIrreproducibleDebugJavaWithJavac` — Expected: PASS.
- [ ] **Step 6: Commit** — `git commit -m "feat: bounded KMZ checks and track plausibility"`.

---

### Task 3: Keystore signer

**Files:**
- Create: `src/main/java/com/waykeep/app/io/file/integrity/TrackSigner.java`
- Test: `src/test/java/com/waykeep/app/io/file/integrity/TrackSignerTest.java`

**Interfaces:**
- Consumes: `KMZManifest.Manifest` from Task 1.
- Produces: nested `public interface SigningBackend { Signed sign(byte[] manifestBytes) throws SigningException; }`, nested `public static class SigningException extends Exception`, nested `public record Signed(String signatureBase64, String publicKeyBase64, List<String> certificateChainBase64, boolean hardwareBacked, String attestedAt)`, `class TrackSigner`, constructor `TrackSigner(SigningBackend backend)`, `String attest(Manifest manifest, String appVersion) throws SigningException` returning the exact UTF-8 `attestation.json` bytes as a String (including `appVersion`, `hardwareBacked`, `attestedAt`, and no plausibility). Also `TrackSigner.android(Context)` factory using the real Keystore backend.

- [ ] **Step 1: Write the failing tests**

```java
@Test public void attestationCoversExactManifestBytes() throws Exception {
  Manifest m = KMZManifest.fromKmz(fixtureKmz(), new Plausibility("clean", List.of()));
  String json = new TrackSigner(new FakeBackend()).attest(m, "v1.2.0");
  assertTrue(json.contains("\"signature\""));
  assertTrue(json.contains("\"hardwareBacked\":true"));
  assertFalse(json.contains("plausibility")); // it lives in the manifest, not here
}
@Test(expected = TrackSigner.SigningException.class)
public void backendFailureThrowsSigningException() throws Exception {
  Manifest m = KMZManifest.fromKmz(fixtureKmz(), new Plausibility("clean", List.of()));
  new TrackSigner(bytes -> { throw new TrackSigner.SigningException("no key"); })
      .attest(m, "v1.2.0");
}
```

- [ ] **Step 2: Run tests** — Expected: FAIL.
- [ ] **Step 3: Implement `TrackSigner`**

Generate a per-export P-256 key with `KeyGenParameterSpec.Builder(alias, PURPOSE_SIGN)`, `setDigests(DIGEST_SHA256)`, `setSignatureAlgorithm(SIGNATURE_ALGORITHM_ECDSA_P256_WITH_SHA256)`, `setAttestationChallenge(MessageDigest.getInstance("SHA-256").digest(manifest.bytes))`. Require `KeyInfo.isInsideSecureHardware()`; otherwise throw `SigningException`. Sign `manifest.bytes`, export the cert chain, delete the alias after success. Backend is injected so JVM tests never touch Android Keystore.

- [ ] **Step 4: Re-run tests and compile check** — Expected: PASS.
- [ ] **Step 5: Commit** — `git commit -m "feat: hardware-backed KMZ signature with manifest-bound attestation"`.

---

### Task 4: Wire signed export into `KMZTrackExporter` with unsigned fallback

**Files:**
- Modify: `src/main/java/com/waykeep/app/io/file/exporter/KMZTrackExporter.java:71-95`
- Modify: `src/main/java/com/waykeep/app/io/file/exporter/ExportUtils.java:85-130`
- Modify: `src/main/res/values/strings.xml`
- Test: `src/test/java/com/waykeep/app/io/file/exporter/KMZExportSigningTest.java`

**Interfaces:**
- Consumes: `KMZManifest.fromKmz`, `TrackSigner.attest`, `TrackIntegrity.checkArchive`.
- Produces: `KMZTrackExporter.lastSigningWarning()` returning `String` or `null`; boolean `writeTrack` contract unchanged; signed exports contain `waykeep/manifest.json` and `waykeep/attestation.json`.

- [ ] **Step 1: Write the failing tests**

```java
@Test public void signedExportContainsBothFiles() throws Exception {
  byte[] out = exportWith(new FakeBackend());
  assertTrue(zipContains(out, "waykeep/manifest.json"));
  assertTrue(zipContains(out, "waykeep/attestation.json"));
  assertEquals("doc.kml bytes", originalKml, readEntry(out, "doc.kml"));
}
@Test public void noHardwareKeyExportsUnsignedWithWarning() throws Exception {
  byte[] out = exportWith(bytes -> { throw new SigningException("software key"); });
  assertFalse(zipContains(out, "waykeep/manifest.json"));
  assertNotNull(exporter.lastSigningWarning());
}
@Test public void signerNeverBreaksExport() throws Exception {
  byte[] out = exportWithThrowingBackend();
  assertTrue(zipContains(out, "doc.kml"));
}
@Test public void manifestMismatchRetriesThenFallsBack() throws Exception {
  byte[] out = exportWithCorruptedStagingOnce();
  assertTrue(zipContains(out, "doc.kml"));
  assertNotNull(exporter.lastSigningWarning());
}
```

- [ ] **Step 2: Run tests** — Expected: FAIL.
- [ ] **Step 3: Implement two-phase export**

Write normal entries to a `FileOutputStream` in app-private `cacheDir`, close it, read bytes, run `checkArchive`, build the manifest with `TrackIntegrity.analyseKml` as its plausibility, call the signer, append the two files via a second `ZipOutputStream` copy into a **final staging file**, then copy those finished bytes to the caller's `OutputStream` and `flush()`. Catch `Exception` around signing only; on any failure rebuild from the unsigned staged archive and set `lastSigningWarning` to a string resource. Before the final copy, reopen the final staging file and verify: every hash in `files` matches, and the entry set equals `files` plus exactly `waykeep/manifest.json` and `waykeep/attestation.json`. On mismatch retry once with a fresh final staging file, then fall back to unsigned. Do not retry after copying has begun. Preserve the existing caller threading; never move this work to the main thread. Where a caller supplies a file path, write to a temp file and rename atomically; where it supplies an `OutputStream`, flush and do not claim atomicity. Existing callers keep working unchanged.

- [ ] **Step 4: Add the warning string and display**

Add `export_unsigned_warning` = "Exported without verification — this device could not sign the file." In both `ExportUtils.exportTrack(...)` overloads, after a successful KMZ export, if `lastSigningWarning() != null`, post a `Toast.makeText(context, R.string.export_unsigned_warning, Toast.LENGTH_LONG)` from `new Handler(Looper.getMainLooper())` — the utility runs off the main thread. Do not block the user's share flow.

- [ ] **Step 5: Run tests, compile check, and full unit suite**

Run `./gradlew :testIrreproducibleDebugUnitTest :compileIrreproducibleDebugJavaWithJavac`
Expected: PASS, including all pre-existing tests.

- [ ] **Step 6: Commit** — `git commit -m "feat: sign KMZ exports by default with unsigned fallback"`.

---

### Task 5: Build and release-facts verification

**Files:** none (verification task)

- [ ] **Step 1: Build the APK**

Run: `./gradlew :assembleIrreproducibleDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 2: Run the unit suite**

Run: `./gradlew :testIrreproducibleDebugUnitTest`
Expected: zero failures.

- [ ] **Step 3: Confirm release signer fact unchanged**

Run: `grep -n certSha256 website/src/lib/site.ts`
Expected: `10a76228001d51448bec8ab43036bf491cba176f6f6e924a18a108607388fb3c` — the app plan must not introduce a new signing key.

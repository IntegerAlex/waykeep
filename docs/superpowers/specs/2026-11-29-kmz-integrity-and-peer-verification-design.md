# KMZ Integrity and Peer Verification

**Status:** Draft for approval
**Date:** 2026-11-29

## Intent

Waykeep exports tracks as KMZ. Today a KMZ is just a ZIP with `doc.kml`, optional images and `memories.json`; anyone can edit the KML and nothing in the file reveals it. The user wants a peer to be able to check a KMZ they received: did this file come out of a genuine Waykeep install, was it changed afterwards, and did Waykeep's own check flag the track?

The app must do the signing. The website must do the verification, entirely in the peer's browser, without uploading the file.

This is **integrity and origin evidence, not proof of a run**. A phone carried in a car can produce a plausible track. The UI must say so in plain words.

## Goals

- Sign every KMZ export by default from the Android app, using a hardware-backed key where the device supports it.
- Let anyone verify a received KMZ on the Waykeep website without uploading it.
- Detect byte edits, added or removed archive entries, and signature/attestation failures.
- Include Waykeep's own plausibility verdict inside the signed payload so a peer knows it was not edited after export.
- Never crash, hang, or lose a track because signing failed; degrade to an unsigned export with a warning.
- Keep all existing KMZ imports working, including archives with no signature.

## Non-goals

- No server, account, telemetry, or upload of any track or KMZ.
- No claim that a verified file proves the activity happened, was run by a particular person, or was not recorded from a vehicle.
- No new dependency in the Android app; Java 17 and Android SDK APIs only (`java.util.zip`, `android.util.Xml`, `java.security`, Android Keystore).
- No changes to `doc.kml` content or to the existing `memories.json` format.
- No schema migration in v1. `isFromMockProvider()` exists only in the pruning diagnostics journal, so it is not a reliable input for an export done later and is **not** part of the v1 plausibility check. Persisting it on track points is a possible later enhancement, not this project.
- No in-app peer verifier UI; the app's only new UI is a warning when an export could not be signed, plus an optional self-check of a local track.

## What a verification result means

| Verdict | Meaning |
|---|---|
| Verified | The archive matches its manifest, the signature is valid, and the device key is attested to the official Waykeep signing certificate on secure hardware. |
| Modified | One or more entries differ from the signed manifest, or an entry was added or removed. |
| Unknown signer | Internally consistent signature, but the key cannot be tied to the official app — for example a self-signed key or a development build. |
| Unverified | No signature block; this is a normal older Waykeep export or an unsigned fallback. Not a failure of import. |
| Flagged | A verified file whose signed plausibility verdict was "suspicious", with the reasons from the app. |

## KMZ format extension (version 1)

Keep `doc.kml`, `images/` and `memories.json` byte-for-byte as today. Add exactly two entries when signing succeeds:

- `waykeep/manifest.json` — UTF-8, deterministic key order. Contains `formatVersion` (integer, starts at 1), `entryCount`, `totalBytes`, a `files` array sorted by name, and a `plausibility` object (`verdict` plus `reasons`). Each file item is `{ "name": String, "size": number, "sha256": lowercase hex }`. It covers every archive entry **except the two `waykeep/` files themselves**. The `plausibility` object lives here — not in `attestation.json` — so the signature covers it and a peer can trust that the verdict was not edited after export. The app signs the exact UTF-8 bytes of this JSON.
- `waykeep/attestation.json` — UTF-8 JSON containing `formatVersion`, `signature` (base64, ECDSA SHA-256 over the manifest bytes), `publicKey` (base64 DER SubjectPublicKeyInfo), `certificateChain` (array of base64 DER X.509 certs), `appVersion`, `attestedAt` (device-reported ISO-8601 time, explicitly labeled as device time), and `hardwareBacked` (boolean). It deliberately contains **no plausibility data** — that lives in the signed manifest.

A verifier must treat unknown `formatVersion` as "unverified, newer format" rather than guessing. Unsigned exports contain neither file.

## App side

### Classes

- `io.file.exporter.KMZTrackExporter` — existing; gains a two-phase write (see below) and calls the signer.
- `io.file.integrity.KMZManifest` — builds and parses the canonical manifest; SHA-256 via `MessageDigest`.
- `io.file.integrity.TrackSigner` — Keystore key creation, attestation challenge, signing, cert chain extraction.
- `io.file.integrity.TrackIntegrity` — bounded ZIP/KML checks and plausibility verdict; reused by signer and optional self-check.
- Signing status is exposed as `KMZTrackExporter.lastSigningWarning()`; no separate result class is needed.

All are plain Java in `src/main/java`; no new dependency, no SQLite on the main thread.

### Signing flow (per export)

1. Write all normal KMZ entries to a staging temp file in app-private storage first. `KMZTrackExporter.writeTrack(List<Track>, OutputStream)` currently streams straight to a caller-provided `OutputStream` (used by ShareContentProvider, ExportUtils, BackupWorker and ShareUtils), so the signer must stage the archive before the final copy rather than change every caller.
2. Read the staged archive once, compute the canonical manifest and the plausibility verdict from the **same in-memory track data used to write `doc.kml`** — no re-read of SQLite between check and sign.
3. Generate a **new per-export P-256 key pair** in Android Keystore with purpose `SIGN`, digest SHA-256, signature algorithm `SHA256withECDSA`, and `setAttestationChallenge(SHA-256(manifestBytes))`. Check `KeyInfo.isInsideSecureHardware()`; require it for a "verified" export.
4. Sign the manifest bytes with that key, read the certificate chain, then delete the key alias after the archive is successfully finalized so the keystore does not grow.
5. Append `waykeep/manifest.json` and `waykeep/attestation.json` to the staged archive, then copy the finished bytes to the caller's `OutputStream`.
6. Before copying anything to the caller's stream, reopen the finalized staging archive and verify every manifest hash against it. The entry set must equal the manifest's `files` list **plus exactly the two `waykeep/` files**, which the manifest deliberately excludes. On mismatch, retry once with a fresh staging file; on second failure, export unsigned. Once the final copy has started, do not retry — a partial `OutputStream` cannot be rewound.
7. `flush()` the target stream; where the caller uses a file path, use temp-file + atomic rename. Where the caller supplies an `OutputStream`, flush and never claim atomicity we cannot provide.

### Failure policy — export must never break

Every signing step is wrapped. Any `KeyStoreException`, `InvalidKeyException`, `SignatureException`, `NoSuchAlgorithmException`, `IOException`, interrupted thread, lack of hardware backing, or unexpected runtime exception results in a plain unsigned KMZ plus a non-blocking in-app warning ("Exported without verification — this device could not sign it"). No exception escapes into the export UI. The original track is never modified, overwritten or deleted.

Bounded parsing and resource limits apply to both app and verifier: archive size ≤ 25 MB, entry count ≤ 512, XML depth ≤ 64, decompression ratio ≤ 100:1, reject entry names containing `..`, a leading `/`, or a drive letter. Parsing uses `ZipInputStream` and `XmlPullParser`; no DOM, no unbounded buffering. All work runs on an executor, never the main thread.

### Plausibility check

`TrackIntegrity` checks: ZIP CRC and completeness, KML well-formedness, required timestamps on track points, monotonic time, latitude/longitude in range, no teleport jumps (distance over time beyond a configurable ceiling), plausible speed and pace for the activity type, and duplicate or zero-length segments. It returns `clean` or `suspicious` with human-readable reasons. This is a heuristic, not an authority.

## Website verifier

A new route `/verify` on the Waykeep website, in the website's own git repository. A small Rust crate compiled to WASM (`wasm-bindgen`) provides the verifier core: `zip` + `quick-xml` for parsing and `sha2` + `p256` + `x509-parser` for crypto and chain parsing. It is bundled lazily — loaded only when a KMZ is dropped — so the homepage does not pay for it.

Checks, in order: archive limits and entry names; recompute every SHA-256 and compare with the manifest; entry set equality; ECDSA signature over the exact manifest bytes; X.509 chain to a bundled Google hardware attestation root; attestation challenge equals the manifest hash; `attestationApplicationId` signing-certificate digest equals one of the accepted Waykeep release signing-certificate fingerprints (no Play listing); security level; then display the signed plausibility verdict. The verifier's entry-set check must expect the manifest's `files` array **plus exactly `waykeep/manifest.json` and `waykeep/attestation.json`** — those two are excluded from the manifest by design, not extra files.

Trust anchors and the official signing certificate fingerprint are constants in the website release facts, kept beside the existing APK SHA-256 and signer fingerprint. Waykeep has **no Google Play listing**: distribution is a signed APK from GitHub releases, so the pinned identity is the existing release signing certificate SHA-256 already published in `website/src/lib/site.ts`, not a Play App Signing key. Maintain a small list of accepted fingerprints so key rotation can be added without changing the format. Debug, nightly and irreproducible builds signed with another key produce "Unknown signer"; no Play release is part of this work.

A key is accepted only when `KeyInfo.isInsideSecureHardware()` is true and the attestation security level is `TRUSTED_ENVIRONMENT` or `STRONG_BOX`; software-backed keys cause an unsigned export. Both Google's published hardware attestation root and the OEM roots used by Android devices are accepted; chains rooted elsewhere, missing `attestationApplicationId`, or an app-signing fingerprint outside the accepted list yield "Unknown signer", never "Modified". Test anchors must be injectable. Expired or otherwise untrusted certificates are reported separately from content tampering, following C2PA's practice of not equating "untrusted" with "modified"; no revocation fetch is performed.

The page never sends the file anywhere. Set `Content-Security-Policy` with `connect-src 'self'`, `worker-src 'self' blob:` and `script-src 'self' 'wasm-unsafe-eval'`; load WASM from the site's own origin; do not fetch remote manifests or revocation lists. Copy on the page states clearly that a verified file does not prove the activity happened.

## Verification and tests

Pure-JVM JUnit tests already exist (`testImplementation 'junit:junit:4.13.2'`, `org.json`). Add focused checks for: deterministic manifest bytes; flipped-byte tamper detection; missing and extra entry detection; truncated ZIP and malformed KML returning `Unsigned`/`Failed` rather than throwing; injected signer failure falling back to unsigned; plausibility verdict being inside the signed payload; and boundary values for the resource limits. Website: tests for each verdict branch using small fixture KMZ files, plus a browser check that a dropped file produces no network request.

## Backward compatibility and rollout

Old KMZ files contain no `waykeep/` entries and continue to import unchanged; the website reports "Unverified", not an error. The website can ship before the app: it will simply report unverified until signed exports exist. App release notes mention that exports are now signed where the device supports it and that unsigned exports are labeled.

## Builder latitude

The following are implementation choices, not decisions requiring the author: exact JSON field spelling inside the two new files (as long as both sides agree), key alias naming, the specific speed/jump ceilings used by the plausibility heuristic, where the in-app warning is shown, and the WASM package name. The hard constraints are the trust model, the failure policy, the file staying in the browser, and the honesty of the UI copy.

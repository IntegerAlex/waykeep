# KMZ Peer Verifier Website Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a `/verify` page to the Waykeep website where a peer can drop a KMZ and get an honest integrity/origin verdict, computed entirely in the browser with no upload.

**Architecture:** A small Rust crate compiled to WASM parses the ZIP and KML, recomputes the manifest hashes, verifies the ECDSA signature and hardware attestation chain, and returns a JSON verdict. The TanStack Start route loads the WASM lazily and renders the verdict. Trust anchors and the accepted Waykeep signing-certificate fingerprint live in the existing release facts module.

**Tech Stack:** Rust (`zip`, `quick-xml`, `sha2`, `p256`, `x509-parser`, `wasm-bindgen`, `serde`), wasm-pack, TanStack Start React, Vitest, WebCrypto-free (all crypto in WASM).

**Spec:** `docs/superpowers/specs/2026-11-29-kmz-integrity-and-peer-verification-design.md`

## Global Constraints

- Website work happens in `/home/akshat/Projects/OpenTracks/website` on branch `master`; app repo is untouched by this plan.
- The KMZ never leaves the browser: `Content-Security-Policy` must include `connect-src 'self'`, `worker-src 'self' blob:`, `script-src 'self' 'wasm-unsafe-eval'`. No remote manifest or revocation fetch.
- Accept TEE and StrongBox only; software-backed keys are not "Verified".
- Accepted app identity is the existing GitHub release certificate SHA-256 `10a76228001d51448bec8ab43036bf491cba176f6f6e924a18a108607388fb3c`, held in a list so rotation can be added. There is no Play listing; do not add one.
- Verdict vocabulary is exactly: `verified`, `modified`, `unknown signer`, `unverified`, `flagged`.
- UI copy must state that a verified file does not prove the activity happened.
- Lazy-load WASM only after a file is chosen; the homepage bundle must not include it.

## Review Focus

- A KMZ with no `waykeep/` entries must report `unverified`, not an error — Task 1 test `legacy_kmz_is_unverified`.
- A certificate chain rooted outside the bundled anchors must report `unknown signer`, never `modified` — Task 1 test `foreignRootIsUnknownSigner`.
- A flipped byte in `doc.kml` must report `modified` — Task 1 test `flippedKmlByteIsModified`.
- The signed `plausibility` verdict must be displayed, and a flipped verdict must break the signature — Task 1 tests `flaggedFileReportsFlagged` and `editedPlausibilityIsModified`.
- A dropped file must generate no network request — Task 3 browser test `noNetworkOnVerify`.

---

### Task 1: Rust verifier core

**Files:**
- Create: `website/crates/kmz-verify/Cargo.toml`
- Create: `website/crates/kmz-verify/src/lib.rs`
- Test: `website/crates/kmz-verify/src/lib.rs` (`#[cfg(test)]` module)

**Interfaces:**
- Consumes: the KMZ format in the design doc; anchors passed as `VerifierAnchors { roots: Vec<Vec<u8>>, acceptedSignerFingerprints: Vec<String> }`.
- Produces: `pub struct VerifierAnchors { roots: Vec<Vec<u8>>, accepted_signers: Vec<String> }` (roots are DER bytes, signers are lowercase hex SHA-256); `pub fn verify_kmz(bytes: &[u8], anchors: &VerifierAnchors) -> Result<Verdict, VerifyError>` where `Verdict { status: &'static str, reasons: Vec<String>, plausibility: Option<Plausibility> }` and `Plausibility { verdict: String, reasons: Vec<String> }`; `wasm_bindgen` export `verify_kmz_wasm(bytes: &[u8], anchors_json: &str) -> Result<String, JsValue>` returning the verdict as JSON. `anchors_json` is `{"roots":["<base64 DER>",...],"accepted_signers":["<lowercase hex sha256>",...]}`, produced from the constants in Task 2. Test fixtures and `test_anchors()` are local to the `#[cfg(test)]` module.

- [ ] **Step 1: Write the failing Rust tests**

```rust
#[test] fn flipped_kml_byte_is_modified() {
  let v = verify_kmz(&mutated_kmz(), &test_anchors()).unwrap();
  assert_eq!(v.status, "modified");
}
#[test] fn legacy_kmz_is_unverified() {
  assert_eq!(verify_kmz(&legacy_kmz(), &test_anchors()).unwrap().status, "unverified");
}
#[test] fn foreign_root_is_unknown_signer() {
  assert_eq!(verify_kmz(&signed_with_foreign_root(), &test_anchors()).unwrap().status, "unknown signer");
}
#[test] fn flagged_file_reports_flagged() {
  let v = verify_kmz(&signed_flagged_kmz(), &test_anchors()).unwrap();
  assert_eq!(v.status, "flagged");
  assert!(!v.plausibility.unwrap().reasons.is_empty());
}
#[test] fn edited_plausibility_is_modified() {
  assert_eq!(verify_kmz(&kmz_with_signature_intact_but_verdict_edited(), &test_anchors()).unwrap().status, "modified");
}
```

- [ ] **Step 2: Run tests**

Run: `cd /home/akshat/Projects/OpenTracks/website/crates/kmz-verify && cargo test`
Expected: FAIL — functions do not exist.

- [ ] **Step 3: Implement the core**

Enforce the limits from the design doc; read entries with `zip`; compare the entry set and each SHA-256 against `waykeep/manifest.json` — the expected set is the manifest's `files` array **plus exactly `waykeep/manifest.json` and `waykeep/attestation.json`**, which the manifest excludes by design; verify the P-256 ECDSA signature over the exact manifest bytes; parse the cert chain with `x509-parser`, chain to a supplied root, check the attestation challenge equals `sha256(manifestBytes)`, check `attestationApplicationId` signing-cert fingerprint is in the accepted list, and accept only `TRUSTED_ENVIRONMENT`/`STRONG_BOX`. Map content mismatch to `modified`, credential/chain problems to `unknown signer`, absence of `waykeep/` files to `unverified`, and a signed `suspicious` plausibility to `flagged`. Expose the WASM wrapper; anchors are injectable in Rust tests and passed as JSON from the browser.

- [ ] **Step 4: Re-run `cargo test`** — Expected: PASS.
- [ ] **Step 5: Build the WASM bundle**

Run: `wasm-pack build --target web --release --out-dir ../../public/vendor/kmz-verify`
Expected: `public/vendor/kmz-verify/kmz_verify.js` and `.wasm` exist.

- [ ] **Step 6: Commit in the website repo** — `git add crates/kmz-verify public/vendor/kmz-verify && git commit -m "feat: Rust/WASM KMZ verifier core"`.

---

### Task 2: Trust facts and verdict rendering route

**Files:**
- Modify: `website/src/lib/site.ts`
- Create: `website/src/routes/verify.tsx`
- Test: `website/src/test/verify.test.ts`

**Interfaces:**
- Consumes: `verify_kmz_wasm` from Task 1 and `VerdictStatus` vocabulary.
- Produces: `TRUST_ANCHORS` (base64 DER roots) and `ACCEPTED_SIGNER_FINGERPRINTS` exported from `site.ts`; route `/verify` with `export function VerifyRoute()` and `export function verdictCopy(status: VerdictStatus): string`, where `VerdictStatus` is the union of the five verdict strings.

- [ ] **Step 1: Write the failing tests**

```ts
import { verdictCopy } from "../routes/verify";
it("labels every verdict", () => {
  expect(verdictCopy("unverified")).toMatch(/older Waykeep export/);
  expect(verdictCopy("modified")).toMatch(/changed/);
  expect(verdictCopy("flagged")).toMatch(/Waykeep's own check/);
  expect(verdictCopy("verified")).toMatch(/does not prove the activity happened/);
});
```

- [ ] **Step 2: Run tests** — `cd website && pnpm test` — Expected: FAIL.
- [ ] **Step 3: Add trust facts and route**

Add the two constants to `site.ts`; put the existing `certSha256` into `ACCEPTED_SIGNER_FINGERPRINTS` and the published attestation roots into `TRUST_ANCHORS`. Build `/verify` with a file input, the site's existing layout/components, lazy `import()` of the vendored WASM module only after a file is chosen, and `verdictCopy(status)` for each result. Show plausibility reasons for `flagged`. Never post or fetch the file.

- [ ] **Step 4: Re-run tests** — Expected: PASS.
- [ ] **Step 5: Add CSP headers**

Set the headers from Global Constraints in the site's hosting config (`_headers` or equivalent), covering `/verify` and the vendored WASM path.

- [ ] **Step 6: Commit** — `git commit -m "feat: add /verify page with trust facts and CSP"`.

---

### Task 3: Browser behaviour and end-to-end check

**Files:**
- Modify: `website/src/test/verify.test.ts`
- Test: manual browser check

**Interfaces:**
- Consumes: `/verify` from Task 2.

- [ ] **Step 1: Add the network assertion test**

Use Vitest + jsdom + `@testing-library/react` (already installed). Spy on `global.fetch` and `XMLHttpRequest.open` before rendering, fire a `change` event on the file input with a `File` built from a fixture KMZ, await the verdict text, then assert neither spy was called with the file bytes or any non-same-origin URL.

```ts
it("noNetworkOnVerify", async () => {
  const kmzFile = new File([legacyKmzFixtureBytes], "track.kmz"); // fixture local to the test
  const fetchSpy = vi.spyOn(globalThis, "fetch");
  render(<VerifyRoute />);
  fireEvent.change(screen.getByLabelText(/choose kmz/i), { target: { files: [kmzFile] } });
  expect(await screen.findByText(/unverified/i)).toBeTruthy();
  expect(fetchSpy).not.toHaveBeenCalled();
});
```

- [ ] **Step 2: Run tests** — `pnpm test` — Expected: FAIL if the route fetches anything.
- [ ] **Step 3: Fix any network calls**; keep WASM and worker loading same-origin.
- [ ] **Step 4: Run the full site checks**

Run: `pnpm build && pnpm test && pnpm lint`
Expected: all pass; lint may still show pre-existing Fast Refresh warnings only.

- [ ] **Step 5: Browser check with real fixtures**

Drop a legacy KMZ → "Unverified". Drop a signed KMZ produced by the app plan → "Verified" (or "Flagged" with reasons). Drop a byte-edited copy → "Modified". Watch the network tab: no request carrying file bytes.

- [ ] **Step 6: Commit** — `git commit -m "test: verify KMZ page keeps files local"`.

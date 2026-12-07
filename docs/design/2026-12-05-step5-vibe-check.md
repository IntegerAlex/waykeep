# Step 5 — Vibe & Flow Check: Protocol and Agent Self-Check Results

**Date:** 5 December 2026 · **Parent spec:** `docs/design/2026-12-05-animation-flow-vibe-research.md` §5, §7, §8 row 5
**Status:** Agent-verifiable checks done (below). **User study pending** — it needs 5–8
participants; no agent substitution is claimed. Ship criteria are defined so the study is
a fill-in exercise, not a redesign.

Steps 1–4 shipped: `871619d03` (tokenise + data-keyed lane), `0eb9af6cc` (summary-first
save screen), `00352ad25` (shared-element hero), `b895e7c58` (Toast triage).

---

## 1. The user protocol (ready to run, ~15 min/person, no analytics)

**Sample:** 5–8 owner-operators across the three runner segments in the spec
(leisure / health / competitive — segment by self-report, one question: "When you run,
what do you mostly want from the app: peace, health progress, or times?").

**Setting:** two passes per person — (a) outdoors, phone in hand/arm-band, daylight;
(b) seated review in the evening. Paper sheet or a local notes file; no SDKs, no accounts.

**Tasks (think-aloud, timed by the facilitator's watch):**

| # | Task | Success = | Record |
|---|---|---|---|
| T1 | "Record a short walk/run" (start → move a little → stop) | Recording starts, stops, lands on stopped screen | taps, seconds to recording, any hesitation word |
| T2 | "Check how you did" (find distance + moving time of T1) | Both numbers named correctly without help | taps, wrong turns |
| T3 | "Make a share image of that" | Editor reached, format chosen, image saved/shared | taps, dead ends |
| T4 | "Start again tomorrow — what would you tap?" | Correct first tap (Start, or GPS then Start) | first-tap correctness |

**Semantic differentials** (circle 1–7 after T1–T3; left pole = intended vibe):

| Axis | 1 (intended) | 7 |
|---|---|---|
| Calm ↔ Intense | calm | intense |
| Honest ↔ Gimmicky | honest | gimmicky |
| Private ↔ Social | private | social |
| Precise ↔ Vague | precise | vague |
| Supportive ↔ Judging | supportive | judging |

**Pass criteria (from spec §5/§7):** every axis median ≤ 3; no axis median moves toward
the anti-vibe pole vs the pre-Step1 baseline sheet if one was taken; T1–T3 completed
unassisted by ≥ 6/8; the save moment (T1 stop) rated supportive (≤3) by all; **no
participant calls the app "guilt-trippy", "gamey", or "shouting"** in their own words.
Fail = tune the specific axis (copy/motion), re-run failed tasks only. Revert is not
expected: every Step 1–4 change is independently revertible by commit.

**Reduced-motion arm (optional, 2 participants):** phone with "Remove animations" on,
repeat T1–T2. Pass = same completion, no visible mid-value freezes (lane/hero correct).

---

## 2. Agent self-check results (5 Dec 2026, this device, Step 4 build)

Single-rater design inspection — **not user evidence**. Recorded so the user study in §1
starts from measurements instead of impressions.

### 2.1 Task tap-counts (measured via UI hierarchy dumps)

| Task | Taps | Notes |
|---|---|---|
| Start recording (GPS scanning on) | 1 (Start) | Gated until fix (`hasGoodSignal`) — intentional, see below |
| Start recording (GPS off in app) | 2 (GPS, Start) | + fix wait; button explains state via content description |
| Open latest activity | 1 (hero) | Shared-element morph (Step 3) |
| Stop → summary-first save screen | 1 long-press | Hero + stats first, form below (Step 2, device-verified) |
| Finish/save | 1 (done icon) | Metadata stored, exports posted, back to list |
| Share image from detail | 2 (Share → Image) then editor | U11 labels retained |

### 2.2 Font-scale matrix (Home, light-on-dark screenshot review)

- **1.0:** baseline clean.
- **1.3:** clean; hero/lane/goal legible; list rows scroll under the cradled Start as designed.
- **2.0:** insight labels wrap to two lines (“4-week average: 0.4 m/ week”), streak line
  scrolls under the Start cradle at this scroll offset (content is `scroll|enterAlways`,
  recoverable by scrolling — same behaviour approved in the U12 sweep). Lane fill, goal
  text, hero date/distance/time all fully legible, nothing clipped or auto-shrunk.
  **Verdict: no tune warranted.**

### 2.3 Reduced-motion walkthrough (annotator scale = 0, restored after)

- Week lane: snaps to true final progress (marker at 1.8 m of 20 km), no freeze mid-fill. ✅
- Recording dot: static alpha 1 (existing guard). ✅
- Shared-element hero: falls back to plain launch by unit-tested gate. ✅ (code path)
- Stopped-screen settle: instant final frame by unit-tested gate. ✅ (code path)

### 2.4 Agent semantic self-rating (n=1, design intent check only)

Calm 2 · Honest 1 · Private 1 · Precise 2 · Supportive 2 (7 = anti-vibe pole).
Rationale in one line each: motion is tokenised and mostly instant (calm); lane/stats
snap to truth, uncertainty (`±m`, sats) stays visible (honest); no accounts/social
surfaces anywhere in the four flows (private); tabular mono + one-window-per-label
retained (precise); finish moment acknowledges without celebration spam (supportive).
**These numbers must be replaced by §1 participant medians before any vibe claim ships.**

### 2.5 Tune/revert decision

No tune and no revert from agent checks. Two known residuals carried forward honestly:
(1) indoor/no-fix start gating means first-record indoors waits for satellites — by
design (cold-start corruption guard), consider a clearer “start anyway with approximate
location” affordance only if §1 T1 shows confusion; (2) Step 4 denial Snackbars were
compile-verified but not device-captured (system permission re-grant interfered) —
§1 T1/T4 facilitators should glance at the Sensors denial path if a participant revokes.

---

## 3. To close Step 5

Run §1 with 5–8 people (a local running club + readout of the sheet is enough),
fill medians against the pass criteria, and append the results table here.
Until then the correct public claim is: *motion/flow verified by unit tests and device
walkthroughs; vibe validated by design inspection, user study pending.*

---

## 4. Vibe check v2 (7 Dec 2026) — after the Modern-UX pass

**Parent:** `docs/design/2026-12-07-modern-ux-strategy-plan.md` Task 6 ·
**Methods:** `docs/design/2026-12-07-ui-perception-research-protocol.md` (M1–M7, pass criteria §6)
**Build:** `feature/modern-ux`, installed `:installIrreproducibleDebug` (v1.3.1-19-gdf92c8b6f)
**Device:** 25028PC03I, 720×1640 px, 320 dpi, animations on at the start

**Status: NOT PASSED and not claimed.** The agent-verifiable steps ran; the user study and
the outdoor glance check did not, so no vibe claim can be made from this section. Every
rating below is an **agent self-rating**, not participant evidence.

### 4.1 What ran (agent-verifiable steps)

- **Step 1 — full automated verification: PASS.**
  `./gradlew :testIrreproducibleDebugUnitTest :assembleIrreproducibleDebug --console=plain`
  → `BUILD SUCCESSFUL`; test XML: **72 suites / 352 test cases, 0 failures, 0 skipped**.
- **Step 2 — screenshot matrix: CAPTURED_WITH_GAPS (45/48), visual review pending.**
  45 PNGs in `docs/design/baseline/2026-12-07-modern-ux-v2/`:
  Home / Detail / Live / Stopped × light/dark × font 1.0/1.3/2.0 × animator scale 1/0.
  **Not captured (3):** `live-dark-f20-animon`, `stopped-dark-f20-animon`,
  `stopped-light-f13-animon`. The controller's visual review found the originals invalid
  (two showed the light theme under a dark label; one showed the Stopped screen before its
  content settled), and a re-capture could not assert theme/state reliably because the
  recording-notification shade is not reliably automatable, so those three PNGs were
  deleted rather than kept mislabelled. The remaining captures had their screen identity
  verified at capture time by window focus (`TrackRecordedActivity`,
  `TrackRecordingActivity`, `TrackStoppedActivity`) and by launcher start for Home; all
  files are 720×1640 and pass a PNG chunk check. The capturing agent is text-only and
  **did not visually judge the images** — the controller/human review is the visual gate,
  especially for Review Focus #1 (Stopped at 2.0) and #3 (hero clip).
  Live/Stopped came from real recordings: start through the exported public-API activity
  (Public API toggled on for the session and restored off), open Live from the recording
  notification, long-press the pause FAB to stop, discard. Device settings were restored
  (font 1.0, night yes, animator 1.0) and the test tracks were removed (device back to
  8 tracks, max id 25, no trackpoints for trackid > 25).
- **Reduced-motion final states:** unit-tested gates cover the three hero paths
  (`startPressDurationMs(true)==0`, `heroSettleDurationMs(true)==0` +
  `heroSettleStartScale(true)==1`, shared-element transition disabled), and the matrix
  includes animator scale 0 captures for every screen and font scale.

### 4.2 What did not run (PENDING, with reasons)

| Step | Status | Reason |
|---|---|---|
| M1 50 ms + 500 ms appeal/Modern ratings | **PENDING** | needs ≥20 raters; an agent cannot stand in for people |
| M2 first-click prompts | **PENDING** | needs ≥12 participants |
| M3 moderated task test T1–T4 | **PENDING** | needs 8–12 recruited participants |
| M4 SEQ / SUS / UMUX-Lite / UEQ-style / semantic differentials | **PENDING** | follows M3 |
| M5 eye tracking | **N/A** | no lab or eye tracker in this session |
| M6 7-day diary + repeat ratings | **PENDING** | needs a week of real use after M3 |
| Step 3 outdoor glance check (sunlight, one-handed, arm-band) | **PENDING** | indoor session; no sunlight, arm-band or second person; also a physical-ergonomics check |

The screenshot matrix is not in this table: it ran, and its status is in §4.3.

### 4.3 Pass criteria (protocol §6) against current evidence

| Measure | Ship if | Status | Evidence / reason |
|---|---|---|---|
| Modern (7-point) | improves ≥0.5 | **PENDING** | no participants; agent self-rating only |
| 50 ms appeal (1–9) | not worse | **PENDING** | no participants |
| First-click accuracy | equal or better, Start ≥90% | **PENDING** | no participants |
| Task success T1–T3 | ≥90% unassisted | **PENDING** | no participants |
| SUS / UMUX-Lite | not worse by >~5 | **PENDING** | no participants |
| Calm / Honest / Supportive | ≤3 median, no axis ≥1 worse | **PENDING** | agent self-rating is 2/1/2; not participant medians |
| “Unnecessary/jumpy” mentions | ≤ baseline, zero dizzy | **PENDING** | no participants; agent-visible: no new motion on Live, reduced-motion paths snap to final state |
| 7-day repeat Modern | decline ≤0.5 | **PENDING** | needs the 7-day diary |
| Screenshot matrix | every reachable screen captured | **CAPTURED_WITH_GAPS** | 45/48 files; 3 Live/Stopped combinations could not be captured with a verified theme/state (see §4.1); visual judgment is the controller's, not the agent's |

### 4.4 Agent self-ratings (AGENT ONLY — n=1 design inspection, not user evidence)

Vibe axes: 1 = intended pole, 7 = anti-vibe pole. CHI’26 axes: 1 = poor, 7 = excellent.
These come from reading the layouts/styles and the changed code paths, not from looking at
the screenshots (text-only agent).

| Axis | Baseline (Task 1) | v2 | One-line rationale |
|---|---|---|---|
| Calm ↔ Intense | 2 | 2 | two authored hero moments only; everything frequent stays instant; Live got no new motion |
| Honest ↔ Gimmicky | 2 | 1 | waiting/countdown states are explicit, saved haptic only after persisted rows, lane stays data-keyed to truth |
| Private ↔ Social | 1 | 1 | nothing added touches accounts, network or social surfaces |
| Precise ↔ Vague | 2 | 2 | stopped numbers now house Barlow tabular; units unchanged; 2.0 crowding still open for visual review |
| Supportive ↔ Judging | 2 | 2 | settle + confirmation acknowledge the finish without celebration spam |
| Modern | 3 | 5 | 16dp clipped containment on all three heroes, emphasized Start label, house display type on Stopped, press + settle feedback |
| Easiness | 5 | 5 | auto-acquire and the explained 3-2-1 remove the hidden GPS gate; no other learnability change |

### 4.5 Known residuals for the visual review

- Stopped at font 2.0: distance/speed chain crowding (deferred from Task 3) — see
  `stopped-*-f20-*.png`.
- Start label inherits the emphasized label size (14sp, was 16sp) — see `home-*-f10-*`.
- Press scale and finish settle are transient; stills cannot capture them. Their gates are
  unit-tested and the reduced-motion final states are captured.
- The SAVED haptic cannot be sensed by an agent; the `rowsUpdated > 0` gate and the
  `SAVED → CONFIRM` mapping are unit-tested.

### 4.6 Tune / revert call

**No tune or revert can be called yet.** The criteria that decide it (Modern ≥ +0.5, Calm
median ≤ 3, task success) require participants. Agent-visible evidence shows no regression
and intact reduced-motion correctness, so there is nothing that justifies a revert now.

If the user study later fails on Calm/jitter, the independently revertible commits are
`2983defca` (Start press) and `092d16ba6`+`801dc0159` (finish settle + SAVED haptic) —
Tasks 4–5 only. Shape/type/flow commits (`59206cf05`, `8ed83e55d`, `8d018d065`,
`5fe456738`, `df92c8b6f`) are not the revert target for a motion complaint. If Modern
fails, tune type/shape/containment instead of motion, per protocol §6.


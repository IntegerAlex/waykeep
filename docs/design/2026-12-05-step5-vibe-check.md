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

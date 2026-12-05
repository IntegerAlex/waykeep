# Waykeep — Animation, Flow & Vibe: Evidence-Based Research and Motion/Flow Spec

**Date:** 5 December 2026 · **Status:** **Approved 2026-12-05 with amendments 1–4 folded into §6.2** (below). Step 1 (tokenise + week-lane data-keyed fix) ships first; Step 2 (summary-first save screen — the route settling into frame with a quiet “saved on this device”) is the next product step. Everything else stands: instant tabs, no live roll-ups, reduced-motion-as-correctness, springs deferred, no new dependencies.
**Scope:** Motion, interaction flow, and product vibe only. IA, palette, type, and the
U1–U12 decisions (route-first Home, sticky bottom bar, 160dp hero, tab structure) are
treated as settled and are not relitigated here.
**Builds on:** `UX-RESEARCH-REPORT.md` / `EVIDENCE-BASED-SUMMARY.md` (7 Nov 2026, features &
motivation), `PRODUCT.md`, `DESIGN.md`, `docs/research/Waykeep_Product_and_Brand_Review.md`.
This document fills the one hole in those: *how things move, how journeys feel in time,
and what emotional register the product should hold* — previously compressed into 3 bullets
in DESIGN.md §Motion.

**Tracker check (per AGENTS.md §1):** Codeberg searched 2026-12-05 for
`animation` / `transition` / `motion`. No upstream design issue exists (hits were dependency
bumps and false positives). This is a feature/UX proposal, not a bug fix.

**Constraint inherited from the repo:** native Java/Views, Material 3 (1.14.0, already
`Theme.Material3Expressive`), no new dependencies, no Compose migration, LiveData/`TrackDataHub`
guardrails untouched. Every spec below is implementable with theme motion tokens +
`ValueAnimator`/`ViewPager2`/shared-element APIs already present.

---

## 1. Verdict in one page

| Pillar | Today (audit) | Problem in evidence terms | Fix (one line) |
|---|---|---|---|
| **Animation** | 5 authored motions total, each hard-coded differently; activity transitions are stock `fade_in/fade_out` in 3 places | No system: durations/easing are accidental, not token-driven; the most frequent animation (week lane, every Home load) is the longest (650 ms) — exactly backwards per frequency research | Adopt Material motion tokens as the single system: Standard scheme everywhere, one Expressive moment (end-of-run), frequent = short/instant |
| **Flow** | Structure is sound (Home → Record → live → stop/save → detail → share); U1–U12 cleaned hierarchy | The emotional peak and the end of the core journey (stop → save) are a flat fade into an edit form. Peak–end research says that moment *is* the memory of the run | Make save the designed peak: summary-first end screen, route draws in once, edit fields secondary |
| **Vibe** | Words exist ("Track at dusk", neutral/non-judgemental, no shame — PRODUCT.md) but are not operationalised or measurable | Untested vibe = every future screen re-decides it. Evidence also warns the obvious alternatives (gamified, competitive, coachy) actively harm motivation | Define vibe as 3 testable axes — *calm competence / honest instrument / private companion* — and measure with semantic-differential checks, not opinions |

**The one-sentence spec:** *Motion explains state and never decorates it; the app is
instant everywhere except the one moment the user just finished something hard.*

---

## 2. What the evidence actually says

Evidence strength key: 🔴 strong/replicated · 🟡 medium (single studies, theory, product data)
· ⚪ weak/anecdotal — ⚪ claims are flagged and never load-bearing below.

### 2.1 Animation

1. **Purpose gate — feedback & comprehension only.** NN/g: motion's legitimate jobs are
   subtle feedback for micro-interactions ("action recognised"), cause→effect comprehension
   ("this appeared *because* I tapped that"), and spatial metaphors. Time-filling/delight
   animation during transitions is the kind participants call annoying in testing.
   Peripheral motion is near-irresistible to notice (rod cells) — irrelevant motion
   *degrades* UX. 🔴 (`animation-purpose-ux`, `animation-usability`, NN/g)
2. **Duration windows.** NN/g: most animations **100–500 ms**; simple feedback ≈100 ms;
   large screen changes 200–300 ms; ≈500 ms already feels like a drag. Enter > exit.
   Material 3 tokens agree at system level: short 50–200, medium 250–400, long 450–600
   (large/expressive only), extra-long 700–1000 (ambient, no user input). 🔴
   (NN/g `animation-duration`; m3.material.io easing-and-duration)
3. **Frequency downgrade.** The more often a user sees an animation, the shorter/subtler
   it must be — repeated animation is a roadblock, not polish ("nice the first time, now
   annoying" is a verbatim testing pattern). 🔴 (NN/g)
4. **Cause must start ≤100 ms after the tap**, or it stops feeling like direct manipulation
   (Nielsen's 0.1 s / 1 s / 10 s limits — still the canonical response-time model). 🔴
5. **Moderate speed feels fastest.** *Journal of Consumer Research* (2025, 6 experiments):
   perceived wait is convex in animation speed — moderate-speed animation beats static,
   slow, *and* fast. Directly relevant to save/export/tile-load waits. 🟡→🔴 for waits
   specifically (replicated experiments incl. field conversion data).
6. **Progress that accelerates near the end is judged shorter** than constant-speed
   progress (peak–end applied to indicators, NN/g). 🟡
7. **Material 3 current state (1.14):** easing/duration tokens still drive transitions;
   the new *physics/spring* scheme is Compose-first (Views support is partial — some
   components only). Expressive scheme = overshoot/bounce for hero moments; Standard =
   minimal bounce, functional. Choosing a scheme is a *product* decision, made once. 🔴
   (m3.material.io motion overview; MDC-Android theming docs)
8. **Reduced motion is a correctness requirement, not a setting.** Vestibular users are
   triggered by large/peripheral/parallax motion; Android exposes this via
   `ANIMATOR_DURATION_SCALE == 0` ("Remove animations"). `ValueAnimator` largely honours
   it, but code that *interpolates state* (progress values, counts) must snap to the true
   final value — a cancelled animation must never leave a false number on screen. 🔴

### 2.2 Flow (task flow + in-run experience)

1. **Glanceability is the live-run constraint.** Runner-study evidence (150 user emails over
   2 years, design-guidelines paper): **42%** complained the live screen showed too much to
   read at a glance; **39%** wanted stats *on demand* instead of fixed-interval interruption.
   Visual feedback while running competes with road-watching (multiple-resource model) and
   can degrade technique/safety. 🟡 (small-N field data, consistent with NN/g salience work)
2. **Three runner segments need different flow interrupt levels** (ustwo field research):
   competitive → critical cues only, in-run; new → frequent guidance until stride forms;
   leisure → *post-run feedback only*. Waykeep's default user (per PRODUCT.md/owner-operator)
   is leisure/health — so live interruption should be minimal, post-run is where feedback lives. 🟡
3. **Peak–end rule:** remembered experience ≈ peak intensity + ending, duration neglected.
   In UX terms: design the highest-emotion moment and every ending deliberately; fix
   negative peaks first (they're remembered as strongly as positive ones). 🔴
   (Kahneman & Frederickson; NN/g `peak-end-rule` with UI replication — Cockburn et al. 2015)
4. **Ease of use dominates tracker choice; social/gamification does not** (DCE, N=162:
   ease β=0.67, trusted developer β=1.38, social/gamification n.s.). Flow budget should be
   spent on *fewer taps to record* and *honest recovery*, not engagement furniture. 🔴
   (carried from 7 Nov report)
5. **Mastery > competition.** CHI 2025 (N=101): social comparison ↑ stress, ↓ intrinsic
   motivation. SDT: autonomy/competence/relatedness drive sustained use. Any flow that
   shames (broken streaks, red deficits) is evidence-negative for this product. 🔴

### 2.3 Vibe

1. **Colour-psychology claims ("blue = trust") are ⚪ weak** and must not drive palette
   decisions. Waykeep's palette is already decided on legibility/brand grounds
   (DESIGN.md) — vibe work below operates on *tone, motion, and copy register*, which have
   real evidence behind them, not hue folklore.
2. **Competitor vibes, teardown-style** (evidence = behaviour + positioning, not taste):
   Strava = orange/competitive/social-proof; Garmin = dense instrumental mastery (powerful,
   cluttered for casuals); Nike RC = bold coach (audio-first, one huge metric); Apple
   Fitness = calm closure (rings fill = quiet competence); Komoot = muted outdoor explorer.
   Waykeep's whitespace per §2.2 is *Apple-Fitness calm × Garmin honesty × Komoot privacy* —
   none of the four incumbents occupies "private, calm, precise" on a phone GPS recorder. 🟡
3. **Vibe is measurable without analytics:** 7-point semantic differentials
   (calm↔intense, honest↔gimmicky, private↔social, precise↔vague, supportive↔judging)
   after key flows, 5–8 users, outdoor + at-rest. If a change doesn't move the intended
   axis, it isn't vibe work, it's decoration. (Method: standard UX attitude scaling; no
   telemetry needed — consistent with the no-analytics promise.)

---

## 3. Animation audit — what exists today, exactly

| # | Motion | Where | Spec today | Verdict |
|---|---|---|---|---|
| A1 | Week lane fill + runner marker | `ui/insights/WeekLaneView.java:80-82` | 650 ms, `DecelerateInterpolator(1.6f)` hard-coded | 🔴 Longest animation × most frequent trigger (every Home appearance/setValues). Numbers beside it are static — lane disagrees with text for 650 ms. Cancel leaves `progress` mid-value (false state vs numbers). No reduced-motion snap. |
| A2 | GPS status dot pulse | `TrackRecordingActivity.java:618-625` | 1200 ms infinite reverse alpha 0.35→1, `AccelerateDecelerate` | 🟡 Pattern is the repo's best: explicitly guarded by `animationsDisabled()` (`:633`, `ANIMATOR_DURATION_SCALE==0` → alpha 1). Infinite peripheral motion is justified *only* as "still acquiring" — must stop the moment GPS state is known-good, and never pulse in peripheral view during steady recording. |
| A3 | Chart inspection fade | `chart/ChartView.java:1164` | 250 ms fade to 0 | ✅ In-window, purposeful (scrub affordance decay). Keep; tokenise duration. |
| A4 | Activity transitions (3) | `TrackRecordingActivity:209`, `TrackStoppedActivity:151`, `TrackRecordedActivity:369` | stock `android.R.anim.fade_in/out` | 🔴 System-default fades, inconsistent with Material emphasized curves; fade-everywhere destroys spatial comprehension (record→stopped→recorded relationship is invisible). The two route heroes (Home latest-route ⇄ Detail hero) are the same artwork concept with *no* shared-element motion — the single biggest missed comprehension moment in the app. |
| A5 | Home list updates | `TrackListActivity` DiffUtil (comment `:650`) | default item animator | 🟡 Fine behaviour, unthemed timing. Acceptable if explicitly kept; do not customise without reason. |
| A6 | GPS-ready / Bluetooth searching vector icons | `res/drawable/ic_gps_ready_animation.xml`, `ic_bluetooth_searching_*` | looped state icons | ✅ Functional state signalling — the correct category of animation. Keep. |
| A7 | Detail tabs (Stats/Splits/Chart/Map) | `track_recorded.xml` ViewPager | instant (DESIGN.md rule) | ✅ Correct per frequency evidence. Affirm — do not add tab entrance animation. |
| A8 | Splash icon | `styles_theme.xml:89` | animated launcher icon | ⚪ System moment, leave alone. |

**Absent (gaps):** pause⇆resume state change, FAB/record-state morph, save-processing
wait, map-style switch, marker bottom-sheet (Material default applies — fine), permission/
error recovery, first-track empty→populated transition, share-editor preview.

---

## 4. Flow audit — the journeys as they are

```
FIRST RUN   Introduction pager → (permissions) → Home (empty state) → Start
RECORD      Home Start (bottom bar) → [activity-type chooser] → TrackRecordingActivity
LIVE        status strip (pulse, ±GPS) → Stats tabs → pause/resume FAB → map tab
STOP/SAVE   Stop → fade → TrackStoppedActivity (name/type/desc form, mood+photo strip,
            Discard / Resume / Finish) → loading → fade → TrackRecordedActivity
REVIEW      Home hero/list → Detail (Stats/Splits/Chart/Map) → back
SHARE       Detail Share → chooser dialog (image/file/AI) → ShareTrackImageActivity
            (Portrait/Square/Story) → system share/save
ERRORS      scattered Toasts (Bluetooth, HR alert, lap, marker errors…) — transient,
            no recovery action attached
```

| Friction point | Evidence link | Severity |
|---|---|---|
| Stop→save greets the user with an **edit form**, not their achievement. The run's peak/end is paperwork. | Peak–end (§2.2.3): the end *is* the remembered run | 🔴 P0 |
| Save processing shows a plain loading layout (no moderate-speed motion, no end-accelerating progress) | JCR 2025 convex-wait (§2.1.5–6): we are leaving perceived-time on the table at the worst moment | 🟡 P1 |
| Live screen: multiple ranked readings + tabs while moving (mitigated by U10 ranking) | 42% too-much-at-a-glance; leisure segment wants post-run only (§2.2.1–2) | 🟡 P1 — verify on-device in sun, one-handed; do not add live animation |
| Error feedback via Toast: disappears, no action ("Bluetooth could not scan" tells you nothing to do) | Feedback purpose gate (§2.1.1): state must be comprehensible, cause→effect visible | 🟡 P1 |
| Home→Detail route artwork jumps (no shared element) | Comprehension purpose (§2.1.1): spatial metaphor missing where it matters most | 🟡 P1 |
| Share has 3 decision points before the artifact (chooser → format → action) | Hick/Ease-of-use (§2.2.4) — already improved by U11 labels; remaining cost is motion-less mode switching in the editor | 🟢 P2 |
| First-run pager exists; value-per-second unmeasured | DCE ease-of-use (§2.2.4) | 🟢 P2 — measure taps-to-first-record before touching |

**What is already right and must not regress:** instant tabs, no entrance choreography,
status-strip honesty (`±m · sats · elapsed`), ranking of live readings, U11 share labels,
48dp targets, offline-first (every flow works in airplane mode or says why not).

---

## 5. Vibe — operational definition

> **Waykeep vibe: a quiet instrument at dusk.** Calm like a compass, precise like a
> stopwatch, private like a trail notebook. It moves only when the data moves.

Three axes, each with a do/don't and a measurable check:

| Axis | Do | Don't | Semantic-differential check |
|---|---|---|---|
| **Calm competence** (SDT: competence without pressure) | One verdict up front, detail on tap; week lane fills quietly; finish = acknowledgement, not celebration spam | Confetti, coins, streak-flame guilt, "You missed your goal!" copy | calm↔intense, supportive↔judging |
| **Honest instrument** (anti-Strava-revolt) | Uncertainty visible (±m, sats); animations end at the *true* value, always; no count-up theatre on live numbers | Fake-precision roll-ups during recording; progress that lies mid-animation; hype adjectives | honest↔gimmicky, precise↔vague |
| **Private companion** (relatedness to self/route/memories, per Nov-7 evidence) | Mood/photo strip at save; route-first surfaces; share is per-activity, expires, opt-in | Social-proof furniture, leaderboards, coach persona shouting via TTS/visuals | private↔social |

Motion follows vibe directly: **Standard scheme** (functional, minimal bounce) everywhere,
**one Expressive moment** per run — the save-end route draw-in. Bounce is a Strava/Nike
register; Waykeep's register is the lane filling and settling, once, at the moment it matters.

---

## 6. The motion spec (proposed, for approval)

Single source: Material theme motion attrs (`?attr/motionEasing*Interpolator`,
`?attr/motionDuration*`) — already provided by Material 1.14 + `Material3Expressive`
theme. **No hard-coded interpolators, no new dependencies.** Springs are explicitly
*deferred*: Views physics support in 1.14 is component-only; revisit only if a gesture
(chart scrub, sheet) proves interruptibility-bound on device.

### 6.1 Token table (the whole system)

| Token | Duration | Easing | Use |
|---|---|---|---|
| `micro` | 100 ms | standard | Toggles, dot state, icon swaps, FAB pause⇆resume crossfade |
| `short` | 200 ms | standard accelerate (exit) / decelerate (enter) | Exits always; tab pill, chip state, list item change |
| `medium` | 250–300 ms | emphasized decelerate (enter) / accelerate (exit) | Sheets, dialogs (Material defaults — keep), panels, shared-element *small* moves |
| `long` | 400–500 ms | emphasized | **Only:** Home→Detail shared-element hero; end-of-run route draw-in (once per activity) |
| `ambient` | ≤650 ms | emphasized decelerate | **Only:** first-ever week-lane appearance. Repeat appearances: `short`. This caps A1's current always-650 behaviour. |

Rules: **R1** purpose gate (feedback/comprehension/state — else no motion) ·
**R2** frequent ⇒ shorter, eventually instant · **R3** enter > exit duration ·
**R4** interactive motion ≤500 ms (650 ambient exception must be justified in code comment) ·
**R5** interruptible: cancel + retarget, never restart-from-zero · **R6** reduced-motion ⇒
snap to final true state instantly (generalise the existing `animationsDisabled()` guard;
animated *values* like lane progress must land on truth, not freeze mid-way) ·
**R7** animate alpha/translation/scale only; custom-view invalidate is fine (lane/chart pattern) ·
**R8** live recording numbers never count/roll — tabular text updates in place.

### 6.2 Moment-by-moment map

**Amendments folded in (approved 2026-12-05, from §6.3):**
1. Stop→Save is **summary-first** (route settling into frame + quiet “saved on this device”);
   name/type/description/mood/photo become secondary below the summary — layout order only,
   no data or semantics change. *(Row “Stop→Save→Saved” below.)*
2. Existing hard-coded interpolators/durations are **tokenised** to Material 1.14 theme
   motion attrs (`MotionUtils.resolveThemeDuration/Interpolator`, fallbacks = token values).
   Week-lane sub-amendment: animation is **data-keyed** — it runs only when the sanitized
   (current, goal, average) triple actually changes; an unchanged `setValues` snaps instantly
   to the true progress and never replays. *(Rows “Week lane”, “Chart inspection”, “fades”.)*
3. **Shared-element** Home hero → Detail hero, `long` emphasized, instant under reduced motion.
   *(Row “Home hero → Detail hero”.)*
4. Actionable errors move from transient Toasts to **Snackbar-with-action / inline status**
   (existing GPS-strip pattern); pure confirmations (lap recorded) may stay Toast.
   *(Row “Toast errors”.)*

Code-truth correction folded in: the recording dot pulse signals *recording-live*, not
GPS-acquiring — it already stops on pause/stop/low-battery via the `nominal` gate and is the
repo’s reduced-motion reference (`animationsDisabled()`). Step 1 keeps that logic and only
names/tokens its period; it does **not** stop the pulse on good GPS.

| Moment | Today | Spec | Effort |
|---|---|---|---|
| Week lane (A1) | 650 ms every time | **Data-keyed:** unchanged triple ⇒ snap instant; first show `motionDurationLong1` (450 ms) emphasized-decelerate; later changes `motionDurationShort4` (200 ms); snap-to-target on cancel/reduced-motion | S |
| GPS dot (A2) | 1200 ms pulse, guarded | Keep `nominal` start/stop logic + reduced-motion guard (reference implementation); name the 1200 ms period as the ambient-loop exception (R4) | XS |
| Chart inspection (A3) | 250 ms | Keep; tokenise to `motionDurationMedium1` (250 ms) via `MotionUtils` | XS |
| Chart inspection (A3) | 250 ms | Keep; tokenise to `short+` | XS |
| Record⇄Detail⇄Stopped fades (A4) | stock fades ×3 | Material emphasized container/shared-axis via theme window transitions; drop `overridePendingTransition(android.R.anim…)` | S–M |
| Home hero → Detail hero | jump cut | Shared element (route image + distance text) `long` emphasized; fallback = instant under reduced motion | M |
| Pause⇄Resume | instant (assumed) | 100 ms standard crossfade of FAB icon+label; state text colour token only — no scale bounce | S |
| **Stop→Save→Saved (the peak)** | fade → form → loading spinner | **Summary-first end screen:** route draws in once (`long`, emphasized decelerate; custom Canvas path already exists via `RouteSampler` bitmap — animate a reveal mask, not data), distance/time settle, "Saved on this device" quiet confirmation; name/type/mood/photo below as secondary. Save wait uses moderate-speed lane fill that accelerates into completion. Reduced-motion: final artwork instantly, no draw-in | M–L |
| Map style switch | instant swap (tiles fade via osmdroid) | Keep instant; attribution text crossfade `micro` only. No tile theatre | XS |
| Marker bottom sheet / dialogs | Material defaults | Keep defaults (already tokenised). Touch nothing | — |
| Toast errors (BT/HR/lap) | transient Toasts | Critical/recoverable → Snackbar with action or inline status-strip message (existing GPS-strip pattern); lap-recorded confirmation may stay Toast (pure feedback) | S–M |
| Share editor format switch | instant | Preview crossfade `short`; route draw-in **only on first open per activity**, never on format toggle | S |
| Empty→first track | static swap | `medium` emphasized-decelerate entrance of first card, once (first-run only — frequency rule) | S |
| Live readings tick | in-place text (correct) | **No change. Explicit non-goal: no counting animation while recording** | — |

### 6.3 Flow changes that accompany motion (P0/P1 only)

> Approved 2026-12-05: items 1–4 below are the amendments folded into §6.2 above and are
> the governing spec; this list is retained as their rationale/detail.

1. **P0 — Reorder `TrackStoppedActivity`:** summary hero (route, distance, time, saved-state)
   above the edit form; Finish stays primary, Resume/Discard stay reachable but visually
   secondary. No data/semantics change — layout order + the draw-in above.
2. **P0 — Tokenise all hard-coded interpolators/durations** listed in §6.2 (WeekLane, pulse
   keeps its guard, fades removed). One reviewable diff, testable by screenshot matrix.
3. **P1 — Shared-element Home→Detail** with reduced-motion instant fallback.
4. **P1 — Toast triage:** keep pure-confirmation Toasts; convert actionable errors to
   Snackbar/inline with recovery action.
   *Shipped triage (Step 4):* converted Bluetooth sensor failures (scan/permission →
   activity-anchored Snackbar with Settings action that survives dialog dismiss;
   `bluetooth_disabled` keeps its Toast because that dialog stays open), SensorsSettings
   permission denial, share-image generation/save errors (Share + Monthly Recap ==
   persistent while the user stays in the editor; the pre-`finish()` error keeps its
   Toast), and marker-add failure in the marker list. Kept as Toasts: pure confirmations
   (lap recorded, resumed/paused hint, AI prompt copied/preparing, cache cleared, resets,
   theme restart, saved-to-gallery) and informational external-intent failures.
5. **P1 — On-device live-screen check** (sunlight, one hand, arm-band): confirm primary
   metric wins at a glance; adjust hierarchy only if it fails. No new live widgets.

Explicit non-goals: Lottie/Rive, Compose migration, spring-physics library, confetti/
gamification, palette or type changes, tab entrance animation, live count-up numbers,
any analytics/telemetry for vibe measurement.

---

## 7. Verification plan (no analytics, per product promise)

For each implemented item: `./gradlew :testIrreproducibleDebugUnitTest` +
`:assembleIrreproducibleDebug`, then device matrix — light/dark × font 1.0/1.3/2.0 ×
**animations ON and OFF** ("Remove animations" walkthrough of every flow in §4) —
screenshot pairs for hero flows (record→save peak, Home→Detail shared element).
Lane/chart changes additionally checked for mid-animation cancel (background/foreground
during the 200 ms window) landing on the true value.

Vibe/UX check (5–8 owner-operator users, outdoors + at rest): task = *record a 1 km loop,
stop, save, find splits, share image*. Capture: taps/time-to-record click, completion,
semantic differentials (§5) before/after. Ship criterion: no axis moves the wrong way;
peak moment rated supportive-or-better by all.

Jank sanity: profile week lane + chart scrub on the slowest available device at 60 Hz
and 120 Hz; any frame >2× budget in the new transitions = simplify the motion, not the frame.

---

## 8. Roadmap (if approved)

| Order | Item | Size | Why this order |
|---|---|---|---|
| 1 | Tokenise existing motions + week-lane fix (§6.2 rows 1–4) | S | Mechanical, low-risk, removes the only evidence-violating animation (always-650) |
| 2 | End-of-run peak: summary-first stopped screen + route reveal + save-wait motion | M–L | Highest evidence weight (peak–end); the remembered run |
| 3 | Shared-element Home→Detail | M | Comprehension win on the most-travelled path |
| 4 | Toast triage → Snackbar/inline recovery | S–M | Feedback-purpose repair |
| 5 | Semantic-differential + outdoor task check; tune or revert | S | Vibe stops being opinion |

Each step: separate commit (`motion:`/`flow:` scope), ≤ the diff needed, device-verified
per §7, no version bump until UI freeze (per existing plan convention).

---

## 9. Sources

Material Design 3 — easing & duration tokens, motion physics overview, MDC-Android motion
theming (m3.material.io; material-components-android docs/theming/Motion.md) · NN/g —
*The Role of Animation and Motion in UX*, *Executing UX Animations: Duration…*,
*Animation for Attention and Comprehension*, *Response Time Limits*, *The Peak–End Rule* ·
*Optimizing Animation Speed: Convex Effects on Perceived Waiting Time…*, J. Consumer
Research (2025), 6 experiments · Runner interaction studies — design-guidelines paper
(42%/39% field complaints, N≈150 emails/2 yrs), ustwo *Designing for Movement* (3 runner
segments), *Running: A Flexible Situated Study* (ACM), real-time feedback review
(Taylor & Francis, 2019) · Android reduced-motion practice (Settings.Global
`ANIMATOR_DURATION_SCALE`; Eevis Panula, *Android, Animations and Reduced Motion*) ·
Kahneman & Frederickson peak–end (1993); Cockburn et al. (2015) UI replication ·
Carried evidence from 7 Nov 2026 report (CHI 2025 N=101; SDT reviews; DCE N=162) ·
Codebase audit 2026-12-05: `WeekLaneView.java`, `TrackRecordingActivity.java`,
`TrackStoppedActivity.java`, `TrackRecordedActivity.java`, `chart/ChartView.java`,
`styles_theme.xml`, layout inventory (this branch, post-U1–U12).

*Honesty note:* §2.3 vibe competitor claims are 🟡 teardown-grade, not experimental;
colour-psychology claims are ⚪ and were deliberately not used. Where evidence was
rate-limited or small-N, it is labelled and no P0 rests solely on it — P0s rest on
NN/g + Material + peak–end, the strongest ground available.

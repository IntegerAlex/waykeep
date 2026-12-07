# Modern UX Strategy + UI Changes — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make Waykeep *perceptibly* more modern in normal use — hierarchy, shape, and type at the Start and Finish hero moments — without breaking calm/honest vibe, reduced-motion correctness, or the Java/Views architecture.

**Architecture:** Standard/instant motion stays for everything frequent. Exactly two Expressive hero moments per run get visible feedback: Start press (scale + existing haptic) and Finish settle (strengthened route settle + success haptic). The live recording screen gets **no new motion** — only a hierarchy audit, because its 56sp→24sp primary/secondary split already exists. Shape containment (16dp corners + outline clip) and house type styles (Barlow tabular) carry most of the “modern” perception, per the CHI ’26 M3 Expressive study.

**Tech Stack:** Java 17, Android Views + ViewBinding, Material 1.14.0 (`Theme.Material3Expressive.*`), `MotionUtils` theme tokens, JUnit 4 unit tests, Gradle flavor `irreproducible`.

**Spec:** `docs/design/2026-12-05-animation-flow-vibe-research.md` (approved, amended by this plan §Strategy) + evidence pack summarized in §Sources. Baseline checks: `docs/design/2026-12-05-step5-vibe-check.md`.

## Strategy (the decision this plan implements)

| Screen / moment | Change | Why (evidence) |
|---|---|---|
| Home → Start press | Emphasized label style; press scale 0.96 spring/tween ≤150ms starting ≤100ms after touch-down; existing `UiHaptics.START` kept | CHI’26: key element found/tapped faster when it stands out; NN/g: feedback ≤100ms feels direct |
| Live recording | **No new motion.** Audit only: `HeroValue` 56sp primary vs `RegisterValue` 24sp already via `GenericStatisticsViewHolder`/`SensorStatisticsViewHolder`/`ClockViewHolder` | Glanceability research: one hero number, tabular, minimal interruption while moving |
| Stop → Saved | Route settle strengthened: existing alpha+12dp rise + scale 1.04→1.0, same Long1 450ms; stats switch to house Barlow tabular style (44sp); success haptic once on save | Peak–end (combined manipulation only, Cockburn CHI’15): this screen is both peak *and* end |
| Home hero → Detail | Keep shared element; match 16dp corner radius + outline clip at both ends so the morph reads as one container | M3 containment/shape tactic; comprehension via spatial metaphor |
| Everything frequent | Unchanged: instant tabs, data-keyed lane, no entrance choreography, no live count-ups | NN/g frequency rule; Liquid Glass critique |

Explicit non-goals: Compose migration, new dependencies, palette/typeface-family changes, confetti/gamification, tab bounce, spring-everything, analytics.

## Global Constraints

- Native Java/Views, `viewBinding = true` — never `findViewById` (`AGENTS.md` §2).
- Material `1.14.0` pinned (`build.gradle:157`); **no new dependencies** — Task 1 audit gates any `androidx.dynamicanimation` use.
- Always flavor-prefix builds: `:testIrreproducibleDebugUnitTest`, `:assembleIrreproducibleDebug`.
- UI observes service via LiveData only; no SQLite on main thread; no service calls from draw/bind (guardrails §4).
- Reduced motion = correctness: animator scale 0 ⇒ snap to true final state (scale 1, alpha 1, translation 0), never frozen mid-value.
- Interactive motion ≤500ms; frequent motion short/instant; enter > exit duration.
- Typefaces stay: Inter (UI), Barlow Condensed Bold (display numbers), JetBrains Mono (small data). Tabular figures wherever numbers tick.
- Per `AGENTS.md` §1: Codeberg tracker was searched 2026-12-05 for animation/motion (no upstream issue); Task 1 re-runs that search and records the result in the baseline doc.
- Commit format `<scope>: <what>` with symptom/root cause, tracker reference, verification command in body. One commit per task.

## Review Focus

1. **Font scale 2.0 on Stopped screen:** `StoppedValue` 44sp in the packed ConstraintLayout chain must wrap, never clip or overlap units — user expects both numbers fully readable.
2. **Spring classpath / FAB conflict:** if DynamicAnimation is not already on the classpath, or scale fights ExtendedFAB’s own extend/show animation, press feedback must fall back cleanly — user expects one smooth press, never double-scaling or a stuck 0.96 scale.
3. **Corner clip + shared element:** `clipToOutline` on API 26+ must not clip the route bitmap unexpectedly or flicker during Home→Detail morph — user expects one morphing container.
4. **Haptic SAVED firing on failure:** success haptic must fire only after the track is actually stored; a failed save must never buzz “success” — and OFF haptic mode must silence it.
5. **Start press while GPS-gated:** press feedback on a disabled/gated Start must not imply recording began; visual state must stay explained by the existing content description/gating.

---

### Task 1: Audit + baseline (no product code)

**Files:**
- Create: `docs/design/2026-12-07-modern-ux-baseline.md`
- Read-only: `build.gradle`, Material 1.14 AAR resources, `src/main/res/values/type.xml`

**Interfaces:**
- Produces: (a) exact emphasized text-appearance parent names available in Material 1.14.0 Views, (b) yes/no: `androidx.dynamicanimation` on `irreproducibleDebugRuntimeClasspath`, (c) baseline screenshot set + current-state facts (square hero corners, Headline2/3 on stopped screen, 16sp FAB label).

- [ ] **Step 1: Re-run tracker search + dependency/resource audit**
  ```bash
  curl -s 'https://codeberg.org/api/v1/repos/OpenTracksApp/OpenTracks/issues?state=all&q=motion&limit=20'
  ./gradlew :dependencies --configuration irreproducibleDebugRuntimeClasspath --console=plain -q | grep -i dynamicanimation
  ```
  Expected: tracker result recorded verbatim; classpath line present or “absent” recorded (decides Task 4 mechanism).
- [ ] **Step 2: Extract emphasized style names from the 1.14.0 AAR** and list the exact `TextAppearance.Material3.*Emphasized*` parents usable from Views themes. Expected: concrete style parent names written into the baseline doc — Tasks 3–4 must not guess these.
- [ ] **Step 3: Capture baseline screenshots** — Home, Live (primary metric), Stopped, Detail hero × light/dark × font 1.0/1.3, animations on. Expected: files referenced from baseline doc; current square corners + Headline styles visible.
- [ ] **Step 4: Record baseline ratings** in the baseline doc using the Step-5 protocol axes *plus* CHI’26 axes (Appealing, Clean, Fun, Modern, Easiness), explicitly labelled agent/self ratings, not user evidence.
- [ ] **Step 5: Commit** `docs: modern-ux baseline audit and decision record`

### Task 2: Shape / containment pass (16dp hero corners)

**Files:**
- Modify: `src/main/res/drawable/bg_route_tile.xml` (add `<corners android:radius="16dp" />`)
- Modify: `src/main/res/layout/track_list.xml` (`latest_route_hero`), `src/main/res/layout/track_recorded.xml` (`track_detail_hero`), `src/main/res/layout/track_stopped.xml` (hero container)
- Test: existing `TrackListRouteHeroTransitionTest` must stay green

**Interfaces:**
- Consumes: Task 1 baseline screenshots.
- Produces: all three route heroes share 16dp radius + `android:clipToOutline="true"` (minSdk 26, safe) so bitmap children clip to the rounded container; shared-element morph endpoints match.

- [ ] **Step 1: Screenshot the current heroes** (from Task 1 baseline) and confirm square corners — this is the failing state.
- [ ] **Step 2: Apply radius + clip** to the drawable and the three hero containers only. No other layout changes.
- [ ] **Step 3: Verify**
  ```bash
  ./gradlew :testIrreproducibleDebugUnitTest :assembleIrreproducibleDebug
  ```
  Expected: BUILD SUCCESSFUL, tests pass. Device: screenshots light/dark — rounded route tile, no bitmap corner bleed, morph Home→Detail clean mid-transition.
- [ ] **Step 4: Commit** `ui: round route heroes to 16dp with outline clip (modern containment)`

### Task 3: Typography hierarchy pass (Start label + stopped numbers)

**Files:**
- Modify: `src/main/res/values/type.xml` (add `TextAppearance.OpenTracks.StartLabel`, `TextAppearance.OpenTracks.StoppedValue`)
- Modify: `src/main/res/layout/track_list.xml` (`track_list_fab_action`: drop `android:textSize="16sp"`, apply StartLabel), `src/main/res/layout/track_stopped.xml` (`time`, `distance`, `speed` → StoppedValue)
- Test: screenshot matrix (Step 5 of Task 6); no new unit test — layout attrs are verified visually per repo precedent

**Interfaces:**
- Consumes: Task 1 verified emphasized parent names.
- Produces: `StartLabel` = Task-1 emphasized Material3 parent with `fontFamily=@font/inter` override (house face retained), bold; `StoppedValue` = parent `TextAppearance.Material3.DisplaySmall`, Barlow Condensed Bold, `textSize 44sp`, `tnum`, `letterSpacing -0.01`, `maxLines 2`, `includeFontPadding false`. Units keep `PrimaryUnit` unchanged.
- Evidence constraint (deep dive D3): emphasis comes from **weight + colour + size together** (MobileHCI ’21 found no size bias in mobile saliency; IDJ ’25 found heaviest weight easiest to identify) — do not rely on sp alone.

- [ ] **Step 1: Capture current stopped screen at font 2.0** (baseline failure evidence: Material headline face, not house tabular).
- [ ] **Step 2: Add the two styles and swap the four views.** Live screen: no change (audit already shows HeroValue/RegisterValue applied in the three viewholders — record this in baseline doc).
- [ ] **Step 3: Verify** — unit tests + assemble; device screenshots at font 1.0/1.3/2.0: Start label emphasized but Inter; stopped time/distance/speed in Barlow tabular, units aligned, nothing clipped (Review Focus #1).
- [ ] **Step 4: Commit** `ui: house display type for stopped summary, emphasized Start label`

### Task 4: Start hero press feedback (hero moment #1)

**Files:**
- Modify: `src/main/java/com/waykeep/app/TrackListActivity.java` (touch-down/up scale on `trackListFabAction`; existing `UiHaptics.perform(..., START)` calls at lines 320/349 stay)
- Test: create `src/test/java/com/waykeep/app/TrackListStartHeroTest.java`

**Interfaces:**
- Consumes: Task 1 classpath verdict.
- Evidence constraint (deep dive D1, Kaaresoja et al. 2014): tactile feedback latency must stay under ~50 ms and perceived quality drops sharply at 70–100 ms, so the press feedback **starts on ACTION_DOWN** (not on click/up) and is visible within one frame.
- Produces: pure gates `static float startPressScale(boolean pressed)` → `0.96f`/`1f`; `static long startPressDurationMs(boolean animationsDisabled)` → `0`/`150` (token `motionDurationShort3`, fallback 150). Mechanism: `SpringAnimation` scale via `MotionUtils.resolveThemeSpringForce(context, R.attr.motionSpringFastSpatial)` if Task 1 = present; else `ValueAnimator` 150ms with the same scale values. Cancel + reset to 1.0 on ACTION_UP/CANCEL/detach; touch listener returns `false` (click handling untouched); gated/disabled Start still shows its explained state (Review Focus #5).

- [ ] **Step 1: Write the failing test**
  ```java
  @Test public void pressScalesDownAndSnapsWhenDisabled() {
      assertEquals(0.96f, TrackListActivity.startPressScale(true), 0.001f);
      assertEquals(1f, TrackListActivity.startPressScale(false), 0.001f);
      assertEquals(150L, TrackListActivity.startPressDurationMs(false));
      assertEquals(0L, TrackListActivity.startPressDurationMs(true));
  }
  ```
- [ ] **Step 2: Run it, verify FAIL** (`:testIrreproducibleDebugUnitTest --tests "*TrackListStartHeroTest*"` — compile error, methods missing).
- [ ] **Step 3: Implement** the two gates + touch feedback using the Task 1 mechanism. If Task 1 says DynamicAnimation absent, use the ValueAnimator fallback — do **not** add a dependency.
- [ ] **Step 4: Run tests, verify PASS** (full suite).
- [ ] **Step 5: Device check** — press Start repeatedly incl. GPS-gated state: instant scale response, no stuck scale after cancelled touches, reduced-motion (animator scale 0) → no scale change, recording still starts on tap.
- [ ] **Step 6: Commit** `motion: start press hero feedback with reduced-motion snap`

### Task 5: Finish peak strengthen (hero moment #2)

**Files:**
- Modify: `src/main/java/com/waykeep/app/TrackStoppedActivity.java` (`settleHeroIntoFrame`, lines ~167–193; add scale), finish/save success path (add haptic call)
- Modify: `src/main/java/com/waykeep/app/ui/util/UiHaptics.java` (add `Action.SAVED`)
- Test: modify `src/test/java/com/waykeep/app/TrackStoppedActivityTest.java`; create `src/test/java/com/waykeep/app/ui/util/UiHapticsTest.java`

**Interfaces:**
- Produces: `static float heroSettleStartScale(boolean animationsDisabled)` → `1.04f`/`1f`; settle animates alpha 0→1, translationY 12dp→0, scaleX/Y 1.04→1 over existing `motionDurationLong1` emphasized-decelerate. `UiHaptics.Action.SAVED` maps via existing `semanticFeedback` to `HapticFeedbackConstants.CONFIRM` (API 30+; existing fallback covers older), called **once, only after successful store** in the finish path, respecting existing OFF/DISTINCT mode logic (Review Focus #4).

- [ ] **Step 1: Write failing tests** — scale gate in `TrackStoppedActivityTest`; `UiHapticsTest` asserts `SAVED` maps to CONFIRM on API 30+ fake and method exists.
- [ ] **Step 2: Run, verify FAIL.**
- [ ] **Step 3: Implement** scale in the existing `.animate()` chain (`.scaleX(1f).scaleY(1f)` from preset 1.04, same duration/interpolator — no second animation); reduced-motion branch presets scale 1. Add `SAVED` enum case + call site after successful persistence only.
- [ ] **Step 4: Run full suite + assemble, verify PASS.**
- [ ] **Step 5: Device check** — stop a short recording: hero settles once with slight overshoot feel, numbers true immediately; failed-save path (force error) gives no success haptic; haptic OFF mode stays silent; reduced-motion → final frame instant, scale 1.
- [ ] **Step 6: Commit** `motion: strengthen finish settle and add saved haptic`

### Task 6: Verification matrix + vibe check v2 (ship / tune / revert call)

**Files:**
- Modify: `docs/design/2026-12-05-step5-vibe-check.md` (append v2 results), `DESIGN.md` §Motion/§Shape (record final tokens and 16dp clip rule)

**Interfaces:**
- Consumes: Tasks 2–5 on device; **UI-perception protocol** `docs/design/2026-12-07-ui-perception-research-protocol.md` (methods M1–M7, pass criteria §6).
- Produces: go/no-go recorded against criteria below. No code change in this task except docs.

- [ ] **Step 1: Full automated verification**
  ```bash
  ./gradlew :testIrreproducibleDebugUnitTest :assembleIrreproducibleDebug
  ```
  Expected: BUILD SUCCESSFUL, 0 failures.
- [ ] **Step 2: Screenshot matrix** — Home/Live/Stopped/Detail-morph × light/dark × font 1.0/1.3/2.0 × animations on/off. Expected: Review Focus #1/#3 clear; reduced-motion final states correct everywhere.
- [ ] **Step 3: Outdoor glance check** — sunlight, one-handed, arm-band: primary metric wins at arm’s length; Start/Finish findable in one glance (timed like CHI’26 fixation proxy). Record times vs Task 1 baseline.
- [ ] **Step 4: Run the user-based perception study** per `2026-12-07-ui-perception-research-protocol.md` §5 with 8–12 participants across leisure/health/competitive segments: M1 50 ms + 500 ms appeal/Modern ratings on baseline vs new screens; M2 first-click prompts (Start, primary metric, Finish, open last activity); M3 moderated task test T1–T4 with concurrent think-aloud + retrospective debrief; M4 SEQ, SUS/UMUX-Lite, UEQ-style and the Step-5 semantic differentials (Calm/Honest/Private/Precise/Supportive) plus Modern/Easiness; M6 7-day diary and repeat ratings. Optional M5 eye tracking only if a lab is available. Expect subtle effects: the microinteraction A/B literature finds UEQ moves where SUS may not.
- [ ] **Step 5: Analyze against the pre-registered §6 pass criteria** and write the results into `2026-12-05-step5-vibe-check.md`: Modern improves ≥0.5; 50 ms appeal not worse; first-click Start ≥90%; T1–T3 ≥90% unassisted; SUS not worse by >~5; Calm/Honest/Supportive medians stay ≤3 and no axis worsens ≥1; zero dizziness reports; 7-day Modern declines ≤0.5. Fail on Modern → tune type/shape/containment, not motion. Fail on Calm/jitter → revert Task 4/5 overshoot commits only. Fail on task success → fix hierarchy first. No p-hacking on n<12 descriptive data.
- [ ] **Step 6: Commit** `docs: modern-ux verification matrix and perception study v2 results`

---

## Sources (evidence tiers)

Full annotated deep dive with designs, samples, limits and per-claim impact:
**`docs/design/2026-12-07-modern-ux-evidence-deep-dive.md`** (24+ primary/vendor sources, tiers 🔴/🟡/⚪).

Core anchors: 🔴 Bentley et al., CHI ’26 (doi:10.1145/3772318.3790373) · 🔴 Ding & Kyung, JCR 2025 (doi:10.1093/jcr/ucaf037) · 🔴 Kahneman et al. 1993 (doi:10.1111/j.1467-9280.1993.tb00589.x) · 🔴 Kaaresoja et al., ACM TAP 2014 touch-feedback latency (doi:10.1145/2611387) · 🟡 Cockburn et al., CHI ’15 (doi:10.1145/2702123.2702139) · 🟡 Huhtala et al., CHI ’10 transition timing (doi:10.1145/1753326.1753527) · 🟡 Merz et al., MobileHCI ’17 (doi:10.1145/3098279.3098566) · 🟡 MobileHCI ’21 saliency (doi:10.1145/3379503.3403557) · 🟡 curvature meta-analysis g=.39 · 🟡 NN/g animation/response-time guides · 🟡 runner situated studies (ACM ’16) + UbiComp ’16 glanceability · 🟡 Google M3 Expressive vendor research · ⚪ NN/g Liquid Glass critique · Official: m3.material.io motion/tactics guides, MDC-Android Motion docs, “Material Android is Compose-first” (2026-05-19).


---

# Task 7 (for the Modern UX plan): Start Without a Hidden GPS Prerequisite

> **For agentic workers:** Append this task to `docs/design/2026-12-07-modern-ux-strategy-plan.md` when the user leaves Plan mode. Steps use checkbox (`- [ ]`) syntax.
> **Parent plan:** `docs/design/2026-12-07-modern-ux-strategy-plan.md` · **Evidence:** `docs/design/2026-12-07-modern-ux-evidence-deep-dive.md`, `docs/design/2026-12-07-ui-perception-research-protocol.md`

**Problem (root cause):** The app opens with the GPS sensor off. The Start FAB is gated on GPS (`StartButtonPolicy`: `GPS_OFF` / `WAITING_FOR_GPS`), and tapping it in those states only shows a Toast (`TrackListActivity:339-346`). The most common real path is open app → tap Start → nothing happens. The GPS toggle also mixes three concepts (system location, app permission, sensor session), and the first-run tour describes the *permission* while pointing at the *toggle* (`tour_gps_body`, `strings.xml:1055`).

**Decision (agreed 2026-12-07):** auto-acquire GPS when Home is visible and idle; one tap on Start always does something visible; if the fix is not ready, arm a pending start that auto-starts after a **3-2-1 countdown** once a usable fix arrives. Recording still never begins on an unsettled fix (cold-start corruption guard, `services/StartButtonPolicy.java:8-10`).

---

### Task 7: Start without a hidden GPS prerequisite (auto-acquire + wait + 3-2-1)

**Files:**
- Create: `src/main/java/com/waykeep/app/services/StartRequestPolicy.java`
- Modify: `src/main/java/com/waykeep/app/TrackListActivity.java`
  - `:277-298` GPS button click
  - `:317-352` Start FAB click
  - `:1041-1123` GPS status / acquisition progress handling
  - bind/resume path (`:226-234`, `:580`) for auto-acquire
  - `:452` tour step construction
- Modify: `src/main/res/values/strings.xml` (`:553-554`, `:1054-1057`, plus new strings below)
- Test: `src/test/java/com/waykeep/app/services/StartRequestPolicyTest.java`

**Interfaces:**
- Consumes: `GpsStatusValue.hasGoodSignal()`, `StartButtonPolicy.forState(...)`, existing `startSensorsOrRecording(...)`, `startRecordingWithBackgroundDisclosure()`, `UiHaptics.Action.START/TAP`.
- Produces:
  - `StartRequestPolicy.Phase { IDLE, WAITING_FOR_FIX, COUNTDOWN }`
  - `StartRequestPolicy.Decision { START_NOW, WAIT, CANCEL, OPEN_LOCATION_SETTINGS }`
  - `static Decision onStartTap(Phase phase, boolean gpsReady, boolean locationEnabled, boolean gpsStarted)`
  - `static Phase onFixChanged(Phase phase, boolean hasFix)`
  - `static int countdownSeconds()` → `3`

**Behaviour (exact):**

| Situation | Tap Start | Result |
|---|---|---|
| Ready | 1 tap | `START_NOW` → existing start path |
| Acquiring, no fix | 1 tap | `WAIT` → FAB “Waiting for GPS…”; when fix arrives → COUNTDOWN |
| GPS off, permission granted, location on | 1 tap | Start sensors, then `WAIT` |
| System location off | 1 tap | `OPEN_LOCATION_SETTINGS` → Snackbar with action (Step 4 pattern) |
| Waiting / countdown | tap | `CANCEL` → back to IDLE, no recording |
| Fix lost during countdown | — | back to `WAITING_FOR_FIX` |
| Activity stops during countdown | — | cancel |

Countdown: one number per second, `3 → 2 → 1`, then call the existing start path. Haptics: one `TAP` when countdown begins, `START` when recording begins; no per-number buzz. Content description during countdown: “Starting in %d seconds. Tap to cancel.” Reduced motion does not skip the countdown (it is state, not animation).

Auto-acquire: on Home resume/bind, if not recording, system location on, permission granted, and the user has not explicitly stopped GPS in this activity instance, call `startSensorsOrRecording((service, connection) -> service.tryStartSensors())`. Set a `gpsStoppedByUserThisSession` flag when the GPS chip is tapped to stop; reset it per activity instance. Do not auto-acquire when the permission is missing (the existing Start permission flow owns that).

GPS chip: keep it as a battery control/status, but label state honestly: “Locating…”, “Ready”, “GPS off”, “Location off” (tap opens settings only when system location is off). Fix the tour: GPS step explains the chip; a separate step (or none) covers the “Allow all the time” permission, which is requested by the system dialog.

- [ ] **Step 1: Write the failing tests**

```java
@Test public void tapWhenReadyStartsImmediately() {
    assertEquals(Decision.START_NOW, StartRequestPolicy.onStartTap(IDLE, true, true, true));
}
@Test public void tapWhileAcquiringArmsWaiting() {
    assertEquals(Decision.WAIT, StartRequestPolicy.onStartTap(IDLE, false, true, true));
}
@Test public void tapWhenGpsOffStartsAcquisition() {
    assertEquals(Decision.WAIT, StartRequestPolicy.onStartTap(IDLE, false, true, false));
}
@Test public void tapWhenLocationOffOpensSettings() {
    assertEquals(Decision.OPEN_LOCATION_SETTINGS, StartRequestPolicy.onStartTap(IDLE, false, false, false));
}
@Test public void tapWhileWaitingOrCountingCancels() {
    assertEquals(Decision.CANCEL, StartRequestPolicy.onStartTap(WAITING_FOR_FIX, false, true, true));
    assertEquals(Decision.CANCEL, StartRequestPolicy.onStartTap(COUNTDOWN, true, true, true));
}
@Test public void fixStartsCountdownAndLossAbortsIt() {
    assertEquals(COUNTDOWN, StartRequestPolicy.onFixChanged(WAITING_FOR_FIX, true));
    assertEquals(WAITING_FOR_FIX, StartRequestPolicy.onFixChanged(COUNTDOWN, false));
    assertEquals(IDLE, StartRequestPolicy.onFixChanged(IDLE, true));
}
@Test public void countdownIsThreeSeconds() {
    assertEquals(3, StartRequestPolicy.countdownSeconds());
}
```

- [ ] **Step 2: Run to verify FAIL**

Run: `./gradlew :testIrreproducibleDebugUnitTest --tests "*StartRequestPolicyTest*"`
Expected: compile error, `StartRequestPolicy` missing.

- [ ] **Step 3: Implement `StartRequestPolicy`** as pure state transitions (no Android imports) per the Interfaces block.

- [ ] **Step 4: Run to verify PASS**

Run: `./gradlew :testIrreproducibleDebugUnitTest`
Expected: full suite passes.

- [ ] **Step 5: Wire into `TrackListActivity`**
  - FAB click: replace the two Toast branches with the policy. `OPEN_LOCATION_SETTINGS` → `Snackbar.make(view, R.string.start_gps_off, LENGTH_LONG).setAction(R.string.menu_settings, v -> startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))).show()`.
  - `WAIT` when sensors are off → start sensors (same call as the GPS chip), then show waiting label.
  - Countdown via `CountDownTimer` (3 × 1000 ms) or a `Handler`; update FAB text/content description each tick; cancel in `onStop`, on tap, and on fix loss.
  - Auto-acquire in the bind/resume path with the `gpsStoppedByUserThisSession` flag.
  - Strings: `start_waiting_label` “Waiting for GPS…”, `start_countdown` “%d”, `start_countdown_description` “Starting in %1$d seconds. Tap to cancel.”, `gps_chip_locating` “Locating…”, `gps_chip_ready` “Ready”, `gps_chip_off` “GPS off”, `gps_chip_location_off` “Location off”.
  - Tour copy: `tour_gps_body` → “This turns GPS on or off and shows the signal. Waykeep starts it for you when you open the app.”

- [ ] **Step 6: Device verification**
  - Open app with GPS off → chip acquires by itself; tap Start immediately → waiting → 3-2-1 → recording starts; tap during countdown → cancels.
  - Turn system location off → tap Start → Snackbar with Open settings.
  - Walk into a weak-signal spot during countdown → countdown aborts to waiting.
  - Screen-off recording still works; font scale 2.0 keeps the FAB label readable; reduced motion still counts down; no double-start.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/waykeep/app/services/StartRequestPolicy.java \
        src/main/java/com/waykeep/app/TrackListActivity.java \
        src/main/res/values/strings.xml \
        src/test/java/com/waykeep/app/services/StartRequestPolicyTest.java
git commit -m "flow: start without hidden GPS prerequisite (auto-acquire, wait, 3-2-1)"
```

**Review Focus:**
1. Tapping Start twice quickly must never start two recordings or leave a stale countdown.
2. Fix lost mid-countdown must abort, never record on an unsettled fix (the corruption guard).
3. Countdown must cancel on backgrounding and on tap; no recording after cancel.
4. Auto-acquire must not run while recording, without permission, or after the user stopped GPS this session.
5. The permission flow and the GPS sensor toggle must stay separate concepts in copy and code.

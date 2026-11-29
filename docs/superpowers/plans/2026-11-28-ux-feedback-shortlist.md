# UX Feedback Shortlist Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Apply the six socially-validated UX changes: distinguishable/optional haptics, accidental-pause protection, Story-first privacy-safe sharing with a weekly card, protected seven-day widgets, a calm GPS-confidence line, and optional-by-default additions.

**Architecture:** Keep Java 17 / ViewBinding / Material 3, local-only storage and LiveData observation. Put decisions in pure JVM helpers so they can be unit-tested; keep Android resources and rendering off the main thread. Reuse `UiHaptics`, `InsightSummary`, `TrackShareImageGenerator` and `DiagnosticsStore` instead of adding dependencies.

**Tech Stack:** Java 17, Android Views/XML, Material 3, JUnit, `adb` device verification.

**Spec:** `docs/research/Waykeep_Product_and_Brand_Review.md` plus the Reddit/X/Instagram evidence summarized in the session brief (six-point shortlist).

## Global Constraints

- Native Java only; `minSdk 26`; no Kotlin, no new dependency, no map SDK.
- Always use flavor-prefixed Gradle tasks (`:assembleIrreproducibleDebug`).
- Never query SQLite or render a bitmap on the main thread; UI reads LiveData.
- Keep rolling seven-day semantics identical in Home and widget; do not reintroduce a calendar-week total.
- No account, cloud, telemetry, social graph, AI/content generation or auto-generated "wrapped" video.
- New behavior is discoverable and optional; do not force visual changes onto existing screens.
- Commit body must include symptom/root cause, tracker reference ("not found in tracker" if applicable) and verification command.

## Review Focus

- Vibration patterns must be distinguishable by touch; identical patterns are the reported Stryd failure.
- System touch-feedback-off must silence all recording haptics (accessibility/deaf use).
- Manual pause must survive a pocket/fingerprint-sensor tap; resume must stay one-tap.
- Share card must keep 9:16 default, omit heart rate, and not leak exact streets in the default share.
- Seven-day widget and Home must never disagree; 2x font must not clip.
- GPS-confidence copy must be calm and factual, never an alarm or a claim of guaranteed accuracy.

---

### Task 1: Distinct, optional recording haptics

**Files:** Create `src/main/java/com/waykeep/app/ui/util/HapticPattern.java`, `src/test/java/com/waykeep/app/ui/util/HapticPatternTest.java`. Modify `UiHaptics.java`, `PreferencesUtils.java`, `settings_recording.xml`, `strings.xml`, `values/arrays.xml`.

**Interfaces:** Produces `HapticPattern.forAction(UiHaptics.Action)` → `long[]`, `PreferencesUtils.getHapticMode()` → enum `OFF|SUBTLE|DISTINCT`.

- [ ] Write `HapticPatternTest` asserting START/PAUSE/STOP patterns are pairwise different, non-empty, and STOP is not a single one-shot.
- [ ] Run focused test; observe RED.
- [ ] Implement pure `HapticPattern`; wire `UiHaptics.perform` to use a `Vibrator` waveform for DISTINCT (gated by system haptic setting) and keep platform semantics for SUBTLE and TAP.
- [ ] Add `ListPreference` haptic mode default DISTINCT with OFF/SUBTLE/DISTINCT values.
- [ ] Run focused + full unit suite; build APK; install and exercise Start/Pause/Stop on device.

### Task 2: Accidental-pause protection

**Files:** Create `PauseGuard.java`, `PauseGuardTest.java`. Modify `TrackRecordingActivity.java`, `PreferencesUtils.java`, `settings_recording.xml`, `strings.xml`.

**Interfaces:** Produces `PauseGuard.requiresConfirmation(boolean paused, boolean enabled)` → boolean; `PreferencesUtils.shouldConfirmPause()`.

- [ ] Write `PauseGuardTest`: confirm only when not paused and enabled; never confirm resume or when disabled.
- [ ] Run focused test; observe RED.
- [ ] Implement `PauseGuard`; add opt-out SwitchPreference default on; show a Pause/Cancel dialog only on the pause path and call the existing `pauseCurrentTrack()` on confirm.
- [ ] Run unit suite; build/install; on device tap Pause and verify dialog + cancel + confirm paths.

### Task 3: Story-first, privacy-safe share and weekly card

**Files:** Modify `ShareTrackImageActivity.java`, `TrackShareImageGenerator.java`, `ShareStatsPolicy.java` (new + test), `TrackListActivity.java`, `menu/track_list.xml`, `strings.xml`.

**Interfaces:** Produces `ShareTrackImageActivity.defaultAspect()` → `STORY_9_16`; `ShareStatsPolicy.includeHeartRate()` → false.

- [ ] Write tests: default aspect is 9:16; heart rate excluded from share stats; existing aspect heights unchanged (regression).
- [ ] Run focused tests; observe RED.
- [ ] Implement: default aspect Story; drop HR from `buildStats`; add a Home "Share weekly summary" action that reuses `renderStats` with `InsightSummary` values (no map, no HR, no account).
- [ ] Run unit suite; build/install; verify share preview, transparent sticker and weekly card on device.

### Task 4: Protect seven-day widget and Home

**Files:** Create `WidgetLayoutPolicy.java` + test, `InsightSummaryProtectionTest.java`. Modify `GoalWidgetProvider.java`, create `widget_goal_compact.xml`.

**Interfaces:** Produces `WidgetLayoutPolicy.usesCompact(float fontScale)`.

- [ ] Write tests: compact at ≥1.5 font scale; `goalProgressDistance()` is the seven-day distance; goal percent clamped 0..100.
- [ ] Run focused tests; observe RED.
- [ ] Implement compact widget layout selection; keep all promised meaning in compact form (period, total, streak).
- [ ] Run unit suite; build/install; verify widget at 1.0 and 2.0 font scale on device.

### Task 5: Calm GPS-confidence line

**Files:** Create `GpsConfidence.java` + test. Modify `DiagnosticsStore.java` (session lookup by track), a recorded-stats layout and `TrackRecordedActivity.java` (or stats fragment).

**Interfaces:** Produces `GpsConfidence.analyze(List<String> lines)` → `Result(accepted, rejected, weak)`.

- [ ] Write tests with synthetic JSONL: no fixes → weak; accepted only → calm good; rejected fixes → weak; malformed lines ignored.
- [ ] Run focused test; observe RED.
- [ ] Implement pure analyzer; read the finished session for the track off the main thread and set a calm status line; no alarm, no guarantee wording.
- [ ] Run unit suite; build/install; verify the line on a recorded activity on device.

### Task 6: Optionality and full verification

**Files:** `strings.xml`, settings XML, tests as needed.

- [ ] Confirm every new addition has an off switch or is a non-intrusive menu action.
- [ ] Run `./gradlew :testIrreproducibleDebugUnitTest --rerun-tasks :assembleIrreproducibleDebug --console=plain`.
- [ ] Install and walk all six items on device; capture `adb shell dumpsys`/screenshots as evidence.
- [ ] Commit with required body; final whole-branch review.

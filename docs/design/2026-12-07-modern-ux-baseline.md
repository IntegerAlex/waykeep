# Modern UX baseline audit and decision record

**Date:** 7 December 2026 · **Plan:** `docs/design/2026-12-07-modern-ux-strategy-plan.md` · Task 1
**Branch:** `feature/modern-ux` (from `c966acea4`, main tip) · **Flavor:** `irreproducible`
**Device:** 25028PC03I, 720×1640 px, 320 dpi, animations on (animator scale 1.0)

This is the read-only audit that unlocks Tasks 2–5. It records what the app looks like today,
what Material 1.14.0 actually provides, and whether `androidx.dynamicanimation` is already on the
runtime classpath. No product code was changed in this task.

---

## 1. Tracker search (re-run of the 2026-12-05 search)

Command (per `AGENTS.md` §1):

```bash
curl -s 'https://codeberg.org/api/v1/repos/OpenTracksApp/OpenTracks/issues?state=all&q=motion&limit=20'
```

Result: HTTP 200, JSON array with **20 entries (the query limit)**. The search is fuzzy and
matches issue/PR bodies, so most hits are unrelated dependency bumps. **No entry is about UI
motion or animation.** Full first page, in returned order:

```
#2354 Update actions/checkout action to v7
#2338 GPS Loss results in break of segment
#2333 TrackRecordingService doesn't restart while recording
#2331 Update dependency com.google.android.material:material to v1.14.0
#2316 Support Android Storage Framework
#2222 Update actions/checkout action to v6
#2153 Bump actions/checkout from 4 to 5
#2152 Export data without GPS
#2090 Create NOTICE file to apply Apache v2 License
#2046 Bump org.mockito:mockito-android from 5.14.2 to 5.15.2
#1976 Bump org.mockito:mockito-android from 5.12.0 to 5.13.0
#1914 Bump org.mockito:mockito-android from 5.11.0 to 5.12.0
#1910 Bump com.google.android.material:material from 1.11.0 to 1.12.0
#1904 When starting OpenTracks via GadgetBridge no data is being recorded
#1851 Bugfix: PublicAPI stop should not start TrackRecordingService in fore…
#1846 Bump reactivecircus/android-emulator-runner from 2.30.0 to 2.30.1
#1801 Average speed of time interval as voice output
#1786 Bump com.google.android.material:material from 1.10.0 to 1.11.0
#1782 Import of gpx files: calculation of time in motion is wrong
#1781 Android 14: Recording fails in version 4.9.6
```

Closest entries: #2331 (Material 1.14.0 bump PR), #1782 (moving-time calculation), #1801
(voice speed). Conclusion, same as 2026-12-05: **no upstream issue to align with; the plan's
own approach stands.**

## 2. Dependency audit — `androidx.dynamicanimation`

Command:

```bash
./gradlew :dependencies --configuration irreproducibleDebugRuntimeClasspath --console=plain -q | grep -i dynamicanimation
```

Output:

```
|    |         \--- androidx.dynamicanimation:dynamicanimation:1.0.0 -> 1.1.0
+--- com.google.android.material:material:1.14.0
|    +--- androidx.dynamicanimation:dynamicanimation:1.1.0 (*)
```

**Verdict: PRESENT.** `androidx.dynamicanimation:dynamicanimation:1.1.0` is on the runtime
classpath, pulled transitively by Material 1.14.0 (the declared `1.0.0` is upgraded to `1.1.0`).
Task 4 may use `SpringAnimation` + `MotionUtils.resolveThemeSpringForce(...)`; **no dependency
needs to be added**, and the `ValueAnimator` fallback is not required by the classpath (keep it
only if Task 4's own tests want a reduced-motion path).

## 3. Material 1.14.0 emphasized text appearances (for Task 3)

The AAR was read from the Gradle cache:

```
~/.gradle/caches/modules-2/files-2.1/com.google.android.material/material/1.14.0/
  b44cfc942dbe846c607aa50738e2bb1272796f8c/material-1.14.0.aar
# unzipped to /tmp/opencode/material-aar, then:
grep -oE 'name="TextAppearance\.Material3\.[A-Za-z0-9.]+Emphasized[A-Za-z0-9.]*"' \
  /tmp/opencode/material-aar/res/values/values.xml | sort -u
```

Note the naming: emphasized variants are a **suffix**, `TextAppearance.Material3.<Role>.Emphasized`
(not an infix). All 15 are public resources (confirmed in the AAR's `public.txt`):

```
TextAppearance.Material3.BodyLarge.Emphasized
TextAppearance.Material3.BodyMedium.Emphasized
TextAppearance.Material3.BodySmall.Emphasized
TextAppearance.Material3.DisplayLarge.Emphasized
TextAppearance.Material3.DisplayMedium.Emphasized
TextAppearance.Material3.DisplaySmall.Emphasized
TextAppearance.Material3.HeadlineLarge.Emphasized
TextAppearance.Material3.HeadlineMedium.Emphasized
TextAppearance.Material3.HeadlineSmall.Emphasized
TextAppearance.Material3.LabelLarge.Emphasized
TextAppearance.Material3.LabelMedium.Emphasized
TextAppearance.Material3.LabelSmall.Emphasized
TextAppearance.Material3.TitleLarge.Emphasized
TextAppearance.Material3.TitleMedium.Emphasized
TextAppearance.Material3.TitleSmall.Emphasized
```

What emphasis changes in 1.14.0 (inspected definitions): each style parents
`TextAppearance.M3.Sys.Typescale.<Role>.Emphasized`. Emphasis does **not** change size or line
height for the common roles (e.g. `LabelLarge` stays 14sp/20sp, `DisplaySmall` stays
36sp/44sp); it swaps the plain typeface for the "brand" family and, for labels, sets
`android:textStyle=bold`. In this AAR the brand/plain families resolve to `sans-serif-medium` /
`sans-serif` (Roboto), so once Task 3 overrides `fontFamily` with the house `@font/inter`
(a variable font with weight axes), the emphasis that survives is weight/style + any role-specific
letter-spacing change.

**Decision for Task 3:** the Start FAB label is a label role, so its verified parent is
`TextAppearance.Material3.LabelLarge.Emphasized` (the current FAB has no textAppearance at all and
a hard-coded `android:textSize="16sp"`). Do not invent `TextAppearance.Material3.*Emphasized*`
names: only the 15 above exist.

## 4. Current-state facts (what the redesign is fixing)

### 4.1 Route heroes have square corners

- `src/main/res/drawable/bg_route_tile.xml`: a plain `<shape android:shape="rectangle">` with a
  gradient and **no `<corners>`** element.
- No hero container sets `android:clipToOutline`:
  - `track_list.xml:84` `latest_route_hero` (background `bg_route_tile`)
  - `track_recorded.xml:33` `track_detail_hero` (background `bg_route_tile`)
  - `track_stopped.xml:32` `track_stopped_hero` (background `bg_route_tile`)
- Consequence: all three heroes render as square-cornered asphalt tiles, and the route bitmap
  is not clipped. This is the failing state Task 2 addresses.

### 4.2 Stopped screen uses Material headline attrs, not house type

`src/main/res/layout/track_stopped.xml`:

- `time` (line 71): `style="?attr/textAppearanceHeadline2"`
- `distance` (line 82): `style="?attr/textAppearanceHeadline3"`
- `speed` (line 105): `style="?attr/textAppearanceHeadline3"`
- units (lines 94, 116): `TextAppearance.OpenTracks.PrimaryUnit`

So the summary numbers use the theme's Material headline face (Roboto), not Waykeep's
Barlow Condensed Bold tabular display style. This is the gap Task 3 closes with `StoppedValue`.

### 4.3 Start FAB label is a hard-coded 16sp

`src/main/res/layout/track_list.xml:339-349`: `ExtendedFloatingActionButton`
`track_list_fab_action` sets `android:textSize="16sp"` and no `textAppearance`. Task 3 replaces
that with the emphasized `StartLabel`.

### 4.4 Live screen already has the 56sp → 24sp hierarchy (audit only, no change)

`TextAppearance.OpenTracks.HeroValue` (parent `TextAppearance.Material3.DisplaySmall`,
`textSize 56sp`, Barlow Condensed Bold, tabular) and
`TextAppearance.OpenTracks.RegisterValue` (parent `DisplaySmall`, `textSize 24sp`,
JetBrains Mono) are applied by role in all three statistics viewholders:

- `viewmodels/GenericStatisticsViewHolder.java:41`
- `viewmodels/SensorStatisticsViewHolder.java:27`
- `viewmodels/ClockViewHolder.java:21`

Each does `dataField.isPrimary() ? HeroValue : RegisterValue`. The live recording screen
therefore already has one hero number and a quieter register; the plan keeps it motion-free and
only audits it. No change expected here.

## 5. Baseline screenshots (animations on)

Captured from the installed debug build (`com.waykeep.app.debug`, `v1.3.1irreproducible`,
installed 2026-12-05) on the device above, `adb exec-out screencap -p`. Font scale 1.0/1.3 and
day/night were toggled through `settings put system font_scale` / `cmd uimode night` and restored
to the device's original values (1.0, night mode on) afterwards.

Directory: `docs/design/baseline/2026-12-07-modern-ux/`

| Screen | dark · 1.0 | dark · 1.3 | light · 1.3 | light · 1.0 |
|---|---|---|---|---|
| Home | `home-dark-f10.png` | `home-dark-f13.png` | `home-light-f13.png` | `home-light-f10.png` |
| Live (primary metric) | `live-dark-f10.png` | `live-dark-f13.png` | `live-light-f13.png` | `live-light-f10.png` |
| Stopped | `stopped-dark-f10.png` | `stopped-dark-f13.png` | `stopped-light-f13.png` | `stopped-light-f10.png` |
| Detail hero | `detail-dark-f10.png` | `detail-dark-f13.png` | `detail-light-f13.png` | `detail-light-f10.png` |

Screen identity was verified through `uiautomator` dumps where the screen is static (Home:
`latest_route_hero`, Detail: `track_detail_hero`) and through `dumpsys window` focus checks for
the whole matrix (Live: `TrackRecordingActivity`, Stopped: `TrackStoppedActivity`). The Live
screen constantly updates its timer, so `uiautomator` cannot reach idle there. Live/Stopped were
captured from one real recording (started through the app's own public-API activity, stopped by
long-pressing the stop FAB), and the recording was **discarded afterwards** (the device track
table is back to its pre-session contents: 8 tracks, newest id 25 from 2026-12-04). The Public
API toggle used for this was turned back off.

Limitation, stated honestly: the capturing agent is text-only and cannot visually inspect PNGs.
The files are committed for the later human/controller review steps (Tasks 2 and 6); the facts in
§4 are established from the layouts and dumps, not from eyeballing the images. The Live screen's
pause/resume state at capture time could not be confirmed for the same reason (`uiautomator`
cannot idle on it); the metric layout is identical in either state, only the status strip differs.

## 6. Baseline ratings (AGENT SELF-RATINGS — not user evidence)

Single-rater design inspection by an AI agent, n=1. These are **not** participant data and must
not be quoted as a vibe claim; Task 6 replaces them with the user study.

### 6.1 Step-5 semantic differentials (1 = intended vibe, 7 = anti-vibe pole)

| Axis | Rating | One-line rationale |
|---|---|---|
| Calm ↔ Intense | 2 | mostly instant/quiet transitions; no celebration spam |
| Honest ↔ Gimmicky | 2 | real numbers and GPS uncertainty are shown, nothing is faked |
| Private ↔ Social | 1 | no accounts, social surfaces or analytics in these flows |
| Precise ↔ Vague | 2 | tabular mono + one label per value; units occasionally dense |
| Supportive ↔ Judging | 2 | saved-on-device wording is neutral; no streak shaming |

### 6.2 CHI'26 axes (1 = poor, 7 = excellent)

| Axis | Rating | One-line rationale |
|---|---|---|
| Appealing | 4 | strong custom type, but the square asphalt tiles look unfinished |
| Clean | 5 | clear grouping and generous spacing; some label clutter at 1.3 |
| Fun | 3 | deliberately sober; the finish moment has little payoff |
| Modern | 3 | house type is current, but square heroes + Material headline numbers are not M3 Expressive |
| Easiness | 5 | one obvious Start, hero rows are tappable; GPS gating still surprises first-run users |

## 7. Decisions unlocked

1. **Task 3 typography parent:** `TextAppearance.Material3.LabelLarge.Emphasized` (exact name,
   verified public in the 1.14.0 AAR).
2. **Task 4 motion mechanism:** `SpringAnimation` is available (`dynamicanimation:1.1.0` on
   `irreproducibleDebugRuntimeClasspath`); no dependency change is needed or allowed.
3. **Task 2 shape gate:** the three heroes are square today, and the route bitmap is unclipped;
   the 16dp radius + `clipToOutline` change is the right minimal fix (`minSdk 26`).

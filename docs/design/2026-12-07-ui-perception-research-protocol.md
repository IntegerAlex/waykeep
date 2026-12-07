# UI Perception Research Protocol

**Date:** 7 December 2026 · **Parent:** `docs/design/2026-12-07-modern-ux-strategy-plan.md` · **Companions:** `2026-12-07-modern-ux-evidence-deep-dive.md`, `2026-12-05-step5-vibe-check.md`
**Purpose:** How to find out whether real people perceive the UI the way we intend (modern, calm, honest), using methods whose reliability has itself been studied. No analytics, no SDKs, no accounts.

**Strength key:** 🔴 replicated · 🟡 single study/field research · ⚪ guide/anecdote.

---

## 1. What is already known about how people perceive a UI

1. **First impressions form in ~50 ms.** Lindgaard et al., *Behaviour & Information Technology* 2006 🟡
   `doi:10.1080/01449290500330448` · 3 studies: visual-appeal ratings at 50 ms correlated r=.947 with
   500 ms ratings across 50 homepages. Judgments are stable but coarse: at 50 ms participants agree
   much less with each other (mean inter-rater r≈.34–.40) than at 500 ms (r≈.56–.60). Later work
   (Reinecke et al., IJHCS 2012; CHI 2011) showed rapid appeal is driven mostly by low-spatial-frequency
   visual properties such as visual complexity, and that perceived usability/trust are largely
   inherited from appeal at this speed.
   **Implication:** a 50 ms test is a valid *first-impression* probe, not a usability test. Use it to
   compare baseline vs new screens, not to judge clarity.
2. **Aesthetics leak into perceived usability** — but partly via processing fluency, and the effect
   wanes with exposure (see deep dive §6). So collect ratings early *and* after real use.
3. **Visual saliency on mobile is driven by location and text/images, not size** (MobileHCI 2021, 30
   participants / 193 UIs), so hierarchy must be tested, not assumed.
4. **Animation is noticed more than it is liked**; repeated decorative motion raises workload,
   especially for autistic and vestibular users (deep dive §9).
5. **Microinteraction gains are real but subtle:** an A/B with 49 participants found SUS 79.2 vs 74.5
   (n.s., p=.366) while UEQ Interesting/Likeable/Pleasant improved (p=.01–.05). Small samples cannot
   reliably detect this; plan accordingly.

---

## 2. Research questions (each maps to a measure)

| # | Question | Method |
|---|---|---|
| RQ1 | Does the new UI *look* more modern at first glance? | 50 ms + 500 ms appeal/Modern rating, paired comparison |
| RQ2 | Can people find Start / the primary metric / Finish faster? | First-click test + timed task test (eye tracking optional) |
| RQ3 | Does the save moment feel supportive and finished? | Task test T1 + semantic differentials + SEQ |
| RQ4 | Are the vibe axes preserved (calm, honest, private, precise, supportive)? | Semantic differentials post-task |
| RQ5 | Does “modern” survive a week of real use? | 7-day diary + repeat ratings |

---

## 3. Methods and their evidence base

### M1. 50 ms first-impression + paired comparison (RQ1)
- **Evidence:** Lindgaard 2006 🟡 (r=.947 between 50 and 500 ms means); inter-rater agreement modest at 50 ms, so only compare aggregate means across many screens.
- **How:** show each screenshot 50 ms (white mask after), rate visual appeal 1–9 and Modern 1–7. Then 500 ms condition. Then side-by-side “which feels more modern?” forced choice, baseline vs new, order counterbalanced.
- **Waykeep protocol:** 8 screens (Home, Live, Stopped, Detail hero) × 2 versions × light/dark subset. ≥20 raters for stable means (ratings, not problem discovery).

### M2. First-click test (RQ2)
- **Evidence:** first-click correctness is a standard formative measure of whether the visual hierarchy communicates the intended next action; it is cheap and does not need eye tracking (participants: “where would you tap to…”).
- **How:** static screenshots, one question each: “Start a run”, “Find your current distance”, “Finish and save”, “Open your last activity”. Correct-first-click %, time to click, and where wrong clicks landed.
- **Waykeep protocol:** ≥12 participants; counterbalance version order; report per-question accuracy and misclick map.

### M3. Moderated task test with think-aloud (RQ2–RQ4)
- **Evidence:** Fox et al. meta-analysis, *Psychological Bulletin* 2010 🟡 `doi:10.1037/a0021663` (94 studies, ~3,500 participants): classic think-aloud is non-reactive on accuracy (r=−.03) but lengthens task time. Hertzum meta-analysis, ACM TOCHI 2024 🟡 `doi:10.1145/3665327` (29 studies, 42 comparisons): concurrent vs retrospective think-aloud identify similar numbers of problems; concurrent = longer task time, shorter total time, more procedural talk; retrospective = more explanations, problem formulations, design recommendations.
- **How:** classic concurrent think-aloud for tasks, then a retrospective debrief on video (best of both), then questionnaires.
- **Tasks:** T1 record a short walk/run and save; T2 find distance + moving time of T1; T3 share image of T1; T4 “what would you tap to run again tomorrow?”; plus outdoor arm-band variant.

### M4. Post-task and post-session rating scales (RQ3–RQ4)
- **SEQ** (Single Ease Question, 1–7) after each task.
- **SUS** (0–100) or the shorter UMUX-Lite for the session; SUS is the most widely validated usability questionnaire (Bangor et al., 2008 🟡 on its factor structure and reliability; interpret via adjective ranges, not raw score alone).
- **UEQ-S / UEQ-style axes** (Interesting, Likable, Pleasant) because microinteraction gains show up here when SUS does not.
- **Semantic differentials** (7-point, intended pole = 1): Calm–Intense, Honest–Gimmicky, Private–Social, Precise–Vague, Supportive–Judging, plus Modern and Easiness (CHI ’26 axes).
- **Haptics/motion sub-questions** for T1: “Did anything feel unnecessary or jumpy?” free text.

### M5. Optional eye tracking (RQ2, strongest objective evidence)
- **Evidence:** the CHI ’26 M3 study used exactly this metric (time to first fixation on the correct element) 🔴.
- **How:** if a lab or rental is available, record time-to-first-fixation on the Start button / primary metric / Finish control, baseline vs new, same task prompts. Otherwise skip honestly: first-click is the cheap proxy.

### M6. Longitudinal diary (RQ5)
- **Evidence:** the aesthetics–usability advantage fades over ~2 weeks (Sonderegger et al., 2012 🟡). Ratings taken only on first contact overstate the win.
- **How:** after the lab session, participants use the build for 7 days (their own runs/dailies), then repeat the semantic differentials and answer 3 open questions (“What still feels modern? What feels off? Did anything annoy you by the fifth time?”).

### M7. Problem discovery sample size (how many people)
- **Evidence:** Virzi 1992 🟡 (80% of problems with 4–5 users on average), Lewis 1994 🟡 (that holds only when the average problem-detection probability is ~.32–.42; otherwise more users are needed), Schmettow/Perfetti & Landesman 2003 🟡 (with 60 users: one random set of 5 found 99%, another only 55%; 10 users → minimum 80%; 20 users → minimum 95%).
- **Honest plan:** 8–12 participants for formative discovery (not 5), reported as a range never a guarantee; ≥20 raters for 50 ms/paired-comparison means; 5–8 for the vibe protocol already in Step 5. Any single-run finding is a hypothesis, not a conclusion.

---

## 4. Participant segmentation

Recruit across the three runner segments used in the existing spec (self-reported in one question):
leisure, health, competitive. For perception ratings, any smartphone user is valid; for task tests,
require people who run or walk outdoors with a phone. Aim for 3–4 per segment when n=8–12.
Diversity: age range including 45+ (the CHI ’26 group with the largest gains), mixed Android devices,
at least one low-light/outdoor session.

**No accounts, no analytics:** paper forms or a local spreadsheet, pseudonymous IDs, delete recordings after analysis, pay a fair local rate.

---

## 5. Session script (≈45 min per participant)

1. Consent, explain privacy, “we test the app, not you”.
2. 50 ms + 500 ms ratings (8 screenshots, randomized, mask between).
3. First-click: 4 prompts on screenshots.
4. Task test on device: T1–T4, classic think-aloud, facilitator notes times and wrong turns.
5. Retrospective debrief on video (5 min): “what were you trying to do here?”
6. SEQ per task, SUS/UMUX-Lite, UEQ-style, semantic differentials.
7. Leave with a 7-day diary instruction (M6).
8. Outdoor arm-band variant in a second session for a subset (sunlight, one hand).

---

## 6. Pass criteria (agreed in advance, no post-hoc moving)

| Measure | Baseline | Ship if |
|---|---|---|
| Modern (7-point) | baseline mean | improves ≥0.5 and direction consistent in both light/dark |
| 50 ms appeal (1–9) | baseline mean | not worse (first impression must not regress) |
| First-click accuracy | baseline | equal or better on all 4 prompts; Start ≥90% |
| Task success T1–T3 | baseline | ≥90% unassisted; no new fatal dead end |
| SUS / UMUX-Lite | baseline | not worse by more than the smallest meaningful change (~5 SUS points) |
| Calm / Honest / Supportive | ≤3 median | stay ≤3 median; no axis median worsens by ≥1 |
| “Unnecessary/jumpy” mentions | baseline | ≤ baseline count; zero “nauseating/dizzy” reports |
| 7-day repeat Modern | first-session Modern | no more than 0.5 decline |

Fail on Modern ⇒ tune type/shape/containment, not motion. Fail on Calm or jitter mentions ⇒ revert
the overshoot commits only (Tasks 4–5 are independently revertible). Fail on task success ⇒ fix
hierarchy before any more polish.

---

## 7. Analysis and reporting rules

- Report medians with IQR for ratings; percentages with raw counts for tasks. No p-values on n<12 descriptive data; if a test is used, state it and its assumption check.
- Separate *observed* from *interpreted*: quote participants, label themes.
- Pre-register the pass criteria above in the study note before running.
- Findings go into `docs/design/2026-12-05-step5-vibe-check.md` (append) and the plan's Task 6.

## 8. What this protocol cannot tell us

- Representative population estimates (convenience samples).
- Whether motion at 300–450 ms is “best” — only whether these two hero moments beat the baseline.
- Anything about users who never run with a phone (the app’s actual niche is owner-operators).
- Long-term habit effects beyond one week.

## 9. Sources

Lindgaard et al. 2006 (doi:10.1080/01449290500330448) · Reinecke et al. IJHCS 2012 (doi:10.1016/j.ijhcs.2012.06.003) · Tuch et al. CHI 2011 (doi:10.1145/1959022.1959023) · Tractinsky 2000 (doi:10.1016/S0953-5438(00)00031-X) · CHI EA 2023 fluency (doi:10.1145/3544549.3585739) · Sonderegger 2012 longitudinal · MobileHCI 2021 saliency (doi:10.1145/3379503.3403557) · Fox et al. 2010 (doi:10.1037/a0021663) · Hertzum 2024 (doi:10.1145/3665327) · Virzi 1992 (doi:10.1177/001872089203400407) · Lewis 1994 (doi:10.1177/001872089403600215) · Schmettow 2003 (doi:10.3758/BF03195514) · Bangor et al. 2008 SUS · Microinteractions A/B 2021 (doi:10.1145/3452853.3452865) · Bentley et al. CHI ’26 (doi:10.1145/3772318.3790373) · WCAG 2.3.3.

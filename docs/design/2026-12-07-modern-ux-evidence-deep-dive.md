# Modern UX Evidence Deep Dive

**Date:** 7 December 2026 · **Parent:** `docs/design/2026-12-07-modern-ux-strategy-plan.md`
**Scope:** Primary studies behind every claim class in the plan, weakest tier last, each with
its limits and what it changes (or doesn't) in the plan.

**Strength key:** 🔴 replicated / peer-reviewed experiment · 🟡 single study, field research,
or vendor study · ⚪ expert guide, teardown, forum anecdote.

---

## 1. “Modern” is a measurable perceptual outcome, not a style

**Bentley, Schmidt, Sheehan, Gallardo & Wang, “Usability Hasn’t Peaked: Exploring How
Expressive Design Overcomes the Usability Plateau,” CHI ’26** 🔴
`doi:10.1145/3772318.3790373` · [Google Research](https://research.google/pubs/usability-hasnt-peaked-exploring-how-expressive-design-overcomes-the-usability-plateau/)

- **Design:** 48 participants (18–62, balanced gender, diverse Chicago sample), 10 real app
  redesigns (Alarm, Dialer, Docs, Fitbit, Gmail, Meet, Messages, Setup, Stopwatch, Timer),
  within-subject, randomized screens, Tobii Pro Glasses 3 eye tracking. Independent
  researchers ran sessions; the designers did *not* get instructions to focus on usability.
- **Result:** first fixation on the correct element **33% faster** (M 1.60s vs 2.40s,
  fixed-effects b = −0.796, p < .01); correct tap **20% faster** (M 4.75s vs 5.92s,
  b = −1.17, p < .01); 45+ users improved most (59% fixation gain, matching younger users).
  Subjective (5-point): Modern 4.21 vs 3.52, Easiness 4.57 vs 3.90, Fun 3.97 vs 3.07,
  Appealing and Clean also significant (all p < .001, repeated-measures ANOVA).
- **Limits:** single-tap tasks only; lab distance-fixed eye tracking; one city; Google
  authors; the “Expressive” redesigns bundled many changes (colour, size, shape, type,
  containment), so it cannot attribute the gain to motion specifically.
- **What it changes in the plan:** justifies spending the visible-modern budget on
  **hierarchy, shape and type at the moments that matter**, and justifies measuring
  **Modern/Easiness** explicitly. It does *not* justify more motion.

**Google Design, “Expressive Design: Google’s UX Research” + M3 Expressive launch** 🟡
[vendor research](https://design.google/library/expressive-material-design-google-research) ·
[m3.material.io](https://m3.material.io/blog/building-with-m3-expressive)

- Google reports **46 studies / 18,000+ participants** behind M3 Expressive; key elements
  spotted “up to 4× faster”; preference up to 87% in the 18–24 group. Self-reported by the
  vendor whose design system it is.
- Their own counter-examples are load-bearing: a modern-looking but unfamiliar playlist
  layout **lost** usability; removing text labels **lost** usability. Modern looks do not
  compensate for broken conventions.
- **Plan impact:** no convention-breaking redesigns; labels stay; only hierarchy and
  containment change.

**Official guidance:** [M3 motion](https://m3.material.io/styles/motion/overview/how-it-works)
(Expressive = hero/key moments, Standard = utilitarian; “stick to one or two hero moments”),
[M3 usability tactics](https://m3.material.io/foundations/usability/applying-m-3-expressive)
(shape, colour, emphasized type, containment, motion, component flexibility, hero moments),
[MDC-Android Motion docs](https://github.com/material-components/material-components-android/blob/master/docs/theming/Motion.md)
(Views spring tokens exist; “not added to components”), and
[“Material Android is Compose-first” (19 May 2026)](https://m3.material.io/blog/material-is-compose-first)
(Views 1.14.0 is the final stable release; maintenance mode). The last one bounds the plan:
modernise on 1.14 now, treat Compose as a separate long-term decision.

---

## 2. Motion: what helps, what hurts, and how long it should be

**NN/g, “The Role of Animation and Motion in UX”** 🟡 · [link](https://www.nngroup.com/articles/animation-purpose-ux/)
Legitimate jobs: feedback, state-change communication, spatial comprehension. Peripheral
motion is near-irresistible (rod photoreceptors), so irrelevant motion degrades attention.

**NN/g, “Executing UX Animations: Duration and Motion Characteristics”** 🟡 · [link](https://www.nngroup.com/articles/animation-duration/)
Most UI animation should be **100–500 ms**; simple feedback ≈100 ms; substantial screen
change 200–300 ms; **500 ms already feels like a drag**; enter > exit; the more frequent, the
shorter; excessive motion is an accessibility problem (vestibular/seizure).

**NN/g, “Liquid Glass Is Cracked” (Oct 2025)** ⚪ expert critique · [link](https://www.nngroup.com/articles/liquid-glass/)
Controls that wiggle/morph on every interaction are “delight turns into distraction on the
tenth, twentieth, hundredth time.” This is the failure mode the plan must avoid.

**Nielsen, “Response Times: The 3 Important Limits”** 🟡 canonical guide · [link](https://www.nngroup.com/articles/response-times-3-important-limits/)
0.1 s = direct manipulation; 1 s = flow uninterrupted; 10 s = attention limit.

**Ding & Kyung, “Optimizing Animation Speed: Convex Effects on Perceived Waiting Time and
Digital Customer Experience,” Journal of Consumer Research 53(1), 2025** 🔴
`doi:10.1093/jcr/ucaf037`

- **Design:** 6 experiments; 1,457 participants in the first three alone; waits 7–30 s;
  animations varied static/slow/moderate/fast; also field click-to-landing, conversion and
  product-evaluation data.
- **Result:** perceived wait is **convex** in animation speed — moderate speed feels
  shortest vs static, slow *and* fast; click-to-landing 44.5% (moderate) vs 37.5% (static)
  vs 38.9% (fast); effect disappears when the wait duration is known in advance.
- **Limits:** artificial long waits in shopping contexts; not short 200 ms transitions.
- **Plan impact:** only applies to the genuine uncertain waits (save/export/tile load):
  use moderate-speed, single-attention animation there; never as general transition motion.

**Huhtala, Sarjanoja, Mäntyjärvi, Isomursu & Häkkilä, “Animated UI Transitions and
Perception of Time,” CHI 2010** 🟡 `doi:10.1145/1753326.1753527`
Bringing the next content on screen earlier dominates perceived speed more than fade timing
or zoom. **Plan impact:** in the finish settle, content (route, numbers) must be visible
early in the 450 ms, not withheld until the end.

**Merz et al., “Transition Animations Support Orientation in Mobile Interfaces Without
Increased User Effort,” MobileHCI 2017** 🟡 `doi:10.1145/3098279.3098566`
Animated transitions improved mental-model accuracy and gesture interaction with **no extra
time or mental workload**. **Plan impact:** shared-element Home→Detail is comprehension, not
decoration.

**“Analyzing the effect of animated transitions on the user experience of mobile
interfaces” (KTH thesis, 2021, n=10)** ⚪→🟡
At equal 400 ms duration, participants perceived **emphasized** easing as fastest and linear
as slowest; decelerating easings felt faster than accelerating. Small sample, but consistent
with the token choice. **Plan impact:** keep emphasized-decelerate for the two hero moments.

---

## 3. Touch feedback and haptics

**Kaaresoja, Brewster & Lantz, “Towards the Temporally Perfect Virtual Button,” ACM
Transactions on Applied Perception, 2014** 🔴 `doi:10.1145/2611387`

- **Design:** n=24; latency 0–300 ms varied for tactile, audio, visual feedback.
- **Result:** point of subjective simultaneity: tactile 5 ms, audio 19 ms, visual 32 ms.
  Perceived quality drops sharply at **70–100 ms** for tactile/audio and **100–150 ms** for
  visual. Recommended: tactile 5–50 ms, audio 20–70 ms, visual 30–85 ms.
- **Plan impact:** Start press feedback must **begin on ACTION_DOWN**, not on click
  (which fires on up); scale animation must start immediately. This is now a plan constraint.

**Brewster et al., “Tactile feedback for mobile interactions,” CHI 2007** 🟡 `doi:10.1145/1240624.1240649`
Tactile key feedback increased text entered and reduced errors in the lab; benefits shrank
on a moving train but subjective preference stayed strongly positive.

**Gordon & Zhai, “Touchscreen Haptic Augmentation Effects on Tapping, Drag and Drop, and
Path Following,” CHI 2019** 🟡 `doi:10.1145/3290605.3300603`
Haptics were subjectively appreciated more than performance shows; the clearest gains were
when the finger occludes the visual target (small targets, drag & drop >50% accuracy gain).
**Plan impact:** the saved-confirmation haptic is supportable as a confidence cue, not as a
speed claim; keep it to one event.

**“Juicy Haptic Design: Vibrotactile Embellishments Can Improve Player Experience,” CHI
2021** 🟡 `doi:10.1145/3411764.3445463`
Haptic embellishments improved enjoyability, aesthetic appeal, immersion and meaning in a
game context. **Plan impact:** supports a single tasteful success haptic; does not support a
haptic on every state change.

**Kim, Song & Park, “Proper Response Times … for the Smartphone,” Archives of Design
Research 2014** 🟡
Visual-feedback satisfaction did not differ much below 0.2 s; offline apps should respond in
0.2–0.4 s and finish within ~1 s. **Plan impact:** press scale must be visible within one
frame or two.

---

## 4. Typography and hierarchy

**“Investigating Effects of Typographic Variables on Webpage Reading Through Eye
Movements,” Scientific Reports, 2019** 🟡 `doi:10.1038/s41598-019-49051-x`
Headers reduced the number of fixations for typical readers, children, and dyslexic readers.
Font style (bold/italic/underline/serif) did not significantly change reading measures in
this setup. **Plan impact:** hierarchy is about *structure and emphasis at the top level*,
not about gimmicking every label.

**“Identification of headings in print and screen using typographic differentiation,”
Information Design Journal 30(2), 2025** 🟡 `doi:10.1075/idj.25001.tim`
Paired-comparison study: headings with the **greatest typographic weight** were easiest to
identify on both print and screen.

**“Understanding Visual Saliency in Mobile User Interfaces,” MobileHCI 2021** 🟡
`doi:10.1145/3379503.3403557` · n=30, 193 mobile UIs
Top-left location bias dominates (43.3% of fixations in Q2); text and images attract more
than size does (“no evidence for a size bias”). **Plan impact:** emphasize with weight and
colour, not just sp, and don’t rely on size alone to make the Start action findable; the
bottom FAB is chosen for reachability (see §8), which outranks top-left saliency while
running.

**M3 Expressive emphasized type scale** 🟡 (vendor): new emphasized styles in 1.14.0 Views;
exact style names must be verified from the AAR in Task 1, not guessed.

---

## 5. Shape and containment

**“How universal is preference for visual curvature? A systematic review and
meta-analysis,” 2022** 🟡 `doi:10.31234/osf.io/tw8v3`
Three-level random-effects meta-analysis: preference for curvature Hedges’ **g = .39**
(medium), moderated by presentation time, stimulus type, expertise and task. Reliable, not
universal.

**Westerman et al., “Product Design: Preference for Rounded versus Angular Design
Elements,” Psychology & Marketing 2012** 🟡 `doi:10.1002/mar.20546`
Rounded contour and rounded graphics both increased aesthetic preference; rounded graphics
also increased purchase likelihood.

**“A Case Study Exploring Users’ Perceptions and Expectations of Shapes for Dialog
Designs,” CHI EA 2023** 🟡 `doi:10.1145/3544549.3573845` · n=200
Rounded dialogs were preferred and seen as more attractive/playful; but angular hexagon dialogs
were expected to carry *important* messages. **Plan impact:** round the route heroes for
warmth, but keep critical status text (GPS uncertainty, recording state) in unrounded
conventional alert treatment; shape must not soften an important warning.

**Neuroimaging study of website colour and button shape, Computers in Human Behavior 2024**
🟡 `doi:10.1016/j.chb.2024.108168`
Rounded button shapes produced positive medial-prefrontal responses vs sharp. Small sample,
evolutionary-psych lens; directionally consistent with the meta-analysis.

**M3 containment tactic** 🟡 (vendor guide): grouping content into containers and giving the
most important content the brightest surface mapping. The plan uses this only for the
existing hero containers (16dp radius + outline clip), not for new nested cards.

---

## 6. Aesthetics → perceived usability (and its limits)

**Tractinsky, Katz & Ikar, “What is beautiful is usable,” Interacting with Computers 2000**
🟡 `doi:10.1016/S0953-5438(00)00031-X` · Strong pre- and post-use correlation between
perceived aesthetics and perceived usability.

**“Statistically Controlling for Processing Fluency Reduces the Aesthetic-Usability
Effect,” CHI EA 2023** 🟡 `doi:10.1145/3544549.3585739` · Aesthetics–usability correlation
.79 falls to **.34** when processing fluency is controlled. Part of the effect is a common
cause, not beauty cur```ing usability.

**“Smartphone app aesthetics influence users' experience and performance,” Frontiers in
Psychology 2023** 🟡 `doi:10.3389/fpsyg.2023.1113842` · n=281, web app, aesthetics improved
perceived usability strongly (d = 0.86) and gave mixed evidence for objective performance.

**Sonderegger et al., longitudinal field experiment 2012** 🟡 · The aesthetics → perceived
usability benefit **wanes with exposure time** over two weeks.

**Meta-analysis on visual aesthetics and user performance, IJHCI 2026** 🟡
`doi:10.1080/10447318.2026.2664081` · 31 studies, 234 effect sizes, 18,794 participants:
small-to-medium positive effect **g = 0.29**, high heterogeneity.
**Plan impact:** the polish tasks are justified as a *perceptual* investment with a small
performance tailwind, and the vibe check must be repeated after real use, not only first
impression.

---

## 7. Dark mode and colour polarity

**“How bold can we be? … font grade … in light and dark polarities,” CHI 2023** 🟡
`doi:10.1145/3544548.3581552` · 459 participants: dark text on light background was read
reliably faster than the opposite, for both glance and paragraph reading; readers still
preferred dark mode despite that.

**“Study on the Effects of Display Color Mode and Luminance Contrast on Visual Fatigue,”
IEEE Access 2021** 🟡 `doi:10.1109/ACCESS.2021.3061770` · At night, dark mode reduced visual
fatigue (blink rate, pupil accommodation), though users preferred light mode from habit.

**OLED eye-surface randomized study, Clinical and Translational Science 2020** 🟡
`doi:10.1111/cts.12933` · OLED reading (both polarities) worsened tear-film measures vs
e-ink; polarity was not the main factor.
**Plan impact:** keep light and dark both first-class (already a DESIGN.md rule); make no
readability superiority claim for either; verify legibility on device in both, as planned.

---

## 8. Running context (why the live screen stays still)

**“Exploring the Design Space of Glanceable Feedback for Physical Activity Trackers,”
UbiComp 2016** 🟡 `doi:10.1145/2971648.2971754` · >70% of tracker use is brief ~5 s glances;
deployed glanceable prototypes produced significantly different engagement.

**“Running: A Flexible Situated Study,” CHI EA / ACM 2016** 🟡 `doi:10.1145/2851581.2892385`
Two-week diary study: corner buttons were “really difficult” in arm pouches; pause/discard
buttons too close; health runners wanted goal numbers bigger; pleasure runners wanted minimal
interruption.

**“Running with Technology,” Proceedings of the ACM on Interactive, Mobile, Wearable and
Ubiquitous Technologies, 2017** 🟡 `doi:10.1145/3130966` · N=12 motion capture: interacting
while running increases task load and interferes with movement; reachability can matter more
than continuous visibility.

**ustwo, “Designing for Movement,” 2016** ⚪ industry field research ·
[link](https://ustwo.com/blog/designing-for-movement/) · Competitive runners want critical
cues only; new runners frequent guidance; leisure runners post-run feedback only. Just over
25% felt positively about their device.
**Plan impact:** no new motion on the live screen; spend the budget at Start and Finish;
verify outdoors.

---

## 9. Reduced motion and sensory accessibility

**W3C WCAG 2.3.3 “Animation from Interactions” (AAA)** ⚪ official standard ·
[link](https://www.w3.org/WAI/WCAG22/Understanding/animation-from-interactions)
Interaction-triggered motion must be disableable unless essential; vestibular reactions
include nausea, migraine, and bed rest.

**“Impact of Animated Objects on Autistic and non-Autistic Users,” ACM 2022** 🟡
`doi:10.1145/3510458.3513007` · n=38: animation significantly slowed task completion
(146.8 s vs 107.1 s) and raised perceived workload; autistic users were more affected.

**Photosensitivity research, ASSETS 2024** 🟡 `doi:10.1145/3663548.3675610` · Flashing
interface graphics can trigger nausea, dizziness, migraine and seizures; current platform
protections are insufficient.
**Plan impact:** the plan’s reduced-motion snap-to-truth rule is a correctness requirement,
not a nicety; no flashing; no infinite loops besides the existing recording-live pulse.

---

## 10. Vibe boundaries

**“Unhealthy Comparisons to Promote Healthy Behavior?,” CHI 2025** 🔴/🟡 `doi:10.1145/3706598.3713737`
Top-50 app review + n=192 vignette + n=12 interviews: leaderboards raise positive affect but
also negative affect; the no-comparison condition had the lowest negative affect; upward
comparison harms most; some participants overtrained or quit.

**“Impact of Social Features on User Experience in Sport Tracking Applications,” 2025** 🟡
`doi:10.1109/CHIUXID68326.2025.11323615` · n=101 survey: more social comparison → lower
intrinsic motivation, higher stress; better UX → higher intrinsic motivation and enjoyment
(correlational).

**“The dark side of gamification: an experimental study on digital fitness apps,” 2024** 🟡
`doi:10.1108/K-03-2024-0792` · Competition gamification improved engagement **and** raised
stress/negative social dynamics; self-exploration gamification mitigated the harm.
**Plan impact:** no leaderboards, streaks-as-guilt, or comparative framing enter through the
“modern” door.

---

## 11. Decision deltas this deep dive produced

| # | New finding | Change to the plan |
|---|---|---|
| D1 | Tactile quality drops after 70–100 ms (Kaaresoja 2014) | Start press feedback starts on **ACTION_DOWN** and is visible within ~1 frame; recorded as a constraint in Task 4 |
| D2 | Early content dominates perceived transition speed (Huhtala 2010) | Finish settle keeps content visible early in the 450 ms; no hold-then-reveal |
| D3 | Size alone is not salient on mobile UIs (MobileHCI 2021) | Typography pass emphasizes **weight + colour**, not just sp (Task 3) |
| D4 | Rounded shapes preferred but angular reads “more important” (CHI EA 2023) | Round only the route heroes; critical GPS/recording status keeps conventional alert treatment |
| D5 | Microinteraction A/B found no significant SUS change despite UEQ gains (2021) | Vibe check adds UEQ-style axes (Interesting, Likable, Pleasant) to Modern/Easiness; expect subtle effects and measure them honestly |
| D6 | Aesthetics→usability effect wanes with exposure (2012) | Note in Task 6: repeat ratings after real use, not only the first session |
| D7 | Dark-mode reading is slower but preferred (CHI 2023) | No polarity claims; both themes verified visually, as already planned |

## 12. Still unknown / to verify on device

- Whether DynamicAnimation is already on Waykeep’s classpath (Task 1 decides spring vs. tween).
- Exact Material 1.14 emphasized text-appearance names in Views (Task 1 extracts from the AAR).
- Whether the Start press scale and finish settle read as “modern” rather than “fidgety” for
  the actual owner-operator (Task 6, n=1 labelled + the user-study protocol for real evidence).
- Outdoor glance readability under sunlight at arm’s length (device check in Task 6).

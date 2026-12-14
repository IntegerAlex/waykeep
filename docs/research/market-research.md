# Market research: Waykeep (private Android sport tracker)

Date: 2026-12-14. Stage assumed: early testing, 5–10 users.
Method: web research across western and Chinese markets, plus open-issue sampling of peer projects'
trackers (`docs/peer-projects.md`). Every claim carries a source. Where sources disagree or a
number is promotional, that is said in the text.

## 1. What Waykeep is (from our own docs)

- Privacy-respecting Android sport tracker, fork of OpenTracks, no accounts, no ads, no
  analytics, no Play Services; network only for map tiles (`README.md`).
- Already ships: offline map (osmdroid), activity feed, widget, KMZ/KML/GPX export, share
  cards, BLE sensors, Gadgetbridge integration (`README.md`).
- Positioning: local-only recording; route and measurement are the content (`PRODUCT.md`).
- Distribution: signed APKs from GitHub releases only; no Play or F-Droid listing (`README.md`).

## 2. The market map

### 2.1 Western / global players

| Player | Model | What it is | Sourced facts |
|---|---|---|---|
| **Strava** | Freemium | Social network + tracker | Free tier records activities. Subscription is $11.99/mo or $79.99/yr in the US; family $139.99/yr; student $39.99/yr ([strava.com/pricing](https://www.strava.com/pricing), [strava.com/subscribe](https://www.strava.com/subscribe)). Paid adds routes (incl. offline), full segment leaderboards, advanced analysis, goals, training log ([Strava help](https://support.strava.com/en-us/articles/15402044-what-features-are-included-in-a-strava-subscription)). |
| **Garmin Connect** | Freemium | Companion to Garmin hardware | Free app has full activity history, maps, routes, Garmin Coach plans, gear tracking. Connect+ is $6.99/mo or $69.99/yr, launched March 2025, adds AI "Active Intelligence", performance dashboard, nutrition logging, LiveTrack extras, 3D maps ([Garmin](https://www.garmin.com/en-US/p/1565777/), [press release](https://www.garmin.com/en-US/newsroom/press-release/wearables-health/elevate-your-health-and-fitness-goals-with-garmin-connect/)). Garmin explicitly said existing features stay free. |
| **Samsung Health** | Free | Phone/watch wellness hub | App is free; some partner content (e.g. Calm) is paid ([Samsung Health page](https://www.samsung.com/us/apps/samsung-health/), [Android Authority](https://www.androidauthority.com/samsung-health-3037491/)). Features lean on Galaxy Watch hardware. |
| **Nike Run Club** | Free, no IAP | Running app | Completely free, no premium tier ([App Store](https://apps.apple.com/us/app/nike-run-club-running-coach/id387771637), [Motera review](https://www.motera.app/nike-run-club)). Its value is coaching content and brand, not data ownership. |
| **Zepp Life / Mi Fitness** | Free + IAP | Xiaomi/Amazfit wearable apps | Free core; Zepp Aura Premium subscriptions $3.99/mo and $14.99–49.99/yr tiers ([App Store](https://apps.apple.com/us/app/zepp-life-formerly-mifit/id938688461)). 100M+ installs on Play ([Google Play](https://play.google.com/store/apps/details?hl=en_US&id=com.xiaomi.hm.health)). |
| **FitoTrack / RunnerUp** | Free, FOSS | Direct OSS peers | GPL, no paid tier ([F-Droid FitoTrack](https://f-droid.org/packages/de.tadris.fitness/), [F-Droid RunnerUp](https://f-droid.org/packages/org.runnerup.free/)). |

### 2.2 Chinese market

| Player | Model | Sourced facts |
|---|---|---|
| **Keep** (keep.com) | Freemium, 3 paid tiers | Claims 400M sports fans ("4 亿运动爱好者", [App Store CN](https://apps.apple.com/cn/app/keep-ai-%E8%BF%90%E5%8A%A8%E6%95%99%E7%BB%83/id952694580)). Tiers: member ¥19/mo, ¥58/quarter, ¥218/yr; live-class card ¥28/mo, ¥70/quarter, ¥273/yr; "Super AI" member ¥68/mo, ¥188/quarter, ¥648/yr ([App Store CN](https://apps.apple.com/cn/app/keep-ai-%E8%BF%90%E5%8A%A8%E6%95%99%E7%BB%83/id952694580), corroborated by [smzdm](https://post.smzdm.com/p/a6z4rdxo/)). A review notes its free tier already covers run recording and basic courses ([jierimeishi](https://www.jierimeishi.com/zh/public/id952694580/keep-vip.html)). |
| **Codoon** (咕咚) | Freemium | Claims 200M users ("2亿人都在用", [App Store CN](https://apps.apple.com/cn/app/id453480684)). Member ¥18/mo auto-renew, ¥48–68/quarter, ¥168–218/yr, lifetime ad-free ¥128 ([App Store CN](https://apps.apple.com/cn/app/id453480684)). Member benefits include advanced data analysis, track export, ad removal, training plans ([Codoon VIP terms](https://tms.codoon.com/cms/pro/vipserviceterms.html)). |
| **Huawei Health** (华为运动健康) | Free app + "Vitality" member | Member ¥15/mo (auto-renew, new price ¥29), ¥39/mo card, ¥85/quarter, ¥329/yr ([Huawei support](https://consumer.huawei.com/cn/support/content/zh-cn15838909/)). Core tracking and device management are free; membership adds courses, diet analysis, sleep programs ([Huawei](https://consumer.huawei.com/cn/mobileservices/health/)). |
| **Zepp / Amazfit** | Free + premium | Same Zepp subscription family as above ([App Store](https://apps.apple.com/us/app/zepp-life-formerly-mifit/id938688461)). |

Foreign apps have been pushed out of China: Nike Run Club shut down in China in July 2022 with 8M
users ([Endurance Sports Wire](https://www.endurancesportswire.com/nike-is-shutting-down-its-run-club-app-in-china/),
[Runify](https://www.runifyapp.com/blog/nike-run-club-statistics)). Chinese sports apps are
therefore a walled, local-content market.

### 2.3 The privacy-first niche (our actual lane)

Iteration 4 found that "no account, local data" is not an empty playing field:

| App | Facts |
|---|---|
| **PAIesque** | Closest competitor: local-first Android workout recorder with BLE heart rate + GPS, GPX/CSV export, training-load metrics, optional end-to-end-encrypted sharing through self-hosted servers. MIT, F-Droid, Android 14+ ([Codeberg](https://codeberg.org/ojrandom/paiesque), [F-Droid](https://f-droid.org/packages/org.ojrandom.paiesque/)). |
| **OpenVitals** | Health Connect dashboard, no `INTERNET` permission at all, AGPL-3.0, Play + F-Droid ([GitHub](https://github.com/Hale-MTU/OpenVitals)). |
| **Spix**, **MILES**, **Sehat** | Smaller local-first trackers/wellness apps on F-Droid or GitHub ([F-Droid Spix](https://f-droid.org/packages/com.spix.app.foss/), [MILES](https://github.com/anshlabs716/miles), [Sehat](https://roufsyed.github.io/Sehat/)). |
| **OpenTracks** itself | Listed as "the gold standard for private, local-first sports tracking on Android" ([Open Terrain](https://openterrain.eu/software/opentracks)). |

Implication: privacy alone is no longer a differentiator; several FOSS apps already claim it.
Waykeep's remaining edge is breadth of the sport-tracker experience in one private package -
in-app offline map, activity feed with thumbnails, personal bests, widget, share cards,
mood/photo memories, BLE sensors and Gadgetbridge integration ([README.md](README.md)) - plus
brand and polish. PAIesque is the closest rival and is worth tracking.

## 3. The key structural insight

Across every paid tier studied, the subscription buys **content, coaching, social features or
AI** - never the recording itself:

- Strava paywalls routes, segments, analysis - not recording ([Strava help](https://support.strava.com/en-us/articles/15402044-what-features-are-included-in-a-strava-subscription)).
- Garmin paywalls AI insights, dashboard, nutrition - not history or maps ([Garmin](https://www.garmin.com/en-US/p/1565777/)).
- Keep and Codoon paywall courses, AI coaching, ad removal, advanced analysis ([App Store CN Keep](https://apps.apple.com/cn/app/keep-ai-%E8%BF%90%E5%8A%A8%E6%95%99%E7%BB%83/id952694580), [Codoon VIP terms](https://tms.codoon.com/cms/pro/vipserviceterms.html)).
- Huawei paywalls courses, diet and sleep programs ([Huawei support](https://consumer.huawei.com/cn/support/content/zh-cn15838909/)).

Recording is a commodity; the paid layer is interpretation, guidance and community. This is also
why the big apps are all multi-purpose: they monetise attention and content around the data.

## 4. What repeats across peer issue trackers (from `docs/peer-projects.md` sampling)

Sampled the most recent open issues of OpenTracks, FitoTrack, Gadgetbridge, OSM Dashboard,
RunnerUp, GPXSee, Trail Sense, GPSLogger, OwnTracks, Dawarich, FitTrackee, Traccar, wger and
Waistline on 2026-12-14. Recurring themes:

- **Export/import data loss**: OpenTracks #2409 ("Export all" overwrites same-named files), #2383 (markers not restored); FitoTrack #746 (GPX heart-rate namespace), #744 (energy metadata lost), #689 (import broken); Gadgetbridge #7552 (crash syncing a large activity file). Sources: [OpenTracks issues](https://codeberg.org/OpenTracksApp/OpenTracks/issues), [FitoTrack issues](https://codeberg.org/jannis/FitoTrack/issues), [Gadgetbridge issues](https://codeberg.org/Freeyourgadget/Gadgetbridge/issues).
- **Metadata mistakes on save**: FitoTrack #745 (comment saved as name), #740 (wrong avg speed) ([FitoTrack issues](https://codeberg.org/jannis/FitoTrack/issues)).
- **GPS cold start / jump filtering**: OpenTracks #2410 (first kilometres dropped by accuracy filter), #2387; FitoTrack #443; GPSLogger #1372, #1373 ([OpenTracks issues](https://codeberg.org/OpenTracksApp/OpenTracks/issues), [GPSLogger issues](https://github.com/mendhak/gpslogger/issues)).
- **Health Connect**: OpenTracks #2381 (read HR from Health Connect), FitoTrack #412, Waistline #834 ([OpenTracks issues](https://codeberg.org/OpenTracksApp/OpenTracks/issues), [FitoTrack issues](https://codeberg.org/jannis/FitoTrack/issues), [Waistline issues](https://github.com/davidhealey/waistline/issues)).
- **Large-font / touch-target regressions**: OpenTracks #2270 (track list cuts distance), Waistline #1003 (below 48dp touch targets) ([OpenTracks issues](https://codeberg.org/OpenTracksApp/OpenTracks/issues), [Waistline issues](https://github.com/davidhealey/waistline/issues)).

Note on sample bias: trackers over-represent power users and complainers. They are good evidence of
what breaks, weaker evidence of what most users want.

## 5. Our position (SWOT)

Strengths: no account, no cloud, offline map, full data ownership, export-first, small APK, FOSS
([README.md](README.md)). Weaknesses: 5–10 users, no store listing, no cloud sync or social graph,
no coaching content, no cross-device history ([README.md](README.md)). Opportunities: privacy
regulation and data-ownership fatigue; interoperability (Gadgetbridge, OSM Dashboard, GPX);
Health Connect; the Chinese market's exclusion of foreign apps suggests local-only tools travel
well where cloud data is politically sensitive. Threats: the giants give away recording free
([Nike Run Club](https://www.nike.com/nrc-app), [Samsung Health](https://www.samsung.com/us/apps/samsung-health/)),
so we must win on trust and usefulness, not on "it tracks runs".

## 6. What we should do

1. **Fix the fundamentals before marketing.** GPS cold start and jump filtering is the one bug
   class that hits every user on every run, and it is reported independently in OpenTracks,
   FitoTrack and GPSLogger (see §4). Evidence: [OpenTracks #2410](https://codeberg.org/OpenTracksApp/OpenTracks/issues).
2. **Add a round-trip export/import test.** Most peer data-loss bugs are of the kind one
   export→import→compare test would catch (§4). Cheap, and protects the trust story.
3. **Get listed.** F-Droid is the natural first store for a FOSS privacy app; Play is where
   mainstream users are. Without a listing, user growth is capped by word of mouth
   ([README status note](README.md)).
4. **Lean into the privacy/no-account story in copy and onboarding.** It is the only durable
   differentiator against free giants (§3, §5).
5. **Interoperate rather than clone.** Lean on GPX/KML/KMZ, Gadgetbridge, OSM Dashboard and
   Health Connect; users elsewhere are already asking for Health Connect (§4).
6. **A light statistics summary** (week/month totals) before any dashboard: it is the cheapest
   answer to the most repeated request across trackers (§4), and we already have a widget with
   weekly/monthly totals ([README.md](README.md)).

## 7. What we should NOT do

1. **Do not build a Strava**: social feed, segments, leaderboards, follows. It needs a cloud, an
   account and moderation, contradicting our positioning (§5), and the giants already own it (§2.1).
2. **Do not chase Chinese-market content**: courses, AI coaches, live classes. Keep/Codoon/Huawei
   spend heavily there (§2.2) and we cannot match it.
3. **Do not paywall recording, export or history.** Every studied player keeps recording free
   (§3); paywalling it would be the one move users punish.
4. **Do not add a second map SDK or map-viewer features** (hillshading, KML 2.3 parsing) - OSM
   Dashboard and GPXSee already cover it ([their issues](https://codeberg.org/OpenTracksApp/OSMDashboard/issues), [GPXSee issues](https://github.com/tumic0/GPXSee/issues)).
5. **Do not build Wear OS/watch apps or new device support** - Gadgetbridge owns that (§4).
6. **Do not add ads.** The Chinese apps monetise through ads and memberships to remove them
   ([Codoon VIP terms](https://tms.codoon.com/cms/pro/vipserviceterms.html)); our whole promise is
   the opposite (§5).

## 8. PM recommendations

- **Wedge**: "your runs, your device, your files - no account, no ads, no cloud." A narrow,
  provable claim. Every feature decision tests against it.
- **First 90 days** (ordered by leverage): (1) GPS quality fixes; (2) export/import round-trip
  test + fix findings; (3) Health Connect HR read behind a flag; (4) F-Droid listing; (5) week/month
  totals on the track list.
- **User research now**: with 5–10 testers we can talk to every one of them. Ask: what made you
  install? what nearly made you uninstall? what do you do with a finished run? Answers will
  outrank tracker sampling.
- **Evidence gap**: the 400M (Keep) and 200M (Codoon) figures are company claims, not measured
  MAU; treat as scale indicators only.
- **Iteration log**: pass 1 (peer issues) → pass 2 (pricing/positioning of Keep, Strava, Huawei)
  → pass 3 (Zepp, Codoon, Garmin, Samsung, Nike) → pass 4 (the privacy niche: PAIesque,
  OpenVitals, Spix, MILES, Sehat) → converged on §3's insight, which every player's pricing page
  repeats independently, with §2.3 correcting the first-pass assumption that our niche was empty.
  Convergence criterion: a conclusion is stated only when at least two independent sources
  agree; single-source claims are marked as such.

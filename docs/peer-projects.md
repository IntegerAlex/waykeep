# Peer projects: where to look for issues and fixes

**Rule: understand the users' concern first, then fix it in our project only if it is
relevant.** Another project's bug is a hint, not a mandate. Reproduce it or reason about it
in our code before changing anything.

## Search order when investigating a bug

1. Our tracker: <https://github.com/IntegerAlex/waykeep/issues>
2. Upstream OpenTracks (authoritative for inherited code):
   <https://codeberg.org/OpenTracksApp/OpenTracks/issues>
3. Direct peers: FitoTrack, RunnerUp
4. Interop partners: Gadgetbridge, OSM Dashboard, GPXSee
5. Adjacent trackers: Trail Sense, GPSLogger, OwnTracks, Dawarich, FitTrackee, Traccar,
   wger, Waistline

State in the commit body which trackers were searched and what was found (or that nothing
matched).

## Our project and upstream

| Project | Repo | Issues | Other |
|---|---|---|---|
| Waykeep (us) | https://github.com/IntegerAlex/waykeep | https://github.com/IntegerAlex/waykeep/issues | |
| OpenTracks (upstream) | https://codeberg.org/OpenTracksApp/OpenTracks | https://codeberg.org/OpenTracksApp/OpenTracks/issues | https://opentracksapp.com |

## Direct peers (same job: Android GPS fitness tracking)

| Project | Repo | Issues | Listing |
|---|---|---|---|
| FitoTrack | https://codeberg.org/jannis/FitoTrack | https://codeberg.org/jannis/FitoTrack/issues | https://f-droid.org/packages/de.tadris.fitness/ |
| RunnerUp | https://github.com/jonasoreland/runnerup | https://github.com/jonasoreland/runnerup/issues | https://f-droid.org/packages/org.runnerup.free/ |

## Interop partners (bugs live at the boundary)

| Project | Repo | Issues | Forum / listing |
|---|---|---|---|
| Gadgetbridge | https://codeberg.org/Freeyourgadget/Gadgetbridge | https://codeberg.org/Freeyourgadget/Gadgetbridge/issues | Matrix: https://matrix.to/#/#gadgetbridge:matrix.org · https://gadgetbridge.org · https://f-droid.org/packages/nodomain.freeyourgadget.gadgetbridge/ |
| OSM Dashboard for OpenTracks | https://codeberg.org/OpenTracksApp/OSMDashboard | https://codeberg.org/OpenTracksApp/OSMDashboard/issues | https://f-droid.org/packages/de.storchp.opentracks.osmplugin/ |
| GPXSee (desktop GPX viewer) | https://github.com/tumic0/GPXSee | https://github.com/tumic0/GPXSee/issues | |

## Adjacent projects (different job, useful ideas)

| Project | Repo | Issues |
|---|---|---|
| Trail Sense | https://github.com/kylecorry31/Trail-Sense | https://github.com/kylecorry31/Trail-Sense/issues |
| GPSLogger | https://github.com/mendhak/gpslogger | https://github.com/mendhak/gpslogger/issues |
| OwnTracks Android | https://github.com/owntracks/android | https://github.com/owntracks/android/issues |
| Dawarich (self-hosted location history) | https://github.com/Freika/dawarich | https://github.com/Freika/dawarich/issues |
| FitTrackee (self-hosted activity tracker) | https://github.com/SamR1/FitTrackee | https://github.com/SamR1/FitTrackee/issues |
| Traccar (GPS server) | https://github.com/traccar/traccar | https://github.com/traccar/traccar/issues |
| wger (workout manager) | https://github.com/wger-project/wger | https://github.com/wger-project/wger/issues |
| Waistline (weight tracking) | https://github.com/davidhealey/waistline | https://github.com/davidhealey/waistline/issues |

## Ground rules

- Read the user reports, not just the maintainer's fix: the symptom is the requirement.
- Check whether the same code path exists here before copying a fix; our fork differs.
- If upstream has an **open** issue, align with the maintainers' discussion before inventing
  a fix.
- Check the peer's license before copying code. Several peers are GPL/AGPL; parts of our
  tree are Apache-2.0. Reuse the idea, not the code.

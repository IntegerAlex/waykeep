# <img src="drawable-svg/LOGO.svg" alt="Waykeep logo" height="40"></img> Waykeep: a sport tracker

_Waykeep_ is a privacy-respecting sport tracker for Android. It is a fork of [_OpenTracks_](https://codeberg.org/OpenTracksApp/OpenTracks).

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Source: GitHub](https://img.shields.io/badge/source-IntegerAlex%2Fwaykeep-black.svg)](https://github.com/IntegerAlex/waykeep)

> **Status:** under active development. Distributed as signed APKs from [GitHub releases](https://github.com/IntegerAlex/waykeep/releases) (current: v1.5.0); no F-Droid listing.
> Build from source: `./gradlew :assembleIrreproducibleDebug`
> (flavor names in [`AGENTS.md`](AGENTS.md)).
> Bug reports and feature requests belong in the [Waykeep issue tracker](https://github.com/IntegerAlex/waykeep/issues).

<table>
  <tr>
    <td align="center"><a href="screenshots-marketing/15-map.png"><img src="screenshots-marketing/15-map.png" width="300" alt="Real marathon route on the offline map"></a><br><sub><b>Real routes, offline maps</b></sub></td>
    <td align="center"><a href="screenshots-marketing/15-share-sheet.png"><img src="screenshots-marketing/15-share-sheet.png" width="300" alt="Share sheet with the card preview"></a><br><sub><b>Share-ready stats</b></sub></td>
  </tr>
</table>

## Features

* **Tracking** with voice announcements, markers, and photos. Recording starts only after a fresh GNSS fix; Pause/Start and Stop use state-first bottom bars with a hold-to-stop gesture
* **Offline-capable in-app map** (CyclOSM by default, HOT and minimal canvas alternatives, via [osmdroid](https://github.com/osmdroid/osmdroid)); viewed tiles are cached
* **Activity feed** with generated route thumbnails, stats, personal bests, monthly recap, and a private mood/photo memory strip
* **Home-screen stats widget** (weekly/monthly totals)
* **Export** as KMZ 2.3 (incl. photos), KML 2.3, or GPX 1.1, manually or automatically after each recording; share cards carry the Waykeep mark, let you pick which stats appear, and come in portrait, square or story over light, dark, transparent or map backdrops
* **Altitude** gain/loss via barometer or BLE; **Bluetooth LE sensors** (HR, speed, cadence, power) — [tested sensors](README_TESTED_SENSORS.md)
* **Gadgetbridge** integration for live stats on wearables
* **One identity** across the launcher icon, splash, toolbar, About screen and recording notification; settings searchable from the current screen

## Screenshots

<table>
  <tr>
    <td align="center"><img src="screenshots-marketing/15-home.png" width="220" alt="Activity feed"><br><sub><b>Activity feed</b></sub></td>
    <td align="center"><img src="screenshots-marketing/15-track-stats.png" width="220" alt="Track statistics"><br><sub><b>Track statistics</b></sub></td>
    <td align="center"><img src="screenshots-marketing/15-chart.png" width="220" alt="Interactive chart"><br><sub><b>Interactive charts</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots-marketing/15-map.png" width="220" alt="Offline map"><br><sub><b>Offline map</b></sub></td>
    <td align="center"><img src="screenshots-marketing/15-share-sheet.png" width="220" alt="Share sheet"><br><sub><b>Share editor</b></sub></td>
    <td align="center"><img src="screenshots-marketing/15-share-stats.png" width="220" alt="Stats picker dialog"><br><sub><b>Pick your stats</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots-marketing/15-monthly-recap.png" width="220" alt="Monthly recap"><br><sub><b>Monthly recap</b></sub></td>
    <td align="center"><img src="screenshots-marketing/15-settings.png" width="220" alt="Settings"><br><sub><b>Settings</b></sub></td>
    <td></td>
  </tr>
</table>

Screenshots use two public-domain (CC0) half-marathon GPX courses from [kekomat/marathon-gpx-dataset](https://github.com/kekomat/marathon-gpx-dataset); no personal recordings are shown.

## Privacy

No accounts, no ads, no analytics, no Google Play Services. Network is used only to fetch map tiles; nothing personal is uploaded.

**Permissions:** GPS (location), Internet (map tiles only), Bluetooth (optional sensors), foreground service (background recording).

## API & data

* **Public API** for start/stop/marker intents (disabled by default) and a **Dashboard API** for live external dashboards — details in [README_API.md](README_API.md).
* **Backup:** everything lives in app-internal storage; exporting one KMZ backs up all tracks and photos portably.

## History

A 2026 fork of [OpenTracks](https://codeberg.org/OpenTracksApp/OpenTracks) (itself from Google's discontinued _My Tracks_). Waykeep adds the in-app map, activity feed, widget, and brand, keeping the privacy posture. Upstream issues live on [Codeberg](https://codeberg.org/OpenTracksApp/OpenTracks/issues).

## License

Free software under [GPLv3](https://www.gnu.org/licenses/gpl-3.0.html); upstream-derived parts remain Apache 2.0. See [LICENSE](LICENSE), [LICENSE-APACHE-2.0](LICENSE-APACHE-2.0), [NOTICE](NOTICE), [RELICENSING.md](RELICENSING.md).

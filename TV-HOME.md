# Kanishk's TV Home — Preview Mode

A personal fork of [CleanYourTV](https://github.com/Gathin23/cleanyourtv) (public fork of
`Gathin23/cleanyourtv`, MIT). Upstream's launcher stays intact underneath — this fork adds an
integrated **Preview Mode home**: instead of a fixed app grid, Home shows the selected dock app's
own preview shelf (spotlight card + one poster per remaining dock tile) with a per-app
Continue watching tab, ambient glow, and a dashboard screensaver.

Everything was built and tested on a **TCL 55QM51L** (G10 board, Google TV 14 / Android 14,
arm64) running launcher **3.8** (`versionCode 17`, package `com.gathin.tvhome`). Other TVs should
work where their apps publish Android's standard TV preview / watch-next rows.

> Nothing here needs a key, a server, or an account. Weather, AQI and photo credits are fetched
> from public Open-Meteo / Unsplash endpoints; preview rows come from the TV's own apps.

## Screenshots

| Preview Mode home (Netflix selected) | Dock tile focused |
|---|---|
| ![Preview Mode home](docs/tv-home/home-preview.jpg) | ![Dock focus](docs/tv-home/dock-focus.jpg) |

| App grid (Down from the dock) | Grid bottom row |
|---|---|
| ![App grid](docs/tv-home/app-grid.jpg) | ![App grid bottom](docs/tv-home/app-grid-bottom.jpg) |

| Dashboard screensaver | Stitch master design |
|---|---|
| ![Screensaver dashboard](docs/tv-home/screensaver-dashboard.jpg) | ![Stitch master design](docs/tv-home/stitch-master-design.jpg) |

The last image is the editable master design in Google Stitch (*Kanishk TV Home — Preview Mode →
CleanYourTV - Master TV Home (Polished)*). The launcher implements the same tokens: 960 × 540 dp
layout at 2×, tabs/cards/dock aligned to the dock tile grid (x 90–870), 252 × 160 spotlight,
120 × 160 posters with 12 dp gaps, 892 × 90 dock pill with six 120 × 60 tiles.

## What's new in this fork

**Preview Mode home** — the launcher's Home is replaced by a shelf that belongs to whichever
dock app is highlighted:

- **Header stays simple.** Small uppercase weather line, large time, vertical divider, date. Three
  outline circle buttons top-right: Inputs, Settings, App library.
- **Content belongs to the focused app.** Tabs are `Continue watching` · `Recommended` ·
  `Trending` (single-channel apps) or the app's own channel names (e.g. YouTube: `Recommended`,
  `Trending`, `Free movies`, `Music`, `Subscriptions`), plus a `Netflix · 13` style source label.
  Move the dock focus to another app and the whole shelf, count, ambient glow and labels switch
  with it. Apps with no preview channels show `No previews available — Open <app> to browse`.
- **Spotlight + posters.** First item in the tab is a 252 × 160 landscape key art with a 2 px
  `#59C1FF` focus ring, title and a one-line caption; the next four items are 120 × 160 portrait
  posters, one per remaining dock tile, with a reserved two-line title area.
- **Per-app Continue watching.** Merges Android's `WatchNextPrograms` with on-TV media-session
  history (90-day window, ignores ≥95 % finished), grouped per package, capped at 8 rows. Each card
  carries a cyan progress line and `[S1 E2 · ]Resume · 34m left · Netflix` style metadata. Tapping
  a row opens it in the originating app through a package-bound deep link; history-only rows fall
  back to the app launch intent (and YouTube history opens a YouTube search).
- **Ambient background.** Navy base (`#07091C` → `#060818`) with a soft radial glow that takes the
  selected app's ambient colour (Netflix red, Prime blue, YouTube red), animated ~300 ms. No
  wallpaper, no glass panels.
- **The old Home is still there.** Down from the dock hides the shelf and reveals the normal
  CleanYourTV app grid untouched; Back returns to Preview Mode. Down from the top utility circles
  hides tabs/cards and leaves just status + background + dock.
- **Recent pill (legacy Home).** Top-bar `Recent` pill (in place of the Wi-Fi pill) opens a
  dropdown with up to 8 Continue watching rows (poster, title, app) directly under the bar.
- **Dashboard screensaver.** The idle clock and system screensaver both render a dashboard:
  weather + air quality (Open-Meteo), an analog clock with date, and a rotating Unsplash photo
  panel. Self-contained, no images are drawn over the launcher's own home.

## How it works

| File | Role |
|---|---|
| `launcher/.../HomePreviewShelf.java` | The shelf view: tabs, spotlight, posters, dock tiles, empty state, focus map (tabs / content / dock / utility / grid), weather fetch, ambient tint, key handling. |
| `PreviewModels.java`, `TvPreviewRepository.java` | Reads `TvContract.Channels` + `TvContract.PreviewPrograms` (explicit projections, 40 channels / 400 programs cap) and groups them per package with channel titles. |
| `PosterLoader.java`, `PrivateAddress.java` | Poster downloader: pinned-IP HTTPS `SSLSocket`, public-address check (blocks private ranges), bounded redirects, 4 MiB cap, 8 MB `LruCache`, RGB_565. Accepts `application/octet-stream` only when the body decodes as an image (Netflix/Prime CDNs). |
| `PreviewLogic.java` | Safe deep-link validation: http/https/intent/youtube/vnd.youtube only, `setPackage`, resolved activity must equal the publisher; strips component/selector/clipData. |
| `WatchNextRepository.java`, `WatchNextItem.java` | `WatchNextPrograms` query (100-row cap) grouped per package. |
| `ContinueHistory.java`, `NowPlayingListener.java` | Local media-session history (30 s of playback, SharedPreferences, ≤50 entries) merged into Continue watching, deduped against Watch Next. |
| `ContinueWatchingAdapter.java`, `continue_popup*.xml`, `continue_watching_*.xml`, `recent_*.xml` | Recent-pill dropdown (Continue watching list) for the legacy Home. |
| `DashboardScene.java`, `DreamClockView.java`, `dream_dashboard.xml`, `ClockDream.java`, `ClockActivity.java` | Idle clock + screensaver dashboard (weather, AQI, analog clock, Unsplash panel). |
| `MainActivity.java`, `activity_main.xml`, `strings.xml`, `QuickSettingsActivity.java` | Preview-mode hooks, key routing, Recent pill + popup, ambient colours, quick-settings rows (Bluetooth, Sound, Device info). |

Permissions added in the manifest:

- `READ_TV_LISTINGS` — preview channels + watch-next rows (normal signature-permission grantable via adb).
- `INTERNET` — posters, weather, Unsplash.
- A `NotificationListenerService` (`NowPlayingListener`) — bound only to read media-session metadata for YouTube-style apps that publish no watch-next rows. Nothing else is read.

## Adopt it

```bash
# 1. Clone and build the launcher (JDK 17 + Android SDK 34)
git clone https://github.com/kanishk-sachdeva/cleanyourtv.git
cd cleanyourtv/launcher
./gradlew --no-daemon assembleRelease
# -> app/build/outputs/apk/release/app-release.apk
# On arm64 hosts without aapt2, pass -Pandroid.aapt2FromMavenOverride=/usr/bin/aapt2 on the command line;
# do not commit it to gradle.properties.

# 2. Install over adb (TV in the same network, debugging enabled)
adb connect <tv-ip>:5555
adb install -r app/build/outputs/apk/release/app-release.apk

# 3. Grant access to preview rows + media-session history
adb shell pm grant com.gathin.tvhome android.permission.READ_TV_LISTINGS
adb shell cmd notification allow_listener com.gathin.tvhome/.NowPlayingListener

# 4. (Optional) make it the Home, only after reading upstream's quick start
adb shell cmd package set-home-activity --user 0 com.gathin.tvhome/.MainActivity
```

Theme/config that matches the screenshots (upstream theme `config.json`, e.g. `themes/aerial`):

```json
{
  "columns": 6,
  "dock_apps": [
    "com.netflix.ninja",
    "com.amazon.amazonvideo.livingroom",
    "com.google.android.youtube.tv",
    "ca.bellmedia.cravetv",
    "in.startv.hotstar",
    "com.sonyliv"
  ],
  "show_network_pill": false,
  "icon_only_buttons": true,
  "icon_only_inputs": true,
  "home_idle_clock_minutes": 0
}
```

`show_network_pill: false` is what frees the slot for the Recent pill. Push the theme with
upstream's `tools/theme.sh <folder>` (it restarts Home). For the Home swap, stock-launcher
handling and the one-line restore, follow the fork's upstream [README](README.md) — that part is
unchanged.

Without `READ_TV_LISTINGS` the launcher simply falls back to the normal Home grid. History-only
Continue watching rows still work with the permission absent, as long as the notification listener
is enabled.

### Adopt it on your TV — what you get and what you need

- **You get**: Preview Mode home + per-app Continue watching + Recent pill dropdown + dashboard
  screensaver.
- **Preview coverage depends on your TV's apps.** On this TCL (2026) Netflix, Prime Video, YouTube,
  Spotify, BrowseHere and Selected publish preview channels; Crave, JioHotstar and SonyLIV publish
  none and show the empty state. Apps that publish nothing can still be launched from the dock.
- **Watch Next rows** come from the apps too — Netflix and Prime Video publish them; for YouTube
  the launcher fills Continue watching from captured media-session history.
- **Weather / AQI** default to Brampton, Ontario (`DashboardScene.java` — change the `latitude` /
  `longitude` in `WEATHER_URL` and `AIR_URL` for your city), with `America/Toronto` as timezone.
- Tested on TCL G10 hardware; it should read the standard TV provider on any Google TV / Android TV
  device that grants `READ_TV_LISTINGS`. There may be per-TV quirks (TCL's stock launcher and
  `setupwraith` both have to be disabled for Home swaps — see upstream).

## Notes

- No keys, tokens, `.env` files or accounts are needed anywhere in this fork. `local.properties`
  and build outputs are gitignored upstream and are not committed here.
- The visuals follow the Stitch master design above; the launcher was written first and the design
  synced from the real Home screen (clock, weather line, tabs, tile grid).
- Forked from [Gathin23/cleanyourtv](https://github.com/Gathin23/cleanyourtv) under MIT — the
  `LICENSE`, upstream README and all other upstream content remain as they were; this file only
  documents what this fork adds.

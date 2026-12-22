# Kanishk's TV Home — Preview Mode

A 10-foot TV home screen built on top of **[CleanYourTV](https://github.com/Gathin23/cleanyourtv)**.
For the base launcher, install steps, themes and the one-line restore, see the master repo:
**[Gathin23/cleanyourtv](https://github.com/Gathin23/cleanyourtv)**.

This repo keeps the base and adds **Preview Mode** on top: Home shows the selected dock app's own
preview shelf (spotlight card + one poster per remaining dock tile) with a per-app Continue
watching tab, ambient glow, and a dashboard screensaver.

Built and tested on a **TCL 55QM51L** (G10 board, Google TV 14 / Android 14, arm64) running the
launcher at **3.8** (`versionCode 17`, package `com.gathin.tvhome`).

> Nothing here needs a key, a server, or an account. Weather, AQI and photos come from public
> Open-Meteo / Unsplash endpoints; preview rows come from the TV's own apps.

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

## What we add on top

**Preview Mode home** — Home becomes a shelf that belongs to whichever dock app is highlighted:

- **Header.** Small uppercase weather line, large time, vertical divider, date. Three outline
  circle buttons top-right: Inputs, Settings, App library.
- **Content belongs to the focused app.** Tabs are `Continue watching` · `Recommended` ·
  `Trending` (single-channel apps) or the app's own channel names (YouTube: `Recommended`,
  `Trending`, `Free movies`, `Music`, `Subscriptions`), plus a `Netflix · 13` style source label.
  Move dock focus to another app and the whole shelf, count, ambient glow and labels switch with
  it. Apps with no preview channels show `No previews available — Open <app> to browse`.
- **Spotlight + posters.** The first item of the tab is a 252 × 160 landscape key art with a 2 px
  `#59C1FF` focus ring, title and a one-line caption; the next four items are 120 × 160 portrait
  posters, one above each remaining dock tile, with a reserved two-line title area.
- **Per-app Continue watching.** Merges Android's `WatchNextPrograms` with on-TV media-session
  history (90-day window, ignores ≥95 % finished), grouped per package and capped at 8 rows. Each
  card carries a cyan progress line and `[S1 E2 · ]Resume · 34m left · Netflix` metadata. Tapping
  a row opens it in the originating app through a package-bound deep link; history-only rows fall
  back to the app launch intent (YouTube history opens a YouTube search).
- **Ambient background.** Navy base (`#07091C` → `#060818`) with a soft radial glow that takes the
  selected app's ambient colour (Netflix red, Prime blue, YouTube red), animated ~300 ms. No
  wallpaper, no glass panels.
- **The old Home is still there.** Down from the dock hides the shelf and reveals the normal
  CleanYourTV app grid untouched; Back returns to Preview Mode. Down from the top utility circles
  hides tabs/cards and leaves just status + background + dock.
- **Recent pill (classic Home).** The top-bar `Recent` pill (in place of the Wi-Fi pill) opens a
  dropdown with up to 8 Continue watching rows (poster, title, app) under the bar.
- **Dashboard screensaver.** The idle clock and system screensaver both show a dashboard: weather
  + air quality (Open-Meteo), an analog clock with date, and a rotating Unsplash photo panel.

## How it works

| File | Role |
|---|---|
| `launcher/.../HomePreviewShelf.java` | The shelf view: tabs, spotlight, posters, dock tiles, empty state, focus map (tabs / content / dock / utility / grid), weather fetch, ambient tint, key handling. |
| `PreviewModels.java`, `TvPreviewRepository.java` | Reads `TvContract.Channels` + `TvContract.PreviewPrograms` (explicit projections, 40 channels / 400 programs cap), grouped per package with channel titles. |
| `PosterLoader.java`, `PrivateAddress.java` | Poster downloader: pinned-IP HTTPS `SSLSocket`, public-address check (blocks private ranges), bounded redirects, 4 MiB cap, 8 MB `LruCache`, RGB_565. Accepts `application/octet-stream` only when the body decodes as an image (Netflix/Prime CDNs). |
| `PreviewLogic.java` | Safe deep-link validation: http/https/intent/youtube/vnd.youtube only, `setPackage`, resolved activity must equal the publisher; strips component/selector/clipData. |
| `WatchNextRepository.java`, `WatchNextItem.java` | `WatchNextPrograms` query (100-row cap) grouped per package. |
| `ContinueHistory.java`, `NowPlayingListener.java` | Local media-session history (30 s of playback, SharedPreferences, ≤50 entries) merged into Continue watching, deduped against Watch Next. |
| `ContinueWatchingAdapter.java`, `continue_popup*.xml`, `continue_watching_*.xml`, `recent_*.xml` | Recent-pill dropdown (Continue watching list) for the classic Home. |
| `DashboardScene.java`, `DreamClockView.java`, `dream_dashboard.xml`, `ClockDream.java`, `ClockActivity.java` | Idle clock + screensaver dashboard (weather, AQI, analog clock, Unsplash panel). |
| `MainActivity.java`, `activity_main.xml`, `strings.xml`, `QuickSettingsActivity.java` | Preview-mode hooks, key routing, Recent pill + popup, ambient colours, quick-settings rows (Bluetooth, Sound, Device info). |

Permissions added in the manifest:

- `READ_TV_LISTINGS` — preview channels + watch-next rows (grantable via adb).
- `INTERNET` — posters, weather, Unsplash.
- A `NotificationListenerService` (`NowPlayingListener`) — bound only to read media-session metadata for apps that publish no watch-next rows. Nothing else is read.

## Adopt it

For the base launcher's own install + Home-swap steps (disabling the stock launcher, one-line
restore, theme pushing) follow the master repo's guide:
**[Gathin23/cleanyourtv → README](https://github.com/Gathin23/cleanyourtv#readme)**.
On top of that, to get what this repo adds:

```bash
# 1. Build the launcher (JDK 17 + Android SDK 34)
git clone https://github.com/kanishk-sachdeva/cleanyourtv.git
cd cleanyourtv/launcher
./gradlew --no-daemon assembleRelease
# -> app/build/outputs/apk/release/app-release.apk
# On arm64 hosts without aapt2, pass -Pandroid.aapt2FromMavenOverride=/usr/bin/aapt2 on the command
# line; do not commit it to gradle.properties.

# 2. Install over adb
adb connect <tv-ip>:5555
adb install -r app/build/outputs/apk/release/app-release.apk

# 3. Grant access to preview rows + media-session history
adb shell pm grant com.gathin.tvhome android.permission.READ_TV_LISTINGS
adb shell cmd notification allow_listener com.gathin.tvhome/.NowPlayingListener
```

Theme/config that matches the screenshots (add to the theme `config.json`):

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
CleanYourTV's `tools/theme.sh <folder>` (it restarts Home).

Without `READ_TV_LISTINGS` the launcher falls back to the normal Home grid; history-only Continue
watching rows still work as long as the notification listener is enabled.

### What you get and what you need

- **You get**: Preview Mode home + per-app Continue watching + Recent pill dropdown + dashboard
  screensaver.
- **Preview coverage depends on your TV's apps.** On this TCL, Netflix, Prime Video, YouTube,
  Spotify, BrowseHere and Selected publish preview channels; Crave, JioHotstar and SonyLIV publish
  none (empty state). Apps without previews still launch from the dock.
- **Watch Next rows** come from the apps too — Netflix and Prime Video publish them; for YouTube
  the launcher fills Continue watching from captured media-session history.
- **Weather / AQI** default to Brampton, Ontario (`DashboardScene.java` — change the `latitude` /
  `longitude` in `WEATHER_URL` and `AIR_URL` for your city), timezone `America/Toronto`.
- Tested on TCL G10 hardware. It reads the standard Android TV providers on any Google TV /
  Android TV device that grants `READ_TV_LISTINGS`; expect per-TV quirks (e.g. both the stock
  launcher and `setupwraith` have to be disabled for a Home swap — see the master repo).

## Notes

- No keys, tokens, `.env` files or accounts are needed anywhere in this repo. `local.properties`
  and build outputs are not committed.
- The visuals follow the Stitch master design above; the launcher was written first and the design
  synced from the real Home screen (clock, weather line, tabs, tile grid).
- Base project: **CleanYourTV** by Gathin23 (MIT) — <https://github.com/Gathin23/cleanyourtv>.

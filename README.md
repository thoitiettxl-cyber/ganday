# GanDay

**Save the places you want to go. Open the app anywhere and see what is nearest first. Follow one clean route — no backtracking, no wide detours.**

GanDay is a lightweight Android app for keeping a personal list of places (food, drinks, fun, or anything else), finding the closest ones from your current location, and planning a single sensible route through them.

<p align="center">
  <img src="docs/screenshots/home-dark.png" width="31%" alt="GanDay home list in dark mode">
  <img src="docs/screenshots/same-route.png" width="31%" alt="GanDay Same Route corridor with destination at the end">
  <img src="docs/screenshots/search-nearby.png" width="31%" alt="GanDay nearby search results for Chè with distances">
</p>

## Download

**[Download GanDay v1.3.2 APK](https://github.com/thoitiettxl-cyber/ganday/releases/download/v1.3.2/ganday-v1.3.2-release.apk)** · [Release notes](https://github.com/thoitiettxl-cyber/ganday/releases/tag/v1.3.2)

- Package: `com.ganday.app`
- Version: `1.3.2` (`versionCode 4`)
- Minimum Android: Android 13 (API 33)
- Target SDK: 36
- SHA-256: `1fdaac6c8079f10de58097ba6a139967f9e6e9339b6c2857e135a8cab87041ad`

```bash
adb install -r release/ganday-v1.3.2-release.apk
```

The release APK is signed with the same key as v1.0–v1.3.1, so installing it over an existing copy keeps saved places.

## Screenshots

All screenshots are from the release APK running on an Android emulator (1080 × 2400, 420 dpi).

### Home — nearest first

| Dark | Light |
| --- | --- |
| <img src="docs/screenshots/home-dark.png" width="420" alt="Home list in dark theme"> | <img src="docs/screenshots/home-light.png" width="420" alt="Home list in light theme"> |

The list is always ordered by distance from your current location. Each card shows the category, address, distance, and compass direction. Category chips and direction chips each live in a single horizontal row; the filter area collapses while you scroll so more places fit on screen.

### Same Route — one corridor, no wide turns

<img src="docs/screenshots/same-route.png" width="420" alt="Same Route corridor showing stops, alert width, and total distance">

Choose one destination, then turn on **Cùng tuyến** (Same Route). The app keeps places inside a corridor around the straight line from you to the destination:

`W = max(100 m, min(Wmax, 0.25 × D))`

- `D` = straight-line distance from you to the destination
- `Wmax` = slider value (default 0.7 km, range 0.2–3 km)
- Only places with `0 ≤ s ≤ D` and lateral offset `|w| ≤ W` are kept, sorted by distance along the route
- The screen shows the actual limit used, e.g. **“Lệch tối đa 100 m mỗi bên”**
- The destination is always pinned at the end of the list
- Each stop has a checkbox; unchecking a stop recalculates the total route distance live

This avoids the classic failure where a short trip to a destination 337 m away picks up a place 344 m sideways and turns an 821 m journey into a 2.4× detour.

### Add places — GPS-biased search, current location, links, and manual coordinates

<img src="docs/screenshots/add-current-location.png" width="420" alt="Add screen with the Send your current location button">

You can add a place in four ways:

1. **Paste or share a Google Maps link** — coordinates are extracted directly; short links are followed.
2. **Search by name** — search is biased to your current GPS location:
   - first searches within 50 km, then 300 km
   - if there is still no match, falls back only within the same country as your current location
   - results are sorted nearest-first and show **“Cách bạn …”** (distance from you)
   - searching a generic Vietnamese name such as *“Chè”* no longer jumps to a same-named town in Switzerland
3. **Tap “Gửi vị trí hiện tại của bạn”** — one-tap save for the place you are standing in:
   - requests a fresh high-accuracy location from the fused provider (no stale last-known shortcut)
   - reverse-geocodes the street/place name and address in Vietnamese
   - saves immediately with the exact GPS coordinates, then jumps the list to the new card at the top
   - ideal for discovering a great restaurant while out and wanting to remember it on the spot
4. **Enter coordinates manually** — both `10,77` and `10.77` are accepted, with separate error messages for latitude and longitude.

Link, search result, share intent, and manual entry go through an editable confirmation screen showing name, address, coordinates, source, and a **Xem trên Maps** (View on Maps) button before anything is saved. The current-location option saves directly in one tap.

### Place details and safe delete

| Details | Delete confirmation |
| --- | --- |
| <img src="docs/screenshots/details.png" width="420" alt="Place detail sheet with opaque background, directions, and actions"> | <img src="docs/screenshots/delete.png" width="420" alt="Delete confirmation dialog with opaque background"> |

Sheets and dialogs use an opaque surface so text behind them is never readable through the panel. The bottom sheet handle sits inside the sheet, and the bottom navigation bar does not overlap the **Sửa** (Edit) or **Xoá** (Delete) actions.

## Features

- **Nearest-first list** with distance and 8-direction compass display
- **Direction and category filters** in compact horizontal chip rows
- **Visited places** hidden by default; toggle **Hiện điểm đã đi** (Show visited) when needed
- **Same Route corridor** with live total distance and per-stop checkboxes
- **Google Maps hand-off**: motor navigation (`google.navigation:`), car, walking, and **Xem trên Maps**
- **Add/edit/delete places** with duplicate detection and undo snackbar for visited state
- **One-tap current location save**: high-accuracy GPS fix, reverse-geocoded address, jumps to the new place at the top of the list
- **Export/import JSON** through the Android file picker (on release builds, including R8)
- **Local-only storage** with Room; no account, no backend, no analytics
- **Vietnamese interface** with dark and light themes, glass effects, and a built-in help dialog (**Cách dùng**)
- **Friendly empty states and guidance**: first-run add button, search location status, and inline hints on every form

## Privacy and permissions

- Places, notes, visited state, and settings are stored locally on the device (Room + DataStore).
- The app has no server component and sends no analytics.
- Internet and location permissions are used for:
  - current location and distance/direction bearings
  - Android's system `Geocoder` as the first name-search provider
  - OpenStreetMap Nominatim as a fallback when the system geocoder has no answer
  - opening Google Maps for directions and map preview
- Location permission is requested at startup; the saved list remains available if permission is revoked.

## Build from source

Requirements:

- JDK 17+
- Android SDK with Platform 37 and Build Tools
- Gradle 9.4.1 (the Gradle wrapper is included)

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

The release APK is written to `app/build/outputs/apk/release/app-release.apk`.

Release signing reads these optional environment variables (if unset, the Android debug key is used for local builds):

```bash
export ORCA_ANDROID_KEYSTORE_PATH=/path/to/release.keystore
export ORCA_ANDROID_KEYSTORE_PASSWORD=...
export ORCA_ANDROID_KEY_ALIAS=...
export ORCA_ANDROID_KEY_PASSWORD=...
```

Verified for this release:

- `:app:testDebugUnitTest` — **89 tests, 0 failures**
- `:app:lintDebug` — **0 errors**
- `:app:assembleRelease` — R8 minification enabled, APK signed and verified with `apksigner`
- Release upgrade test: installed v1.2, saved a place through the UI, installed v1.3.1 with `adb install -r`, exported JSON before/after — same ID, coordinates, and fields; v1.3.2 installed in place over v1.3.1 kept all saved places
- Current-location test on emulator: one tap saved exact coordinates with source `CURRENT`, reverse-geocoded street name, and appeared at the top of the nearest-first list

## Tech stack

- Kotlin 2.4 + Jetpack Compose (BOM 2025.12.01) + Material 3
- Room for places, DataStore for settings
- Play Services Location (`FusedLocationProviderClient`): continuous high-accuracy updates, `getCurrentLocation(PRIORITY_HIGH_ACCURACY)` for one-tap current location, plus `LocationManager` last-known fallback for search biasing
- `miuix-blur` `0.9.4-rc01` for the liquid-glass navigation bar
- Vendored `Lens.kt` adapted from [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) (credit retained in source)
- Min SDK 33, target SDK 36, compile SDK 37

## Project layout

```text
app/src/main/java/com/ganday/app/
├── Geo.kt                 # haversine distance, bearings, corridor projection
├── Place.kt               # Room entity, DAO, JSON import/export, coordinate parsing
├── PlaceResolver.kt       # GPS-biased name search, URL parsing, Nominatim fallback
├── LocationProvider.kt    # fused updates, fresh high-accuracy fix, quick last-known fallback
├── MainActivity.kt        # app state, tabs, share intent, navigation intents
├── Screens.kt             # list, filters, add form, manual entry, settings
├── DetailSheet.kt         # place detail bottom sheet, travel modes, actions
├── Theme.kt               # dark/light color schemes and animated gradient background
├── LiquidGlassNavBar.kt   # glass bottom navigation bar
└── liquid/                # Lens.kt, CombinedBackdrop.kt, Vibrancy.kt
```

## Known limitations

- Verified on Android emulators (API 34 and API 36), not on physical hardware in this repository's test run.
- Name search requires a network connection; link-based adds with coordinates and manual coordinates work without search.
- The app hands off turn-by-turn navigation to Google Maps; it does not draw an offline map itself.
- Import merges by skipping duplicates; it does not delete or overwrite existing places.

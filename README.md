<p align="center">
  <img src="docs/icon.svg" width="96" alt="Win Launcher icon: three white tiles on blue">
</p>

<h1 align="center">Win Launcher</h1>

<p align="center">
  <b>A simple Windows Phone style home screen for Android.</b><br>
  Live tiles that flip, the turnstile animation, tiles that tilt under your finger and an accent colour of your choice.<br>
  No Shizuku, no root, no account, no ads, no tracking.
</p>

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-0050EF?style=flat-square&labelColor=1f1f1f">
  <img alt="Kotlin and Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-FA6800?style=flat-square&labelColor=1f1f1f">
  <img alt="Version" src="https://img.shields.io/badge/version-0.1.0-00ABA9?style=flat-square&labelColor=1f1f1f">
</p>

---

## What it is

Win Launcher brings back the Start screen of Windows Phone: a grid of flat tiles in one accent colour, an
alphabetical app list one swipe away, and the motion that made it feel alive. It is a normal Android launcher,
so it works on any phone with Android 8.0 or newer, without Shizuku, root or special setup.

It is built to stay simple: one Start screen, one app list, one personalise page.

## Features

### Start screen
- **Tiles in four sizes**: small, medium, wide and large, on a grid of **4 or 6 tiles per row**.
- **Edit mode**: hold a tile, then **drag** it to a new place, **resize** it or **unpin** it. Tap empty space to finish.
- Tiles **glide** to their new place after every change.
- Pin any app from the app list, plus two built-in tiles: **Clock** and **Battery**.

### Live tiles
Live tiles flip now and then to show more:
| Tile | Front | Back |
|---|---|---|
| Clock | Time, day and date | Next alarm |
| Battery | Charge level | Charging state and temperature |
| Calendar app | Today's date | Unread count |
| Clock app | App icon | Next alarm |
| Any app with notifications * | Icon and unread count | Newest message |
| The music app playing * | App icon | Song and artist |

\* Only after you allow notification access in personalise. That access is optional, and nothing leaves your phone.

### Animations
- **Turnstile**: when you open an app from a tile, the tiles swing away row by row, and swing back in when you return.
- **Tilt**: a tile leans toward the spot you press; pressing the middle makes it sink.
- **Flip**: live tiles turn over to show their other side.
- One switch turns the turnstile and tilt off.

### App list
- Every app in **alphabetical order**, under **letter boxes**.
- Tap a letter box for the **letter grid** and jump straight to any letter.
- **Search** by name, by any word in the name, or by **initials** (`gm` finds Google Maps). Press Go to open the first match.
- Hold an app for **pin to Start**, **app info** and **uninstall**.
- Work profile apps are listed too, marked "work".

### Personalise
- **20 accent colours**: lime, green, emerald, teal, cyan, cobalt, indigo, violet, pink, magenta, crimson, red,
  orange, amber, yellow, brown, olive, steel, mauve and taupe.
- **Background**: Dark (pure black, kind to OLED screens), Light, or **Photo**, where one picture of yours
  shows through all the tiles at once.
- **Tiles per row**: 4 or 6.
- **Tile corners**: square, as on Windows Phone, or rounded.
- **Tile icons**: white (the app's themed icon, like Windows Phone glyphs) or original colours.
- Switches for **live tiles** and **animations**.

### Type
The whole launcher uses **Selawik**, Microsoft's open-licensed font made to match Segoe UI, so headings and
numbers have the thin Metro look.

## What it does not do

Android lets a launcher draw its own screens, not change the system. Without Shizuku or root, no launcher can:
- replace the lock screen,
- hide the system navigation bar in other apps,
- switch Wi-Fi, Bluetooth or mobile data on and off by itself (Android only opens their panels),
- animate another app shrinking back into its tile when it closes.

Win Launcher keeps to what works on every phone.

## Install

1. Open **[Releases](../../releases)** and download `WinLauncher-v<version>.apk` on your phone.
2. Open it and allow your browser or file manager to install apps if Android asks.
3. Press Home and choose **Win Launcher**, or open it and tap **Make Win Launcher your home app**.

Every release is signed with the same key, so new versions install over the old one and keep your layout.

## Permissions and privacy

| Permission | Why |
|---|---|
| See all installed apps | A launcher lists every app. |
| Ask to uninstall apps | The "uninstall" item in the app list. Android still asks you first. |
| Notification access (optional, off until you allow it) | Unread counts, the newest message and the song playing on tiles. |

Win Launcher has **no internet permission**. It collects nothing and sends nothing. Your layout and settings stay
on the phone. A Start photo you pick is copied into the app's own storage and never leaves it.

## Build from source

Requirements: JDK 17 and the Android SDK (platform 37).

```sh
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

The APK is in `app/build/outputs/apk/release/`. Without a `keystore/key.properties` file the build signs with the
debug key.

Every push to `main` is built by GitHub Actions (`.github/workflows/build.yml`): unit tests, then a signed release
APK. A push with a new `versionName` in `app/build.gradle.kts` also creates the GitHub release `v<version>`,
with that version's notes from `CHANGELOG.md`.

### Project layout

| Path | What |
|---|---|
| `app/src/main/java/com/winlauncher/app/MainActivity.kt` | The Home activity: launching apps, photo picker, system screens |
| `.../data/Layout.kt` | Tile sizes and the grid packing (unit tested) |
| `.../data/Prefs.kt`, `LauncherState.kt` | Saved settings and layout, screen state |
| `.../core/AppRepository.kt` | Installed apps, icons, launching, first layout |
| `.../core/LiveInfo.kt` | Battery, next alarm, song playing |
| `.../service/WinNotificationListener.kt` | Optional notification reader for live tiles |
| `.../ui/StartScreen.kt` | Tiles, live faces, flip, tilt, turnstile, edit mode |
| `.../ui/AppListScreen.kt` | App list, search, letter grid |
| `.../ui/PersonaliseScreen.kt` | Settings page and font licence |

## Roadmap

- Folders on Start
- Android widgets as tiles
- More built-in live tiles (weather, steps, photos)
- Icon packs
- Backup and restore of the layout
- In-app updates

## Credits

- **Selawik** font by Microsoft, under the [SIL Open Font License 1.1](app/src/main/assets/licenses/Selawik-OFL.txt).
- Inspired by the Windows Phone Start screen. Win Launcher is an independent project and is not made by,
  endorsed by or connected with Microsoft. Windows Phone is a trademark of Microsoft Corporation.

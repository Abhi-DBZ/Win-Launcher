<p align="center">
  <img src="docs/icon.svg" width="96" alt="Win Launcher icon: three white tiles on blue">
</p>

<h1 align="center">Win Launcher</h1>

<p align="center">
  <b>A simple Windows Phone style home screen for Android.</b><br>
  Live tiles that flip, the turnstile animation, tiles that tilt under your finger and an accent colour of your choice.<br>
  Icon packs, live weather, a photos tile and message previews. No Shizuku, no root, no account, no ads, no tracking.
</p>

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-0050EF?style=flat-square&labelColor=1f1f1f">
  <img alt="Kotlin and Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-FA6800?style=flat-square&labelColor=1f1f1f">
  <img alt="Version" src="https://img.shields.io/badge/version-0.2.1-00ABA9?style=flat-square&labelColor=1f1f1f">
</p>

---

## What it is

Win Launcher brings back the Start screen of Windows Phone: a grid of flat tiles in one accent colour, an
alphabetical app list one swipe away, and the motion that made it feel alive. It is a normal Android launcher,
so it works on any phone with Android 8.0 or newer, without Shizuku, root or special setup.

It is built to stay simple: one Start screen, one app list, one personalise page. On first start a short guide
walks through the colours, the gestures and the optional live-tile permissions.

## Features

### Start screen
- **Tiles in four sizes**: small, medium, wide and large, on a grid of **4 or 6 tiles per row**.
- **Edit mode**: hold a tile, then **drag** it to a new place, **resize** it or **unpin** it. Tap empty space to finish.
- Tiles **glide** to their new place after every change.
- Pin any app from the app list, plus built-in tiles: **Clock**, **Weather**, **Photos**, **People**, **Battery**, **Steps** and **Storage**.
- **Edit any tile or app**: its name, its icon (from an icon pack), its **icon size**, its tile colour and its name
  colour, and whether it is **live**. Hold a tile and tap the pencil, or hold the app in the app list.
- **Folders**: in edit mode, drag one app tile onto another to make a folder; drop more apps on it to add them. The
  folder tile shows small icons of the apps inside and their unread total. Tap it to open, hold an app inside to take
  it out, tap the pencil to rename or recolour it. Unpinning a folder puts its apps back on Start.
- **People tile**: favourite contacts' photos (or initials). Tap someone for their contact card, to call, message or
  WhatsApp them. Adding people uses Android's contact picker; contacts access is asked only for the photos.
- **Double-tap to lock** (optional): double-tap empty space on Start to turn the screen off.

### Live tiles
Live tiles flip now and then to show more:
| Tile | Front | Back |
|---|---|---|
| Clock | Time, day and date | Next alarm |
| Weather | Temperature, place, conditions, high and low; a large tile adds the next three days | (stays still) |
| Photos | Your pictures, cross-fading; a slow zoom is optional | |
| People | Favourite contacts' photos | |
| Folder | Small icons of the apps inside, unread total | |
| Battery | Charge level and charging state; opens the Battery page of Settings | (stays still) |
| Steps ** | Steps today | Progress to 8,000 |
| Storage | Free space | Used and total |
| Calendar app | Today's date | Next event ** |
| Clock app | App icon | Next alarm |
| Messages, WhatsApp, mail, any app with notifications * | Icon, unread count and a preview of the newest message | The newest message in full |
| The music app playing * | App icon | Song and artist |

\* Only after you allow notification access. That access is optional, and nothing leaves your phone.<br>
\*\* Only after you allow activity (steps) or calendar access. Both are optional.

**Weather** uses [Open-Meteo](https://open-meteo.com) (free, no account). Pick a city in personalise, or allow your
approximate location. Only the place is sent; the forecast refreshes at most every 30 minutes, and only while a
weather tile is on Start. Celsius or Fahrenheit.

**Photos**: pick up to 10 pictures with Android's photo picker (no storage permission). They are scaled down and
copied into the app; the tile fades from one to the next every few seconds. "Moving photos" in personalise
adds a slow zoom (it redraws the tile constantly, so it is off by default).

Any single tile can be made still on its edit page: it then never flips, shows no message preview and (for photos)
does not change picture. The unread count stays.

**Battery**: live tiles flip, and photos change, only while Start is on screen. On another page, behind an app
or with the screen off, nothing animates and no timer runs. The step counter is read in batches.

### Animations
- **Turnstile**: when you open an app from a tile, the tiles swing away row by row, and swing back in when you return.
- **Tilt**: a tile leans toward the spot you press; pressing the middle makes it sink.
- **Flip**: live tiles turn over to show their other side.
- One switch turns the turnstile and tilt off.

### App list
- Every app in **alphabetical order**, under **letter boxes**.
- Tap a letter box for the **letter grid** and jump straight to any letter.
- **Search** by name, by any word in the name, or by **initials** (`gm` finds Google Maps). Press Go to open the first match.
- Hold an app for **pin to Start**, **edit**, **hide from app list**, **app info** and **uninstall**. Hidden apps
  still show up in search, and come back from personalise.
- Apps installed in the last week carry a **new** label until you open them.
- Work profile apps are listed too, marked "work".

### Personalise
- **20 accent colours**: lime, green, emerald, teal, cyan, cobalt, indigo, violet, pink, magenta, crimson, red,
  orange, amber, yellow, brown, olive, steel, mauve and taupe.
- **Background**: Dark (pure black, kind to OLED screens), Light, **Photo**, where one picture of yours
  shows through all the tiles at once, or **Wallpaper**, where the phone's own wallpaper (live ones too) shows
  through the tiles.
- **Tiles per row**: 4 or 6.
- **Tile corners**: square, as on Windows Phone, or rounded.
- **Tile icons**: white (the app's themed icon, like Windows Phone glyphs) or original colours.
- **Icon pack**: any pack made for Nova, ADW, Lawnchair and similar launchers. A white pack suits the Metro look.
  Apps the pack does not cover keep the tile icon style.
- **Per-app edits**: name, icon from any installed pack, tile colour and name colour; reset any time.
- **Weather**: city search or approximate location, Celsius or Fahrenheit.
- **Add a tile**: clock, weather, photos, people, battery, steps, storage.
- Switches for **live tiles**, **animations** and **double-tap to lock**, and **show the guide again**.
- **Hidden apps**: the list of apps hidden from the app list; tap one to show it again.
- **Backup**: save your layout, folders, names, colours, people and settings to a file you choose, and restore it
  later or on another phone. Pictures are not in the file.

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
| Internet | Only for the weather tile's forecast from Open-Meteo. |
| Approximate location (optional, asked only if you choose it) | Weather for where you are, instead of a city you picked. |
| Calendar (optional, asked only if you choose it) | The next event on the calendar tile. |
| Physical activity (optional, asked only if you pin the steps tile) | Reading the phone's step counter. |
| Notification access (optional, off until you allow it) | Unread counts, message previews and the song playing on tiles. |
| Contacts (optional, asked when you add someone to the people tile) | Only the photos of the people you picked. Names and calling work without it. |
| Screen lock, a device admin with only the "lock the screen" policy (optional, asked when you turn on double-tap to lock) | Turning the screen off. After such a lock Android asks for your PIN once instead of your fingerprint. Turn the switch off before uninstalling: Android does not uninstall an active device admin. |

Win Launcher collects nothing and has no analytics. The only thing that ever leaves the phone is the place for
the weather forecast (a city's coordinates, or your approximate location), and only while a weather tile is on
Start. Your layout, settings, messages and photos stay on the phone; pictures you pick are copied into the app's
own storage.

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
| `.../core/LiveInfo.kt` | Battery, next alarm, song playing, steps, storage, next event |
| `.../core/IconPacks.kt` | Reads Nova/ADW style icon packs (appfilter.xml, drawable.xml) |
| `.../core/Weather.kt` | Open-Meteo forecast and city search (parser unit tested) |
| `.../service/WinNotificationListener.kt` | Optional notification reader for live tiles |
| `.../ui/StartScreen.kt` | Tiles, live faces, flip, tilt, turnstile, edit mode |
| `.../ui/AppListScreen.kt` | App list, search, letter grid |
| `.../ui/PersonaliseScreen.kt` | Settings page and font licence |
| `.../ui/EditAppScreen.kt` | Per-app name, icon, tile colour and name colour; icon pack picker |
| `.../ui/WelcomeScreen.kt` | The first-run guide |
| `.../ui/Overlays.kt` | The open folder and the people page |
| `.../data/Backup.kt` | Backup file: every saved value with its type |
| `.../service/LockAdmin.kt` | The optional device admin used only for double-tap to lock |

## Roadmap

- Android widgets as tiles
- In-app updates

## Credits

- **Selawik** font by Microsoft, under the [SIL Open Font License 1.1](app/src/main/assets/licenses/Selawik-OFL.txt).
- Inspired by the Windows Phone Start screen. Win Launcher is an independent project and is not made by,
  endorsed by or connected with Microsoft. Windows Phone is a trademark of Microsoft Corporation.

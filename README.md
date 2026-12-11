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

It is built to stay simple: one Start screen, one app list, one Win Settings. On first start a short guide
walks through the colours, the gestures and the optional live-tile permissions.

## Features

### Start screen
- **Tiles in many sizes**: 1×1, 2×1, 3×1, 4×1, 1×2, 2×2, 2×3, 3×2, 4×2, 3×3, 4×3 and 4×4, on a grid of
  **4, 5 or 6 tiles per row**; with 5 or 6 per row also 5×2, 5×3, 5×4, 5×5, 6×2, 6×3, 6×4 and 6×6. In edit mode the
  resize button opens a size picker with every shape that fits drawn out: tap the one you want.
- **Tile settings on the edit page**: the pencil on a tile shows its own options too (pictures, people, place,
  step goal...), the same as its Win Settings page.
- **Photos tile**: up to 10 pictures; add more at any time, tap a thumbnail to take one off.
- **Widgets as tiles**: any app's widget, picked from the phone's widget list (add a tile > widget). Hold to move,
  resize or unpin.
- **Contact tiles**: one person per tile with their photo; tap for call, message, WhatsApp or their card.
- **Undo** for a few seconds after unpinning a tile or folder.
- **Live tile motion** per tile: flip, slide up or peek (on the tile's edit page).
- **Recent apps** row and search for **people** and **settings pages** in the app list.
- **Lock hidden apps** behind the phone's fingerprint, face or PIN.
- **Edit mode**: hold a tile, then **drag** it to a new place, **resize** it or **unpin** it. Tap empty space to finish.
  While you drag, the other tiles make room under your finger, and Start scrolls when you hold a tile near the top
  or bottom edge.
- **App shortcuts**: hold an app in the app list to see its shortcuts (a chat, a new note...). Tap one to open it,
  or pin it to Start as its own tile. Needs Win Launcher to be the home app.
- Tiles **glide** to their new place after every change.
- Pin any app from the app list, plus built-in tiles: **Win Settings**, **Clock**, **Weather**, **Photos**, **People**, **Battery**, **Steps** and **Storage**.
- **Space above the tiles** and **between tiles** to your taste.
- **Edit any tile or app**: its name, its icon (from an icon pack), its **icon size**, its tile colour and its name
  colour, and whether it is **live**. Hold a tile and tap the pencil, or hold the app in the app list.
- **Folders**: make one in Win Settings > add a tile > new folder (a name, small/medium/wide, and the apps), or put
  an app in a folder from its menu in the app list. The folder tile shows small icons of the apps inside and their
  unread total. Tap it and it opens right there on Start, under its row (the tiles below slide down), with the apps
  as small 1x1 tiles and a + tile to tick more apps. Edit (or holding an app) puts an x on each to take it out;
  rename changes the name or colour. Dragging a tile onto another only moves it. Unpinning a folder removes it.
- **People tile**: favourite contacts' photos (or initials). Tap someone for their contact card, to call, message or
  WhatsApp them. Adding people uses Android's contact picker; contacts access is asked only for the photos.
- **Double-tap to lock** (optional): double-tap empty space on Start to turn the screen off.
- **Reply from a tile** *: when the newest message on a medium or wide tile can be answered (WhatsApp, Messages,
  Telegram...), a small reply arrow sits in its bottom corner. Tap it and a reply box swings down right under the tile,
  with the message, a box for your answer, and send, dismiss and close. The keyboard comes up with it and Start
  slides up just enough to keep the box above the keys. The answer goes through the app's own notification reply,
  so the app does not open. On a small tile: hold it and tap the reply button in its free corner.

### Live tiles
Live tiles flip now and then to show more:
| Tile | Front | Back |
|---|---|---|
| Clock | Time, day and date | Next alarm |
| Weather | Temperature, place, conditions, high and low; a large tile adds the next three days | (stays still) |
| Photos | Your pictures, cross-fading; a slow zoom is optional | |
| People | Favourite contacts' photos | |
| Folder | Small icons of the apps inside, unread total | |
| Battery | Charge level and charging state; opens the battery app | (stays still) |
| Steps ** | Steps today | Progress to 8,000 |
| Storage | Free space | Used and total |
| Calendar app | Today's date | Next event ** |
| Clock app | App icon | Next alarm |
| Messages, WhatsApp, mail, any app with notifications * | Icon, unread count (messages, not chats; small tiles too) and a preview of the newest message | The newest message in full |
| A music app playing or paused * | Album art, song and artist, play/pause and next (previous on wide tiles) | |
| Music * | The song playing (any player) with its controls; opens the music page | |
| Notifications * | Unread total and the newest notification | The newest few, by app |
| Quick settings | Icon; opens the action center | |
| Notes | The newest note | |

\* Only after you allow notification access. That access is optional, and nothing leaves your phone.<br>
\*\* Only after you allow activity (steps) or calendar access. Both are optional.

**Weather** uses [Open-Meteo](https://open-meteo.com) (free, no account). Pick a city in Win Settings, or allow your
approximate location. Only the place is sent; the forecast refreshes at most every 30 minutes, and only while a
weather tile is on Start. Celsius or Fahrenheit.

**Photos**: pick up to 10 pictures with Android's photo picker (no storage permission). They are scaled down and
copied into the app; the tile fades from one to the next every few seconds. "Moving photos" in Win Settings
adds a slow zoom (it redraws the tile constantly, so it is off by default).

Any single tile can be made still on its edit page: it then never flips, shows no message preview and (for photos)
does not change picture. The unread count stays.

**Battery**: live tiles flip, and photos change, only while Start is on screen. On another page, behind an app
or with the screen off, nothing animates and no timer runs. The step counter is read in batches.

### Small apps behind the tiles
The weather, battery, steps, calendar, clock, storage, music, notifications, quick settings, notes, calculator and phone tiles open small apps inside Win Launcher, full screen in the Windows Phone
style: swipe between pivots, with an app bar of round buttons at the bottom. The tiles swing away as one opens and
swing back when you leave it.

| App | Pivots |
|---|---|
| Weather | now (feels like, humidity, wind, UV, rain chance, sunrise, sunset), hourly (24 h), daily (7 days) |
| Battery | now (level, charging, time to full or time left at this rate, current in mA and watts), details (temperature, health, voltage, type, cycles, capacity, charge left, power source), options (battery usage, battery saver, background apps, screen, tips) |
| Steps | today (against your goal, distance, calories, steps by hour), history (last 7 days and every recorded day) |
| Calendar | agenda (next 30 days), month; tap an event to open it, or add one |
| Clock | alarms (the next one; new alarm and the full list open your clock app), world (cities you add), timer (rings even with Win Launcher closed), stopwatch (laps) |
| Music * | now playing (big art, seek bar, previous/play/next), queue (tap a song to jump to it) |
| Action center * | pull Start down from the top (or tap the notifications or quick settings tile): time, date and battery; four quick settings, eight more under expand (flashlight switched directly, Wi-Fi, Bluetooth, rotation, mobile data, flight mode, quiet hours, location, battery saver, brightness, volume, settings); notifications by app, tap to open, dismiss one, or clear all |
| Storage | phone (free and used space, free up space, apps by size, files), memory |
| Notes | your notes; new, edit, delete; the newest shows on the tile |
| Phone | history (calls grouped by number, contact button), speed dial (starred contacts as tiles, people you call most); keypad and search in the app bar. Calls go straight to the phone's own call screen. Opened by your phone app's tile |
| Calculator | standard, scientific (deg/rad, sin, cos, tan, ln, log, √, powers, brackets, 1/x, n!, π, e), converter (length, weight, temperature, area, volume, speed, time, data, energy, angle) |

Each one can be turned off in Win Settings > applications. Off, the clock, storage, music and calculator tiles open
the phone's own app; the notifications, quick settings and notes tiles are hidden (notes are kept). The calendar app's own tile
opens the agenda; turn that off in Win Settings > applications > calendar.

Android shares only the next alarm with other apps, so the clock app cannot list or switch your alarms itself.
Wi-Fi, Bluetooth and the other switches can only be changed in Android's own panels, so those squares open them.

### Animations
- **Turnstile**: when you open an app from a tile, the tiles swing away row by row, and swing back in when you return.
- **Tilt**: a tile leans toward the spot you press; pressing the middle makes it sink.
- **Flip**: live tiles turn over to show their other side.
- One switch turns the turnstile and tilt off.

### App list
- Every app in **alphabetical order**, under **letter boxes**.
- **Letter scroller**: while the list scrolls, a letter square rides down the right edge showing the letter you are
  in. Hold it and drag to run through the whole list; it fades a second after scrolling stops.
- Tap a letter box for the **letter grid** and jump straight to any letter.
- **Search** by name, by any word in the name, or by **initials** (`gm` finds Google Maps). Press Go to open the first match.
- **Voice search**: tap the mic and say an app or what to look for; **search the web** sits at the end of the results.
- **Win Settings** is the first row of the list, like an app.
- **Pin several at once**: the select icon in the search box puts a check box on every app; tick them, then pin.
- Hold an app for **pin to Start**, **edit**, **hide from app list**, **app info** and **uninstall**. Hidden apps
  still show up in search, and come back from Win Settings.
- Apps installed in the last week carry a **new** label until you open them.
- Work profile apps are listed too, marked "work".

### Win Settings
Laid out like Windows Phone settings: open it from **the first row of the app list** or from its tile. Pages
swing in and out with the turnstile.

**system**
- **start+theme**: 40 accent colours, or any colour of your own from the colour picker; background Dark (pure black, kind to OLED screens), Light, **like phone** (follows the phone's
  dark theme), **Photo** (one picture of yours across all the tiles) or **Wallpaper** (the phone's own wallpaper,
  live ones too); with Photo or Wallpaper a **tile colour** slider goes from clear to solid accent.
- **tiles**: 4, 5 or 6 per row, space between tiles, space above the tiles, square or rounded corners, white or
  original-colour icons, any Nova/ADW/Lawnchair **icon pack**.
- **add a tile**: **new folder**, then an on/off switch for each built-in tile: Win Settings, clock, weather,
  music, notifications, quick settings, notes, calculator, photos, people, battery, steps, storage.
- **live tiles**: the live tiles switch and notification access. Live tiles rest in battery saver or under 15%.
- **gestures+animations**: turnstile and tilt, **refresh rate** (dynamic: fastest while you touch or scroll, then
  the phone's own rate so LTPO screens can drop low; always highest; phone decides), **double-tap to lock**.
- **permissions**: every permission Win Launcher can use in one place (home app, notification access, location,
  calendar, physical activity, contacts, notifications, install updates, screen lock), what each is for, whether it
  is allowed, and **allow all**. A link opens Win Launcher's page in Android settings to allow or take one back.
- **hidden apps** (every app listed as in the app list, with a check box to hide it), **backup** (save and restore to a file), **updates** (optional download on Wi-Fi), **home app**, **about**.

**applications**: weather (place and units), photos, people, steps (daily goal), calendar, clock, music,
notifications, quick settings, storage, notes (each with its on/off switch).

Per-tile edits (name, icon, icon size, colours, live or still) are on each tile: hold it and tap the pencil.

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
| Set an alarm | The clock app's "new alarm" button hands the alarm to your clock app. |
| Exact alarms | The timer rings on time even when Win Launcher is closed. |
| Notifications (optional, asked when you start a timer) | The timer's "time's up" alert, with your alarm sound. |
| Wi-Fi state | Quick settings shows whether Wi-Fi is on. |
| Network state | The updater's "download on Wi-Fi" checks that the phone is on Wi-Fi (an unmetered network). |
| Install apps (used only when you tap Install on the updates page) | Installing a new version of Win Launcher. Android asks you to confirm. |
| Contacts (optional, asked when you add someone to the people tile) | Only the photos of the people you picked. Names and calling work without it. |
| Phone calls (optional, asked the first time you call from a tile or the phone app) | A tap on call calls at once. Without it the dialer opens with the number filled in. |
| Call history (optional, asked when you open the phone app's history) | The list of recent calls in the phone app. Read only while that page is open. |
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
| `.../ui/SettingsScreen.kt` | Win Settings: system and applications lists, each page |
| `.../ui/Metro.kt` | The Windows Phone page: app name, pivots, app bar, list items |
| `.../ui/MiniApps.kt` | Weather, battery, steps and calendar apps |
| `.../ui/MoreApps.kt` | Clock, storage, music and notes apps, and the action center |
| `.../core/Clock.kt` | Stopwatch and timer (saved times), the timer alarm and its "time's up" alert |
| `.../core/QuickControls.kt` | Flashlight and the states quick settings shows |
| `.../core/Updater.kt` | Update check, download and install from GitHub releases |
| `.../ui/EditAppScreen.kt` | Per-app name, icon, tile colour and name colour; icon pack picker |
| `.../ui/WelcomeScreen.kt` | The first-run guide |
| `.../ui/Overlays.kt` | The open folder and the people page |
| `.../data/Backup.kt` | Backup file: every saved value with its type |
| `.../service/LockAdmin.kt` | The optional device admin used only for double-tap to lock |

## Roadmap

- In-app updates from the private repository need a GitHub access key: Win Settings > updates > GitHub access key
  (a fine-grained token with Contents read-only on Win-Launcher).

## Credits

- **Selawik** font by Microsoft, under the [SIL Open Font License 1.1](app/src/main/assets/licenses/Selawik-OFL.txt).
- Inspired by the Windows Phone Start screen. Win Launcher is an independent project and is not made by,
  endorsed by or connected with Microsoft. Windows Phone is a trademark of Microsoft Corporation.

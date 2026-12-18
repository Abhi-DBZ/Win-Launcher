<p align="center">
  <img src="docs/banner.jpg" width="100%" alt="Win Launcher: a Windows Phone style Start screen on Android, with the music and photos pages">
</p>

<p align="center">
  <b>A simple Windows Phone style home screen for Android.</b><br>
  Live tiles that flip, the turnstile animation, tiles that tilt under your finger and an accent colour of your choice.<br>
  Icon packs, live weather, a photos tile and message previews. No Shizuku, no root, no account, no ads, no tracking.
</p>

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-0050EF?style=flat-square&labelColor=1f1f1f">
  <img alt="Kotlin and Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-FA6800?style=flat-square&labelColor=1f1f1f">
  <a href="../../releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/Abhi-DBZ/Win-Launcher?style=flat-square&labelColor=1f1f1f&color=00ABA9&label=version"></a>
  <a href="../../releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/Abhi-DBZ/Win-Launcher/total?style=flat-square&labelColor=1f1f1f&color=E51400&label=downloads"></a>
</p>

<p align="center">
  <a href="../../releases/latest"><b>Download the latest APK</b></a>
</p>

---

## What it is

Win Launcher brings back the Start screen of Windows Phone: a grid of flat tiles in one accent colour, an
alphabetical app list one swipe away, and the motion that made it feel alive. It is a normal Android launcher,
so it works on any phone with Android 8.0 or newer, without Shizuku, root or special setup.

It is built to stay simple: one Start screen, one app list, one Win Settings. On first start a short guide
walks through the colours, the gestures and the optional live-tile permissions.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screens/start.jpg" width="200" alt="Start screen with live tiles in the accent colour"><br><sub>Start: live tiles in many sizes</sub></td>
    <td align="center"><img src="docs/screens/start-colours.jpg" width="200" alt="Start screen with a colour chosen for each tile"><br><sub>Or a colour for every tile</sub></td>
    <td align="center"><img src="docs/screens/all-apps.jpg" width="200" alt="All apps list"><br><sub>All apps, with the letter square</sub></td>
    <td align="center"><img src="docs/screens/letters.jpg" width="200" alt="Letter grid"><br><sub>Tap a letter to jump</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screens/action-center.jpg" width="200" alt="Action center with quick settings, music and notifications"><br><sub>Action center: pull Start down</sub></td>
    <td align="center"><img src="docs/screens/tile-sizes.jpg" width="200" alt="Tile size picker"><br><sub>Pick any tile size</sub></td>
    <td align="center"><img src="docs/screens/app-menu.jpg" width="200" alt="Menu of an app in the app list"><br><sub>Hold an app: pin, edit, hide</sub></td>
    <td align="center"><img src="docs/screens/calendar.jpg" width="200" alt="Calendar agenda"><br><sub>Calendar: what is next</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screens/photos.jpg" width="200" alt="Photos grouped by day"><br><sub>Photos, by day</sub></td>
    <td align="center"><img src="docs/screens/photo-editor.jpg" width="200" alt="Photo editor with crop tools"><br><sub>Crop, adjust and looks</sub></td>
    <td align="center"><img src="docs/screens/people.jpg" width="200" alt="People list"><br><sub>People</sub></td>
    <td align="center"><img src="docs/screens/contact-card.jpg" width="200" alt="Contact card with call, text and email"><br><sub>Contact card</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screens/games.jpg" width="200" alt="Games list with the last played game on top"><br><sub>Games</sub></td>
    <td align="center"><img src="docs/screens/music.jpg" width="200" alt="Music page with cover and controls"><br><sub>Music: now playing</sub></td>
    <td align="center"><img src="docs/screens/music-library.jpg" width="200" alt="Playlists and mixes from a music player"><br><sub>Your music player's library</sub></td>
    <td align="center"><img src="docs/screens/messaging.jpg" width="200" alt="List of text conversations"><br><sub>Messaging</sub></td>
  </tr>
</table>

<sub>Taken on a test phone; the people, messages and songs are made up.</sub>

## What's new

The latest additions; every version is in the [changelog](CHANGELOG.md).

- **Photos**: a photos app of its own, with albums, favourites, an editor and a video player.
- **Games** and **People**: a hub for each, and a contact card for everyone in your contacts.
- **Messaging**: your SMS in the Windows Phone style, sorted into personal, transactions, OTPs and offers.
- **Music**: opens with your last song ready to play, and shows the playlists and mixes of a music player that shares them.
- **Data Sense**: a tile and page with the mobile data used this month, your limit and the apps that used the most.
- **Lock screen**: the Windows Phone 8.1 curtain, in front of the phone's own lock screen (optional).
- **Windows Phone status bar**, **haptics** you can tune place by place, and **six more languages**.

## Features

### Start screen
- **Tiles in many sizes**, from 1×1 to 6×6, on a grid of **4, 5 or 6 tiles per row**. Hold a tile to **drag**,
  **resize** (a picker shows every shape that fits) or **unpin** it, with undo.
- **Edit any tile or app**: name, icon (from any Nova/ADW/Lawnchair **icon pack**, or a **picture from your gallery** cut to a
  square), icon size, tile and name colour, and live or still.
- **Hold an empty spot** on Start to add a widget or a tile, or to open Win Settings or the phone's settings.
- **In your language**: follows the phone, in English, Spanish, Portuguese (Brazil), French, German, Hindi and Russian.
- **Folders** that open right on Start under their row, **widgets as tiles** (picked from a list with previews),
  **contact tiles** and a **people tile** whose faces turn over.
- **Reply from a tile** *: answer the newest message (WhatsApp, Messages, Telegram...) in a box that swings down
  under the tile, without opening the app.
- **Double-tap to lock** (optional, three ways to choose from) and **portrait only** (no rotate button on Start).
- **Windows Phone status bar** (optional, also a quick tile): signal, network type, wi-fi, battery and the time, drawn by
  Win Launcher on Start and its own pages. Other apps keep Android's bar.

### Live tiles
| Tile | Shows |
|---|---|
| Clock | Time and date; flips to the next alarm |
| Weather | Temperature, place, conditions, high and low; large tiles add the next three days |
| Photos | Up to 10 of your pictures, cross-fading, with an optional slow zoom |
| Battery, Steps **, Storage | Charge, steps against your goal, free space |
| Calendar ** | Today's date; flips to the next event |
| Messages, mail, any app * | Unread count and a preview of the newest message |
| Music * | The song playing in any player, with its controls; your last song with a play button when nothing plays |
| Data Sense \*\*\* | Mobile data used this month, against your limit; flips to today, wi-fi and days left |
| Notifications *, Notes | The newest notifications, the newest note |

\* Only after you allow notification access. \*\* Only after you allow activity or calendar access. \*\*\* Only after
you allow usage access. All optional, and nothing leaves your phone.

Live tiles move only while Start is on screen. Behind an app or with the screen off, nothing animates and no timer
runs. **Weather** comes from [Open-Meteo](https://open-meteo.com) (free, no account), at most every 30 minutes.

### Built-in apps
The photos, people, games, phone, messaging, music, calendar, clock, weather, battery, steps, storage, data sense, notes and
calculator tiles open apps inside Win Launcher, in the Windows Phone style: swipe between pivots, with round buttons at the bottom.

| App | Pivots |
|---|---|
| Photos | collection (by day), albums, favorites; pinch to zoom, select several to share or delete; an **editor** (crop, turn, light, colour, looks) that keeps the original; a **video player** |
| People | all (A to Z with search), favorites, groups, recent, tile; a **contact card** with call, text, WhatsApp, email and your call history |
| Games | played (with "continue playing"), collection, new; games are found by themselves |
| Phone | history, speed dial, contacts (A to Z with search); keypad and search |
| Messaging (off until turned on) | all, unread, personal, transactions, OTPs, offers; a conversation in speech blocks, "copy code", SIM 1 / SIM 2 |
| Clock | alarms, world, timer (rings even with Win Launcher closed), stopwatch |
| Music * | now playing (art, seek bar with time left, up next; your last song when nothing plays), queue, and a **library** from a music player that shares one: its playlists and mixes, played by that player |
| Calendar | agenda (next 30 days, with a countdown to the next event), month |
| Weather | now, hourly (24 h), daily (7 days) |
| Battery | now (time to full or time left, current in mA), details (health, temperature, cycles), options |
| Steps | today (by hour), history |
| Storage, Notes | space by kind (apps, photos, audio...), apps by size; your notes |
| Data Sense \*\*\* | this month (against your limit, per day left), apps (mobile data by app) |
| Calculator | standard, scientific, converter |

**Action center** *: pull Start down for the time, battery, quick settings you choose and order, a brightness bar,
the song playing with previous, play and next, and notifications by app (swipe one away or clear all). Each built-in app can be turned off, so its tile opens the
phone's own app instead, and the photos tile can open any gallery you like.

### App list and motion
- **A to Z list** with letter boxes that stay pinned while you scroll, a **letter square** on the right to drag
  through the list, and a **letter grid** to jump. Names in other alphabets (Cyrillic, Devanagari, Greek, Arabic...)
  get their own letters.
- **Win Launcher's own apps** (weather, clock, calculator, music, photos and more) can be listed with your apps too,
  each switched on in Win Settings > app list.
- **Search** by name, any word or **initials** (`gm` finds Google Maps), **voice search** and web search. It also finds contacts,
  messages (with the messaging app on) and every Win Settings option.
- Hold an app to **pin**, **edit**, add to a **folder**, **hide** (lock hidden apps with your fingerprint), see its
  **shortcuts**, or **uninstall**. Pin several at once with the select icon.
- **Turnstile**: tiles swing away row by row when an app opens, and swing back when you return.
- **Tilt**: a tile leans toward the spot you press. **Flip**: live tiles turn over.
- **Haptics**: short taps on tiles, letters, keys, sliders and more; light, normal or strong, and each place on or off.
- The whole launcher uses **Selawik**, Microsoft's open-licensed font made to match Segoe UI.

### Win Settings
Laid out like Windows Phone settings, and the first row of the app list:
- **start+theme**: 40 accent colours or any colour of your own; Dark, Light, like phone, a photo of yours across the
  tiles, or the phone's wallpaper. The picture moves slower than the tiles as Start scrolls, as on Windows Phone 8.1.
- **tiles**: tiles per row, spacing, square or rounded corners, icon packs.
- **applications**: one page per built-in app with its options and its tile on Start, plus folders, widgets and contact
  tiles.
- **lock screen** (off until you turn it on): the Windows Phone 8.1 lock screen with the time, date, weather and steps, next
  event, unread counts (white icons or app icons) and the song playing, over your Start photo, a photo of your own or your accent
  colour; over a light picture the text turns black. Drag it up like a curtain:
  past a third it flies away, earlier it drops back with a bounce, and a tap makes it jump. Then the phone's own
  fingerprint, face or PIN takes over, and Start's tiles swing in. A fingerprint on the sensor unlocks straight away.
- **gestures+animations**, **haptics**, **permissions** (all in one place, with allow all), **hidden apps**, **backup** (save and
  restore to a file), **updates** (in-app updates from GitHub, with a notice when a new version is out).

## What it does not do

Android lets a launcher draw its own screens, not change the system. Without Shizuku or root, no launcher can:
- replace the lock screen (Win Launcher's own lock screen shows in front of the phone's, which still asks for the PIN),
- hide the system navigation bar in other apps, or change the status bar there,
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
| Internet | The weather forecast from Open-Meteo, checking GitHub for a new version of Win Launcher, and a playlist's cover when the music app gives only a web link to it. |
| Approximate location (optional, asked only if you choose it) | Weather for where you are, instead of a city you picked. |
| Calendar (optional, asked only if you choose it) | The next event on the calendar tile. |
| Physical activity (optional, asked only if you pin the steps tile) | Reading the phone's step counter. |
| Notification access (optional, off until you allow it) | Unread counts, message previews and the song playing on tiles. The last song (title, artist, cover) is kept on the phone for the music page. |
| Set an alarm | The clock app's "new alarm" button hands the alarm to your clock app. |
| Exact alarms | The timer rings on time even when Win Launcher is closed. |
| Notifications (optional, asked when you start a timer or in the first-run guide) | The timer's "time's up" alert, with your alarm sound, and a notice when a new version of Win Launcher is out. |
| Modify system settings (optional, allowed by you in Android's settings) | The brightness bar in the action center, and switching rotation and auto-brightness from their quick tiles. |
| Wi-Fi state | Quick settings shows whether Wi-Fi is on. |
| Network state | The updater's "download on Wi-Fi" checks that the phone is on Wi-Fi (an unmetered network). |
| Install apps (used only when you tap Install on the updates page) | Installing a new version of Win Launcher. Android asks you to confirm. |
| Contacts (optional, asked when you add someone to the people tile or open the phone app's contacts) | The photos of the people you picked, and the phone app's contacts page. Read on the phone only. |
| Phone calls (optional, asked the first time you call from a tile or the phone app) | A tap on call calls at once. Without it the dialer opens with the number filled in. |
| Call history (optional, asked when you open the phone app's history) | The list of recent calls in the phone app. Read only while that page is open. |
| SMS, read and send (optional, asked when you turn on the messaging app) | Showing your conversations and sending replies. Your messages app stays the default, so it keeps receiving and notifying; Win Launcher cannot delete messages. Read only while the messaging app is open. |
| Photos and videos (optional, asked when you open the built-in photos app) | Showing your photos and videos in the photos hub. Read on the phone only; delete always goes through Android's own confirmation. |
| Usage access (optional, switched on by you in Android's settings) | Splitting the storage page into apps, photos and videos, audio, other files and system, and the Data Sense numbers. |
| Vibration (granted with the app, no pop-up) | Haptics: short taps on Start, in the app list, Win Settings, the keypads, messaging, clock, music, photos and video. Strength and each place in Win Settings > haptics. |
| Display over other apps (optional, switched on by you in Android's settings, only for the lock screen) | Lets Win Launcher's lock screen come up in front of the phone's own when the screen goes off. Nothing else is drawn over other apps. |
| Phone state (optional) | Listing the SIMs, so a message can go from SIM 1 or SIM 2, and the network type (4G, 5G) in Win Launcher's status bar. |
| Change system settings (optional, double-tap to lock the "screen off" way, the default) | Sets the screen timeout to its shortest for a moment so Android turns the screen off and locks it, then puts yours back. Fingerprint and banking apps keep working. |
| Accessibility: Win Launcher screen lock (optional, double-tap to lock the "accessibility" way) | Presses Android's lock-screen action, instantly. It reads nothing on screen. Some banking and UPI apps refuse to open while it is on. |
| Screen lock, a device admin with only the "lock the screen" policy (optional, double-tap to lock the "device admin" way) | Turning the screen off, instantly. After such a lock Android asks for your PIN once instead of your fingerprint, and many banking apps refuse to open. Turn the switch off before uninstalling: Android does not uninstall an active device admin. |

Win Launcher collects nothing and has no analytics. The only thing about you that it sends is the place for the
weather forecast (a city's coordinates, or your approximate location), and only while a weather tile is on Start. Your layout, settings, messages and photos stay on the phone; pictures you pick are copied into the app's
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
| `app/src/main/java/com/winlauncher/app/MainActivity.kt` | The Home activity |
| `.../ui/` | Every screen: Start, app list, Win Settings, the built-in apps, the action center |
| `.../core/` | Apps and icons, live info, weather, clock and timer, updater |
| `.../data/` | Tile layout (unit tested), saved settings, backup |
| `.../service/` | The optional notification reader and screen-lock admin |

## Credits

- **Selawik** font by Microsoft, under the [SIL Open Font License 1.1](app/src/main/assets/licenses/Selawik-OFL.txt).
- Inspired by the Windows Phone Start screen. Win Launcher is an independent project and is not made by,
  endorsed by or connected with Microsoft. Windows Phone is a trademark of Microsoft Corporation.

package com.winlauncher.app.ui

import kotlin.math.roundToInt
import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.AppItem
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import com.winlauncher.app.core.City
import com.winlauncher.app.core.IconPackInfo
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.UpdateState
import com.winlauncher.app.core.WeatherRepository
import com.winlauncher.app.data.BATTERY_TILE
import com.winlauncher.app.data.Background
import com.winlauncher.app.data.RefreshMode
import com.winlauncher.app.data.CLOCK_TILE
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.PEOPLE_TILE
import com.winlauncher.app.data.PHOTOS_TILE
import com.winlauncher.app.data.SETTINGS_TILE
import com.winlauncher.app.data.STEPS_TILE
import com.winlauncher.app.data.STORAGE_TILE
import com.winlauncher.app.data.TileSize
import com.winlauncher.app.data.WEATHER_TILE
import com.winlauncher.app.data.InnerApp
import com.winlauncher.app.data.MUSIC_TILE
import com.winlauncher.app.data.ME_TILE
import com.winlauncher.app.data.QUICK_TILE
import com.winlauncher.app.data.NOTES_TILE
import com.winlauncher.app.data.CALC_TILE
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.winlauncher.app.core.tr

const val SOURCE_URL = "https://github.com/Abhi-DBZ/Win-Launcher"

/**
 * Win Settings, laid out like Windows Phone settings: a "system" list and an "applications"
 * list, each item opening its own page. [LauncherState.settingsPage] opens one page directly
 * (back then leaves Win Settings, returning to where the user came from).
 */
@Composable
fun WinSettingsScreen(
    state: LauncherState,
    repo: AppRepository,
    live: LiveInfo,
    weather: WeatherRepository,
    actions: LauncherActions,
    onClose: () -> Unit
) {
    var page by remember { mutableStateOf<String?>(null) }
    var parent by remember { mutableStateOf<String?>(null) }
    var direct by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(state.settingsPage) {
        state.settingsPage?.let { page = it; direct = true; state.settingsPage = null }
    }
    // Permissions can change while this is open; resumeSignal moves after each answer, so read it to redraw
    @Suppress("UNUSED_VARIABLE") val permissionTick = state.resumeSignal
    val updates by actions.updater.state.collectAsState()

    Box(Modifier.fillMaxSize()) {
        MetroPage(app = tr("win settings"), pivots = listOf(tr("system"), tr("applications")), onBack = onClose, turnstile = state.animations, covered = page != null || state.widgetPickerOpen) { pivot ->
            SettingsSearch(query, state.rounded) { query = it }
            if (query.isNotBlank()) {
                // Every option by name: tapping one opens the page it is on
                val q = query.trim().lowercase()
                val hits = SETTINGS_INDEX.filter { (option, pg, words) -> option.lowercase().contains(q) || tr(option).lowercase().contains(q) || pg.contains(q) || tr(pg).lowercase().contains(q) || words.contains(q) }
                if (hits.isEmpty()) Hint(tr("No setting matches \"{0}\".", query.trim()))
                hits.forEach { (option, pg, _) -> MetroItem(tr(option), tr("in {0}", tr(pg))) { page = pg } }
            } else if (pivot == 0) {
                MetroItem(tr("start+theme"), "${Accents.firstOrNull { it.second == state.accent }?.first?.let { tr(it).lowercase() } ?: tr("custom")} · ${backgroundName(state.background)}") { page = "start+theme" }
                MetroItem(tr("tiles"), tr("{0} per row · {1} · spacing {2}", state.columns, if (state.rounded) tr("rounded") else tr("square"), spacingName(state.tileGap))) { page = "tiles" }
                MetroItem(tr("app list"), listOfNotNull(if (state.letterSquare) tr("letter square") else null, if (state.showRecents) tr("recent apps") else null, if (state.hidden.isEmpty()) tr("nothing hidden") else tr("{0} hidden", state.hidden.size)).joinToString(" · ")) { page = "app list" }
                MetroItem(tr("live tiles"), if (state.liveTiles) tr("on") + if (state.notificationAccess) tr(" · notifications allowed") else "" else tr("off")) { page = "live tiles" }
                MetroItem(tr("gestures+animations"), listOfNotNull(if (state.animations) tr("animations on") else tr("animations off"), if (state.portraitOnly) tr("portrait only") else null, if (state.doubleTapLock) tr("double-tap to lock") else null).joinToString(" · ")) { page = "gestures+animations" }
                MetroItem(tr("lock screen"), if (state.lockScreen) tr("on") else tr("off")) { page = "lock screen" }
                MetroItem(tr("haptics"), hapticsSummary(state)) { page = "haptics" }
                run {
                    val perms = permissionsOf(LocalContext.current, state, repo, live, weather, actions)
                    val off = perms.count { !it.allowed }
                    MetroItem(tr("permissions"), if (off == 0) tr("everything allowed") else tr("{0} of {1} allowed · tap to check", perms.size - off, perms.size)) { page = "permissions" }
                }
                MetroItem(
                    tr("backup+updates"),
                    when (val u = updates) {
                        is UpdateState.Available -> tr("version {0} is ready", u.release.version)
                        is UpdateState.Downloaded -> tr("version {0} downloaded, tap to install", u.release.version)
                        else -> tr("version {0} · save or restore your layout", actions.version)
                    },
                    dot = actions.updater.hasUpdate
                ) { page = "backup+updates" }
                Spacer(Modifier.height(4.dp))
                GroupLabel(tr("more"))
                MetroItem(tr("home app"), if (state.isDefaultHome) tr("Win Launcher is your home app") else tr("tap to make Win Launcher your home app")) { actions.openHomeSettings() }
                MetroItem(tr("about"), tr("version {0}, font, source code, guide", actions.version)) { page = "about" }
            } else {
                // One entry per app: its options and its tile on Start are both on its own page
                fun st(key: String) = if (state.isPinned(key)) tr(" · on Start") else ""
                val games = com.winlauncher.app.data.GAMES_TILE
                GroupLabel(tr("apps and tiles"))
                MetroItem(tr("phone"), if (state.isOn(InnerApp.Phone)) tr("history, contacts, speed dial, keypad") else tr("off · tile opens your phone app")) { page = "phone" }
                MetroItem(tr("messaging"), if (state.isOn(InnerApp.Messages)) tr("conversations, OTP codes, SIM choice") else tr("off · tile opens your messages app")) { page = "messaging" }
                MetroItem(tr("people"), (if (state.people.isEmpty()) tr("nobody yet") else tr("{0} people", state.people.size)) + st(PEOPLE_TILE)) { page = "people" }
                MetroItem(tr("photos"), (if (state.photosApp == com.winlauncher.app.data.PHOTOS_BUILTIN) tr("built-in photos app") else if (state.tilePhotos.isEmpty()) tr("no pictures yet") else tr("{0} pictures", state.tilePhotos.size)) + st(PHOTOS_TILE)) { page = "photos" }
                MetroItem(tr("calendar"), if (live.hasCalendarPermission()) tr("tile opens ") + if (state.calendarAgenda) tr("the agenda") else tr("your calendar app") else tr("no access yet")) { page = "calendar" }
                MetroItem(tr("clock"), (if (state.isOn(InnerApp.Clock)) tr("alarms, world clocks, timer, stopwatch") + (if (state.worldClocks.isNotEmpty()) tr(" · {0} cities", state.worldClocks.size) else "") else tr("off · tile opens your clock app")) + st(CLOCK_TILE)) { page = "clock" }
                MetroItem(tr("weather"), (weather.cityName?.let { if (weather.useLocation) tr("my location") else it } ?: if (weather.useLocation) tr("my location") else tr("no place yet")) + st(WEATHER_TILE)) { page = "weather" }
                MetroItem(tr("music"), (if (state.isOn(InnerApp.Music)) tr("player page with seek bar and queue") else tr("off · tile opens the player app")) + st(MUSIC_TILE)) { page = "music" }
                MetroItem(tr("games"), tr("your games in one place") + st(games)) { page = "games" }
                MetroItem(tr("calculator"), (if (state.isOn(InnerApp.Calc)) tr("standard, scientific, converter") else tr("off · tile opens your calculator app")) + st(CALC_TILE)) { page = "calculator" }
                MetroItem(tr("notes"), if (state.isOn(InnerApp.Notes)) (if (state.notes.isEmpty()) tr("no notes yet") else tr("{0} notes", state.notes.size)) + st(NOTES_TILE) else tr("off · tile hidden")) { page = "notes" }
                MetroItem(tr("storage"), (if (state.isOn(InnerApp.Storage)) tr("free space, memory, clean-up") else tr("off · tile opens Android's storage settings")) + st(STORAGE_TILE)) { page = "storage" }
                MetroItem(tr("battery"), tr("level, charging, time left") + st(BATTERY_TILE)) { page = "battery" }
                MetroItem(tr("data sense"), (live.dataUsage?.let { tr("{0} mobile data this month", com.winlauncher.app.core.DataUsage.text(it.mobile)) } ?: tr("needs usage access")) + st(com.winlauncher.app.data.DATA_TILE)) { page = "data sense" }
                MetroItem(tr("steps"), tr("goal {0}", "%,d".format(state.stepGoal)) + st(STEPS_TILE)) { page = "steps" }
                MetroItem(tr("action center"), if (state.isOn(InnerApp.Notifications)) tr("quick settings, music buttons, notifications") + (if (state.notificationAccess) "" else tr(" · no access yet")) + st(ME_TILE) else tr("off")) { page = "action center" }
                MetroItem(tr("win settings tile"), if (state.isPinned(SETTINGS_TILE)) tr("on Start") else tr("off Start")) { page = "win settings tile" }
                Spacer(Modifier.height(4.dp))
                GroupLabel(tr("more to add"))
                MetroItem(tr("new folder"), tr("a name, a size and its apps")) { state.pickFolder = NEW_FOLDER }
                MetroItem(tr("widget"), tr("any app's widget as a tile")) { actions.pickWidget() }
                MetroItem(tr("contact tile"), tr("one person on their own tile")) { actions.pickContactTile() }
            }
        }
        page?.let { name ->
            SettingsPage(name, state, repo, live, weather, actions, enterDelayMs = if (direct) 0 else 135, onOpen = { parent = page; page = it }) {
                // A page opened from another (app list > hidden apps) goes back to that one
                if (parent != null) { page = parent; parent = null; return@SettingsPage }
                page = null
                if (direct) { direct = false; onClose() }
            }
        }
    }
}

/** The search box at the top of Win Settings. */
@Composable
private fun SettingsSearch(query: String, rounded: Boolean, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    BasicTextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        textStyle = textStyle(16, color = p.fg),
        cursorBrush = SolidColor(p.accent),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = tr("Search settings") },
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(44.dp).border(2.dp, p.outline, shapeOf(rounded)).padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Glyph(Glyphs.search, p.fg, 20.dp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) BasicText(tr("Search settings"), style = textStyle(16, color = Color(0xFF8A8A8A)))
                    inner()
                }
                if (query.isNotEmpty()) Box(Modifier.size(36.dp).plainClick(tr("Clear the search")) { onChange("") }, contentAlignment = Alignment.Center) {
                    BasicText("\u2715", style = textStyle(16, color = p.fg))
                }
            }
        }
    )
}

/** Every Win Settings option, the page it is on, and other words people may type for it. */
internal val SETTINGS_INDEX: List<Triple<String, String, String>> = listOf(
    Triple("Accent colour", "start+theme", "color colour theme"),
    Triple("Background: dark, light, photo, wallpaper", "start+theme", "dark light theme wallpaper photo picture black white"),
    Triple("Tile colour over a picture", "start+theme", "tint transparent see-through"),
    Triple("Tiles per row", "tiles", "columns grid 4 5 6"),
    Triple("Space between tiles", "tiles", "spacing gap margin"),
    Triple("Space above the tiles", "tiles", "top space margin status bar"),
    Triple("Tile corners", "tiles", "rounded square shape"),
    Triple("Tile icons: white or original colours", "tiles", "white icons themed colour"),
    Triple("Icon pack", "tiles", "icons pack nova adw lawnchair"),
    Triple("Letter square while scrolling", "app list", "alphabet letter scroll index"),
    Triple("Recent apps", "app list", "recents last opened"),
    Triple("Hidden apps", "hidden apps", "hide hidden private lock"),
    Triple("Live tiles on or off", "live tiles", "live flip animate"),
    Triple("Unread counts", "live tiles", "badge number unread count"),
    Triple("Live tiles from your apps", "live tiles", "notification access notifications"),
    Triple("Animations", "gestures+animations", "turnstile tilt motion"),
    Triple("Haptics strength", "haptics", "vibration vibrate haptic feedback touch off light normal strong"),
    Triple("Haptics where", "haptics", "vibration haptic start app list sections settings keys calculator dialer messaging clock music photos video editor warnings"),
    Triple("Animate with news", "gestures+animations", "live tiles notifications flip"),
    Triple("Animate with nothing new", "gestures+animations", "idle live tiles flip name people"),
    Triple("Motion: flip, slide up, peek", "gestures+animations", "flip slide peek animation live tile"),
    Triple("Screen rotation: portrait only", "gestures+animations", "rotate rotation portrait landscape orientation"),
    Triple("Refresh rate", "gestures+animations", "hz 90 120 smooth ltpo display"),
    Triple("Win Launcher lock screen", "lock screen", "lock screen glance curtain swipe up unlock time date music windows phone"),
    Triple("Win Launcher apps in the list", "app list", "add to app list drawer all apps built-in calculator weather clock music photos notes"),
    Triple("Double-tap to lock", "gestures+animations", "double tap lock screen off sleep accessibility device admin fingerprint bank"),
    Triple("Add a tile, folder, widget or contact", "add a tile", "new folder tile pin widget contact start"),
    Triple("Games tile", "games", "games hub tile pin"),
    Triple("Battery tile", "battery", "battery charge level tile pin"),
    Triple("Win Settings tile", "win settings tile", "settings tile pin"),
    Triple("Music buttons in the action center", "action center", "play pause next previous song media controls quick settings"),
    Triple("Permissions", "permissions", "allow access permission"),
    Triple("Check for updates", "backup+updates", "update version download new"),
    Triple("Download updates on Wi-Fi", "backup+updates", "auto update wifi"),
    Triple("Save or restore a backup", "backup+updates", "backup restore export import"),
    Triple("About, font, source code, guide", "about", "version licence license guide help font"),
    Triple("Phone: history, contacts, speed dial", "phone", "call dialer contacts keypad"),
    Triple("Messaging: SMS conversations", "messaging", "sms text message otp code sim inbox"),
    Triple("Clock: alarms, world clocks, timer", "clock", "alarm timer stopwatch world clock"),
    Triple("Music player and album art", "music", "song player album art queue"),
    Triple("Calendar tile and agenda", "calendar", "events agenda calendar"),
    Triple("Action center, quick actions, brightness", "action center", "quick settings toggles brightness notifications pull down"),
    Triple("Calculator", "calculator", "calc converter scientific"),
    Triple("Notes", "notes", "note memo"),
    Triple("Storage and memory", "storage", "space clean memory ram"),
    Triple("Weather place and units", "weather", "city location celsius fahrenheit temperature"),
    Triple("Photos tile pictures", "photos", "pictures slideshow photo tile moving"),
    Triple("Photos wide tile mosaic", "photos", "mosaic wide tile five pictures flip"),
    Triple("Photos tile opens (gallery app)", "photos", "gallery default photos app open google built in hub"),
    Triple("Pictures behind pages", "start+theme", "photos games people contact music backdrop background picture behind headers dimmed"),
    Triple("People tile", "people", "contacts favourites friends"),
    Triple("Step goal", "steps", "walk steps goal pedometer")
)

private fun backgroundName(b: Background) = when (b) {
    Background.Dark -> tr("Dark")
    Background.Light -> tr("Light")
    Background.System -> tr("Like phone")
    Background.Photo -> tr("Photo")
    Background.Wallpaper -> tr("Wallpaper")
}.lowercase()

private fun spacingName(gap: Int) = when {
    gap <= 2 -> tr("tight")
    gap <= 4 -> tr("small")
    gap <= 6 -> tr("medium")
    gap <= 8 -> tr("normal")
    else -> tr("wide")
}

@Composable
private fun SettingsPage(
    name: String,
    state: LauncherState,
    repo: AppRepository,
    live: LiveInfo,
    weather: WeatherRepository,
    actions: LauncherActions,
    enterDelayMs: Int = 0,
    onOpen: (String) -> Unit = {},
    onBack: () -> Unit
) {
    var licenceOpen by remember { mutableStateOf(false) }
    androidx.compose.runtime.key(name) {
        MetroPage(app = tr("win settings"), pivots = listOf(tr(name)), onBack = onBack, turnstile = state.animations, enterDelayMs = enterDelayMs) {
            SettingsPageContent(name, state, repo, live, weather, actions, onLicence = { licenceOpen = true }, onOpen = onOpen)
        }
    }
    if (licenceOpen) LicencePage(state.animations) { licenceOpen = false }
}

/** What one Win Settings page holds; also shown under "tile settings" on a tile's edit page. */
@Composable
internal fun SettingsPageContent(
    name: String,
    state: LauncherState,
    repo: AppRepository,
    live: LiveInfo,
    weather: WeatherRepository,
    actions: LauncherActions,
    onLicence: () -> Unit = {},
    /** Opens another Win Settings page (app list > hidden apps). */
    onOpen: (String) -> Unit = {}
) {
    when (name) {
        "start+theme" -> ThemePage(state, actions)
        "tiles" -> TilesPage(state, repo)
        "add a tile" -> AddTilePage(state, live, actions)
        "live tiles" -> LiveTilesPage(state, live, actions)
        "gestures+animations" -> GesturesPage(state, actions)
        "haptics" -> HapticsPage(state)
        "lock screen" -> LockScreenPage(state, actions)
        "hidden apps" -> HiddenAppsPage(state, repo, actions)
        "app list" -> AppListPage(state, onOpen)
        "backup+updates" -> BackupUpdatesPage(state, actions)
        "permissions" -> PermissionsPage(state, repo, live, weather, actions)
        "backup" -> BackupPage(actions)
        "updates" -> UpdatesPage(state, actions)
        "about" -> AboutPage(state, actions, onLicence)
        "weather" -> {
            TileOnStart(WEATHER_TILE, state, live, actions)
            WeatherSection(state, weather, actions::requestPermission)
        }
        "photos" -> {
            TileOnStart(PHOTOS_TILE, state, live, actions)
            PhotosPage(state, repo, actions)
        }
        "people" -> {
            TileOnStart(PEOPLE_TILE, state, live, actions)
            PeoplePage(state, actions)
        }
        "steps" -> {
            TileOnStart(STEPS_TILE, state, live, actions)
            StepsPage(state, live, actions)
        }
        "games" -> {
            TileOnStart(com.winlauncher.app.data.GAMES_TILE, state, live, actions)
            Hint(tr("Tap the tile for the games hub. The phone says which apps are games."))
        }
        "battery" -> {
            TileOnStart(BATTERY_TILE, state, live, actions)
            Hint(tr("Tap the tile for time to full or time left, battery health and temperature."))
        }
        "data sense" -> {
            TileOnStart(com.winlauncher.app.data.DATA_TILE, state, live, actions)
            DataSenseOptions(state, live, actions)
        }
        "win settings tile" -> {
            TileOnStart(SETTINGS_TILE, state, live, actions)
            Hint(tr("Without the tile, Win Settings is still the first row of the app list, and in the menu when you hold an empty spot on Start."))
        }
        "calendar" -> CalendarPage(state, live, actions)
        "clock" -> SmallAppPage(
            state, InnerApp.Clock, CLOCK_TILE, TileSize.Wide, tr("Clock app"),
            tr("The clock tile opens alarms, world clocks, a timer and a stopwatch, here in Win Launcher."),
            tr("The clock tile opens your clock app.")
        )
        "music" -> {
            SmallAppPage(
                state, InnerApp.Music, MUSIC_TILE, TileSize.Wide, tr("Music page"),
                tr("The music tile shows the song playing with its controls; tapping it opens a player page with big art, a seek bar and the queue."),
                tr("The music tile still shows the song and its controls; tapping it opens the app that is playing.")
            )
            SectionTitle(tr("Library from"))
            val libContext = androidx.compose.ui.platform.LocalContext.current
            val libs = remember { com.winlauncher.app.core.MusicLibrary(libContext).sources() }
            ListPicker(
                listOf(tr("Automatic (the player used last)") to "") + libs.map { it.label to it.pkg },
                state.musicLibrary.takeIf { pkg -> libs.any { it.pkg == pkg } } ?: "",
                state.rounded
            ) { state.musicLibrary = it }
            Hint(tr("The library section of the music page shows this app's playlists and plays them. Apps that let only Android Auto in (Spotify, YouTube Music) cannot be used."))
            SwitchRow(tr("Album art in the player"), tr("The song's picture on the now playing page. Off leaves more room for the song and buttons."), state.playerArt, state.rounded) { state.playerArt = it }
            SwitchRow(tr("Album art on the tile"), tr("The song's picture fills the music tile, darkened so the song and buttons stay readable."), state.tileArt, state.rounded) { state.tileArt = it }
            if (!state.notificationAccess) ActionRow(tr("Allow notification access"), tr("Needed to see and control the music playing."), actions::openNotificationAccess)
        }
        "action center", "notifications", "quick settings" -> ActionCenterPage(state, actions)
        "storage" -> SmallAppPage(
            state, InnerApp.Storage, STORAGE_TILE, TileSize.Medium, tr("Storage app"),
            tr("The storage tile opens free space, memory and clean-up shortcuts, here in Win Launcher."),
            tr("The storage tile opens Android's storage settings.")
        )
        "notes" -> SmallAppPage(
            state, InnerApp.Notes, NOTES_TILE, TileSize.Medium, tr("Notes"),
            tr("Quick notes kept in Win Launcher. The newest one shows on the notes tile."),
            tr("The notes tile is hidden from Start. Your notes are kept for when you turn it back on.")
        )
        "calculator" -> SmallAppPage(
            state, InnerApp.Calc, CALC_TILE, TileSize.Small, tr("Calculator"),
            tr("The calculator tile opens a calculator here in Win Launcher: standard, scientific, and a converter for length, weight, temperature and more."),
            tr("The calculator tile opens your phone's calculator app.")
        )
        "phone" -> PhonePage(state, repo, actions)
        "messaging" -> MessagingPage(state, actions)
    }
}

/** The Win Settings page with a tile's own options (photos, people, place...), or null. */
internal fun tileSettingsPage(key: String, repo: AppRepository): String? = when (key) {
    PHOTOS_TILE -> "photos"
    PEOPLE_TILE -> "people"
    WEATHER_TILE -> "weather"
    STEPS_TILE -> "steps"
    CLOCK_TILE -> "clock"
    MUSIC_TILE -> "music"
    ME_TILE -> "action center"
    QUICK_TILE -> "action center"
    STORAGE_TILE -> "storage"
    NOTES_TILE -> "notes"
    CALC_TILE -> "calculator"
    else -> if (repo.dialerPackage != null && key.substringBefore('/') == repo.dialerPackage) "phone" else if (repo.calendarPackage != null && key.substringBefore('/') == repo.calendarPackage) "calendar" else null
}

@Composable
private fun ThemePage(state: LauncherState, actions: LauncherActions) {
    val p = LocalPalette.current
    var pickerOpen by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(tr("Accent colour"), Accents.firstOrNull { it.second == state.accent }?.first?.let { tr(it) } ?: tr("Custom"))
        ChoiceRow(listOf(tr("choose my own colour") to true), pickerOpen, state.rounded) { pickerOpen = !pickerOpen }
        Unfold(pickerOpen) {
            ColourPicker(state.accent, state.rounded) { state.accent = it; pickerOpen = false }
        }
        SwatchGrid(Accents, state.accent, state.rounded) { state.accent = it }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Background"))
        ChoiceRow(
            listOf(tr("Dark") to Background.Dark, tr("Light") to Background.Light, tr("Like phone") to Background.System, tr("Photo") to Background.Photo, tr("Wallpaper") to Background.Wallpaper),
            state.background, state.rounded
        ) { b -> if (b == Background.Photo && state.photo == null) actions.pickPhoto() else state.background = b }
        Hint(
            when (state.background) {
                Background.Dark -> tr("Black background, tiles in your accent colour. Black saves battery on OLED screens.")
                Background.Light -> tr("White background, tiles in your accent colour.")
                Background.System -> tr("Black when the phone's dark theme is on, white when it is off. Changes by itself with the phone (and its schedule).")
                Background.Photo -> tr("Your photo shows through the tiles, as one picture across Start.")
                Background.Wallpaper -> tr("Your phone's wallpaper shows through the tiles. Change it in the phone's own settings.")
            }
        )
        if (state.background == Background.Photo) {
            ChoiceRow(listOf(tr("choose another photo") to 0), -1, state.rounded) { actions.pickPhoto() }
        }
        if (state.background == Background.Photo || state.background == Background.Wallpaper) {
            SectionTitle(tr("Tile colour"), if (state.tileTint == 0) tr("clear") else if (state.tileTint == 100) tr("solid") else "${state.tileTint}%")
            MetroSlider(state.tileTint / 100f, steps = 20) { state.tileTint = (it * 100).roundToInt() }
            SwitchRow(
                tr("Picture through coloured tiles too"),
                tr("Off: a tile you gave its own colour stays solid, as on Windows Phone 8.1. On: it shows the picture too, tinted with its colour."),
                state.seeThroughColours, state.rounded
            ) { state.seeThroughColours = it }
            Hint(tr("How much of your accent colour covers each tile. Clear shows the whole picture; solid hides it."))
            SwitchRow(
                tr("Moving picture"),
                if (state.background == Background.Photo) tr("The picture moves slower than the tiles when you scroll Start, as on Windows Phone 8.1.")
                else tr("The wallpaper moves slower than the tiles when you scroll Start. Works on phones whose wallpaper is taller than the screen."),
                state.parallax, state.rounded
            ) { state.parallax = it }
        }
        SwitchRow(
            tr("Pictures behind pages"),
            tr("A dimmed picture behind the title and headers: a favourite photo in photos, the last game played in games, ") +
                tr("a favourite's photo in people, the person's photo on a contact card and the song's art in music."),
            state.photosBackdrop, state.rounded
        ) { state.photosBackdrop = it }
    }
}

/** The app list: its letter square, the recent apps row, and the way to hidden apps. */
@Composable
private fun AppListPage(state: LauncherState, onOpen: (String) -> Unit) {
    SwitchRow(
        tr("Letter square while scrolling"),
        tr("An accent square on the right edge shows the letter as you scroll; hold and drag it to run quickly through the list. The letter at the top of the list stays either way."),
        state.letterSquare, state.rounded
    ) { state.letterSquare = it }
    SwitchRow(tr("Recent apps"), tr("A row of the last apps you opened, at the top of the app list."), state.showRecents, state.rounded) {
        state.showRecents = it
    }
    ActionRow(tr("Hidden apps"), if (state.hidden.isEmpty()) tr("None hidden. Tap to hide apps from the app list.") else tr("{0} hidden. Tap to see or change them.", state.hidden.size)) {
        onOpen("hidden apps")
    }
    // Win Launcher's own apps can be listed with the phone's apps, to open them from the list or a search
    val own = listableBuiltIns(state)
    SectionTitle(tr("Win Launcher apps in the list"), tr("{0} of {1} on", own.count { it in state.listedBuiltIns }, own.size))
    own.forEach { key ->
        SwitchRow(builtInName(key).orEmpty(), tileBlurb(key), key in state.listedBuiltIns, state.rounded) { state.setListed(key, it) }
    }
    Hint(tr("On puts the app in the app list under its letter, so you can open it from there or find it with search. Hold it there to pin, edit or take it out."))
}

/** Updates, then backup: keeping the launcher current and your layout safe. */
@Composable
private fun BackupUpdatesPage(state: LauncherState, actions: LauncherActions) {
    UpdatesPage(state, actions)
    SectionTitle(tr("Backup"))
    BackupPage(actions)
}

@Composable
private fun TilesPage(state: LauncherState, repo: AppRepository) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Tiles per row"))
        ChoiceRow(listOf(tr("4 per row") to 4, tr("5 per row") to 5, tr("6 per row") to 6), state.columns, state.rounded) { state.columns = it }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Space between tiles"), spacingName(state.tileGap))
        ChoiceRow(listOf(tr("Tight") to 2, tr("Small") to 4, tr("Medium") to 6, tr("Normal") to 8, tr("Wide") to 12), state.tileGap, state.rounded) { state.tileGap = it }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Space above the tiles"))
        ChoiceRow(listOf(tr("None") to 0, tr("Tight") to 6, tr("Small") to 12, tr("Normal") to 28, tr("Large") to 56), state.topSpace, state.rounded) { state.topSpace = it }
        Hint(tr("Below the status bar, before the first row."))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Tile corners"))
        ChoiceRow(listOf(tr("Square") to false, tr("Rounded") to true), state.rounded, state.rounded) { state.rounded = it }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Tile icons"))
        ChoiceRow(listOf(tr("White") to true, tr("Original colours") to false), state.whiteIcons, state.rounded) { state.whiteIcons = it }
        Hint(tr("White uses the app's themed icon. Apps without one keep their colours."))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val packs by produceState<List<IconPackInfo>?>(null) { value = repo.installedPacks() }
        SectionTitle(tr("Icon pack"), packs?.firstOrNull { it.packageName == state.iconPack }?.label ?: tr("none"))
        when {
            packs == null -> MetroLoading(tr("Looking for icon packs..."))
            packs!!.isEmpty() -> Hint(tr("No icon pack installed. Any pack made for Nova, ADW or Lawnchair works."))
            else -> {
                val all = listOf(tr("None") to "") + packs!!.map { it.label to it.packageName }
                ChoiceRow(all, state.iconPack, state.rounded) { state.iconPack = it }
            }
        }
        Hint(tr("To change one tile's name, icon, icon size or colour, hold it and tap the pencil."))
    }
}

/** One small app's page: its on/off switch, and its tile on or off Start. */
@Composable
private fun SmallAppPage(state: LauncherState, app: InnerApp, tileKey: String, size: TileSize, title: String, onText: String, offText: String) {
    val on = state.isOn(app)
    SwitchRow(title, if (on) onText else offText, on, state.rounded) { state.setOn(app, it) }
    if (!LocalInEditPage.current && (on || app in TILE_STAYS_WHEN_OFF)) {
        val pinned = state.isPinned(tileKey)
        SwitchRow(
            tr("Tile on Start"),
            if (pinned) tr("The tile is on Start. Hold it there to move or resize it.") else tr("Off Start. On puts it at the end of Start."),
            pinned, state.rounded
        ) { if (it) state.pin(tileKey, size) else state.unpinKey(tileKey) }
    }
}

@Composable
private fun PhonePage(state: LauncherState, repo: AppRepository, actions: LauncherActions) {
    val on = state.isOn(InnerApp.Phone)
    SwitchRow(
        tr("Phone app"),
        if (on) tr("Your phone app's tile opens your call history, speed dial (starred contacts) and a keypad here in Win Launcher. Calls go straight through, on the phone's own call screen.")
        else tr("Your phone app's tile opens your phone app."),
        on, state.rounded
    ) { state.setOn(InnerApp.Phone, it) }
    if (on) {
        @Suppress("UNUSED_VARIABLE") val tick = state.resumeSignal
        if (repo.dialerPackage == null) ActionRow(tr("No default phone app"), tr("Pick one in Android's default apps; its tile then opens this.")) {
            actions.startIntent(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        }
        if (!repo.hasCallLogPermission()) ActionRow(tr("Allow call history"), tr("Needed for the list of recent calls.")) {
            actions.requestPermission(Manifest.permission.READ_CALL_LOG)
        }
        val canCall = androidx.core.content.ContextCompat.checkSelfPermission(androidx.compose.ui.platform.LocalContext.current, Manifest.permission.CALL_PHONE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!canCall) ActionRow(tr("Allow calls"), tr("So a tap calls at once; without it the dialer opens with the number filled in.")) {
            actions.requestPermission(Manifest.permission.CALL_PHONE)
        }
    }
}

@Composable
private fun MessagingPage(state: LauncherState, actions: LauncherActions) {
    val on = state.isOn(InnerApp.Messages)
    val context = androidx.compose.ui.platform.LocalContext.current
    SwitchRow(
        tr("Messaging app"),
        if (on) tr("Your messages app's tile opens your SMS conversations here, sorted into personal, transactions, OTPs and offers, and you can reply from here. Your messages app stays the default: it still shows new messages, and only it can delete messages or block numbers.")
        else tr("Your messages app's tile opens your messages app."),
        on, state.rounded
    ) { state.setOn(InnerApp.Messages, it) }
    if (on) {
        @Suppress("UNUSED_VARIABLE") val tick = state.resumeSignal
        fun has(perm: String) = androidx.core.content.ContextCompat.checkSelfPermission(context, perm) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val sms = remember { com.winlauncher.app.core.SmsRepository(context.applicationContext) }
        if (!has(Manifest.permission.READ_SMS)) ActionRow(tr("Allow reading SMS"), tr("Needed to show your conversations.")) {
            sms.allowRestricted()
            actions.requestPermission(Manifest.permission.READ_SMS)
        }
        if (!has(Manifest.permission.SEND_SMS)) ActionRow(tr("Allow sending SMS"), tr("Needed to reply from here.")) {
            sms.allowRestricted()
            actions.requestPermission(Manifest.permission.SEND_SMS)
        }
        if (!has(Manifest.permission.READ_SMS) || !has(Manifest.permission.SEND_SMS)) {
            Hint(tr("No request shows up? Android keeps SMS access for apps it installed itself: install this version once from the downloaded file (Files app), then tap again."))
        }
        if (!has(Manifest.permission.READ_CONTACTS)) ActionRow(tr("Allow contacts"), tr("Shows names and photos instead of numbers.")) {
            actions.requestPermission(Manifest.permission.READ_CONTACTS)
        }
        val slots = simSlots(context)
        if (slots > 1 && !has(Manifest.permission.READ_PHONE_STATE)) ActionRow(tr("Allow choosing the SIM"), tr("Lets you send from SIM 1 or SIM 2.")) {
            actions.requestPermission(Manifest.permission.READ_PHONE_STATE)
        }
    }
}

/** The action center (Windows Phone 8.1): one switch for it, and its two tiles. */
@Composable
private fun ActionCenterPage(state: LauncherState, actions: LauncherActions) {
    val on = state.isOn(InnerApp.Notifications)
    SwitchRow(
        tr("Action center"),
        if (on) tr("Pull Start down from the top for quick settings and your notifications, as on Windows Phone 8.1. The notifications tile opens it too.")
        else tr("Off: pulling Start down does nothing, and the notifications tile is hidden."),
        on, state.rounded
    ) {
        state.setOn(InnerApp.Notifications, it)
        state.setOn(InnerApp.Quick, it)
    }
    if (on && !LocalInEditPage.current) {
        listOf(ME_TILE to tr("Notifications tile")).forEach { (key, name) ->
            val pinned = state.isPinned(key)
            SwitchRow(
                tr("{0} on Start", name),
                if (pinned) tr("The tile is on Start.") else tr("Off Start. On puts it at the end of Start."),
                pinned, state.rounded
            ) { if (it) state.pin(key, TileSize.Medium) else state.unpinKey(key) }
        }
    }
    if (!state.notificationAccess) ActionRow(tr("Allow notification access"), tr("Needed to show your notifications. Nothing leaves your phone."), actions::openNotificationAccess)
    if (!on) return
    QuickActionsList(state)
    SwitchRow(
        tr("Music buttons"),
        tr("The song playing or paused, with previous, play or pause, and next. Needs notification access."),
        state.mediaControls, state.rounded
    ) { state.mediaControls = it }
    SwitchRow(
        tr("Windows Phone status bar"),
        tr("Win Launcher draws its own status bar on Start and its own pages: signal, wi-fi, battery and the time. Other apps keep Android's. Swipe down from the top edge to see Android's for a moment. Also a quick tile."),
        state.winStatusBar, state.rounded
    ) { state.winStatusBar = it }
    SwitchRow(
        tr("Brightness bar"),
        tr("A brightness slider under the quick tiles, with auto at its end, as on Windows 10 Mobile."),
        state.brightnessSlider, state.rounded
    ) { state.brightnessSlider = it }
    val context = androidx.compose.ui.platform.LocalContext.current
    val quick = remember { com.winlauncher.app.core.QuickControls(context) }
    val canWrite = remember(state.resumeSignal) { quick.canWrite() }
    if (!canWrite) ActionRow(
        tr("Allow modify system settings"),
        tr("Lets the rotation tile and the brightness bar switch them directly. Without it, they open Android's display settings.")
    ) { actions.startIntent(quick.writeAccessIntent()) }
}

/**
 * Choose and order the quick tiles, as Windows Phone's "choose quick actions": the first eight show in the
 * action center, the rest are under expand. The arrows move a tile up or down one place.
 */
@Composable
private fun QuickActionsList(state: LauncherState) {
    val p = LocalPalette.current
    val order = com.winlauncher.app.core.QuickControls.order(state.quickOrder)
    val shown = com.winlauncher.app.core.QuickControls.SHOWN
    fun move(i: Int, by: Int) {
        val j = i + by
        if (j !in order.indices) return
        state.quickOrder = order.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SectionTitle(tr("Quick actions"), tr("first {0} show", shown))
        Hint(tr("Move a tile into the first eight to have it on show; the others wait under expand. Long-press a tile in the action center for its full settings page."))
        Spacer(Modifier.height(6.dp))
        order.forEachIndexed { i, id ->
            if (i == shown) BasicText(tr("under expand"), style = textStyle(13, color = p.muted), modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp, 30.dp).background(if (i < shown) p.accent else p.muted.copy(alpha = 0.4f)))
                Spacer(Modifier.width(12.dp))
                BasicText(
                    com.winlauncher.app.core.QuickControls.NAMES[id]?.let { tr(it) } ?: id,
                    style = textStyle(16, color = p.fg), modifier = Modifier.weight(1f)
                )
                Box(Modifier.size(44.dp).plainClick(tr("Move up")) { move(i, -1) }, contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.up, if (i > 0) p.fg else p.muted.copy(alpha = 0.3f), 18.dp)
                }
                Box(Modifier.size(44.dp).plainClick(tr("Move down")) { move(i, 1) }, contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.down, if (i < order.size - 1) p.fg else p.muted.copy(alpha = 0.3f), 18.dp)
                }
            }
        }
        if (state.quickOrder.isNotEmpty()) BasicText(
            tr("reset order"),
            style = textStyle(14, FontWeight.SemiBold, p.accentText),
            modifier = Modifier.plainClick(tr("Reset the quick tiles' order")) { state.quickOrder = emptyList() }.padding(vertical = 10.dp)
        )
    }
}

/** True inside a tile's edit page, where its settings are shown without the "on Start" rows. */
internal val LocalInEditPage = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Tiles that still work with their small app off (they open the phone's own app instead). */
private val TILE_STAYS_WHEN_OFF = setOf(InnerApp.Clock, InnerApp.Storage, InnerApp.Music, InnerApp.Calc)

/** Puts a built-in tile on Start at its usual size, or takes it off, and asks for what it needs to show something. */
private fun pinBuiltIn(key: String, on: Boolean, state: LauncherState, live: LiveInfo, actions: LauncherActions) {
    if (!on) { state.unpinKey(key); return }
    state.pin(
        key,
        when (key) {
            CLOCK_TILE, WEATHER_TILE, MUSIC_TILE -> TileSize.Wide
            SETTINGS_TILE, CALC_TILE -> TileSize.Small
            else -> TileSize.Medium
        }
    )
    if (key == STEPS_TILE && !live.hasStepPermission()) actions.requestPermission(Manifest.permission.ACTIVITY_RECOGNITION)
    if (key == PHOTOS_TILE && state.tilePhotos.isEmpty()) actions.pickTilePhotos()
    if (key == PEOPLE_TILE && state.people.isEmpty()) actions.pickPerson()
    if (key == com.winlauncher.app.data.DATA_TILE && live.dataUsage == null) {
        com.winlauncher.app.core.StorageBreakdown.accessIntents(live.appContext).firstOrNull { actions.startIntent(it) }
    }
}

/** "Tile on Start" at the top of an app's page (not on the tile's own edit page, where it is there already). */
@Composable
private fun TileOnStart(key: String, state: LauncherState, live: LiveInfo, actions: LauncherActions) {
    if (LocalInEditPage.current) return
    val pinned = state.isPinned(key)
    SwitchRow(
        tr("Tile on Start"),
        tileBlurb(key) + if (pinned) tr(" Hold it on Start to move or resize it.") else tr(" On puts it at the end of Start."),
        pinned, state.rounded
    ) { pinBuiltIn(key, it, state, live, actions) }
    // The same app in the app list, beside the phone's apps
    if (key in listableBuiltIns(state)) {
        SwitchRow(tr("In the app list"), tr("Listed with your other apps under its letter, and found by search."), key in state.listedBuiltIns, state.rounded) {
            state.setListed(key, it)
        }
    }
}

/** The quick list behind "add a tile" (hold an empty spot on Start): every built-in tile with a switch, folders, widgets. */
@Composable
private fun AddTilePage(state: LauncherState, live: LiveInfo, actions: LauncherActions) {
    val hiddenWhenOff = mapOf(ME_TILE to InnerApp.Notifications, QUICK_TILE to InnerApp.Notifications, NOTES_TILE to InnerApp.Notes)
    val extra = listOf(SETTINGS_TILE, CLOCK_TILE, WEATHER_TILE, MUSIC_TILE, ME_TILE, NOTES_TILE, CALC_TILE, PHOTOS_TILE, PEOPLE_TILE, com.winlauncher.app.data.GAMES_TILE, BATTERY_TILE, STEPS_TILE, STORAGE_TILE, com.winlauncher.app.data.DATA_TILE)
        .filter { key -> hiddenWhenOff[key]?.let { state.isOn(it) } ?: true }
    // A new folder: name, size and apps on a page of its own (folders are not made by dragging)
    ActionRow(tr("New folder"), tr("Give it a name, a size and its apps. It goes at the end of Start.")) { state.pickFolder = NEW_FOLDER }
    ActionRow(tr("Widget"), tr("Any app's widget as a tile. Hold it to move, resize or unpin it like other tiles."), actions::pickWidget)
    ActionRow(tr("Contact tile"), tr("One person on their own tile, with their photo. Tap it to call, message or see their card."), actions::pickContactTile)
    SectionTitle(tr("Tiles on Start"), tr("{0} of {1} on", extra.count { state.isPinned(it) }, extra.size))
    // A switch per tile: on means it is on Start, so it is plain to see what is already there
    extra.forEach { key ->
        val on = state.isPinned(key)
        SwitchRow(builtInName(key).orEmpty(), (if (on) tr("On Start. ") else "") + tileBlurb(key), on, state.rounded) { pinBuiltIn(key, it, state, live, actions) }
    }
    Hint(tr("Apps are pinned from the app list: hold an app. A tile's own options (photos, people, place) are also on its edit page: hold the tile and tap the pencil."))
}

/** One line on what each built-in tile shows, for the add a tile page. */
private fun tileBlurb(key: String): String = when (key) {
    SETTINGS_TILE -> tr("Opens Win Settings.")
    CLOCK_TILE -> tr("Time and date, the next alarm on the back.")
    WEATHER_TILE -> tr("Temperature, conditions and the next days.")
    MUSIC_TILE -> tr("The song playing, with its controls.")
    ME_TILE -> tr("Unread total and the newest notification.")
    QUICK_TILE -> tr("Flashlight, Wi-Fi, Bluetooth and more.")
    NOTES_TILE -> tr("Your newest quick note.")
    CALC_TILE -> tr("A calculator and unit converter.")
    PHOTOS_TILE -> tr("Your pictures, fading one to the next.")
    PEOPLE_TILE -> tr("Your favourite contacts' photos. Opens the people hub.")
    com.winlauncher.app.data.GAMES_TILE -> tr("Opens the games hub: your games in one place.")
    BATTERY_TILE -> tr("Battery level and charging.")
    STEPS_TILE -> tr("Today's steps against your goal.")
    STORAGE_TILE -> tr("Free space on the phone.")
    com.winlauncher.app.data.DATA_TILE -> tr("Mobile data used this month, against your limit.")
    else -> ""
}

@Composable
private fun LiveTilesPage(state: LauncherState, live: LiveInfo, actions: LauncherActions) {
    SwitchRow(tr("Live tiles"), tr("Tiles flip to show the next alarm, events, messages and music"), state.liveTiles, state.rounded) {
        state.liveTiles = it
    }
    if (state.liveTiles) Hint(tr("When tiles animate (with news, with nothing new) is set for all tiles in gestures+animations."))
    SwitchRow(tr("Unread counts"), tr("The number of unread messages beside the icon on Messages, WhatsApp, mail and other tiles"), state.unreadCounts, state.rounded) {
        state.unreadCounts = it
    }
    ActionRow(
        tr("Live tiles from your apps"),
        if (state.notificationAccess) tr("Allowed. Tiles show unread counts, the newest message and the song playing.")
        else tr("Not allowed yet. Tap to let tiles show unread counts, messages and music. Nothing leaves your phone."),
        actions::openNotificationAccess
    )
    if (!live.hasCalendarPermission()) {
        ActionRow(tr("Next event on the calendar tile"), tr("Tap to allow calendar access. Events stay on your phone.")) {
            actions.requestPermission(Manifest.permission.READ_CALENDAR)
        }
    }
    Hint(tr("Each tile can be made still on its own: hold it, tap the pencil and turn off Live tile. Live tiles only move while Start is on screen, and stay still in battery saver or under 15% battery."))
}

private fun hapticsSummary(state: LauncherState): String {
    if (state.haptics == 0) return tr("off")
    val strength = when (state.haptics) { 1 -> tr("light"); 3 -> tr("strong"); else -> tr("normal") }
    val all = com.winlauncher.app.core.HapticArea.entries.size
    val on = com.winlauncher.app.core.HapticArea.entries.count { it.key !in state.hapticsOff }
    return "$strength · " + if (on == all) tr("everywhere") else tr("{0} of {1} places", on, all)
}

/** Win Settings > haptics: how strong the taps are, and where they happen (each place on its own). */
@Composable
private fun HapticsPage(state: LauncherState) {
    SectionTitle(tr("Strength"))
    ChoiceRow(listOf(tr("Off") to 0, tr("light").replaceFirstChar { it.uppercase() } to 1, tr("Normal") to 2, tr("Strong") to 3), state.haptics, state.rounded) {
        state.haptics = it
        com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, null)
    }
    Hint(tr("Uses your phone's fine vibration effects where it has them (OnePlus 12 and similar), short pulses elsewhere. Each tap lasts a few hundredths of a second."))
    SectionTitle(tr("Where"))
    if (state.haptics == 0) Hint(tr("Haptics are off. Pick a strength above to feel them in the places switched on below."))
    com.winlauncher.app.core.HapticArea.entries.forEach { area ->
        SwitchRow(tr(area.title), tr(area.sub), area.key !in state.hapticsOff, state.rounded) { on ->
            state.hapticsOff = if (on) state.hapticsOff - area.key else state.hapticsOff + area.key
            // A sample of what that place feels like, when switched on
            if (on) com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, null)
        }
    }
}

/** Win Settings > lock screen: the Windows Phone 8.1 lock screen, shown in front of the phone's own. */
@Composable
private fun LockScreenPage(state: LauncherState, actions: LauncherActions) {
    val context = LocalContext.current
    // Read so the page looks again after coming back from Android's permission page
    @Suppress("UNUSED_VARIABLE") val tick = state.resumeSignal
    val allowed = com.winlauncher.app.core.LockScreen.allowed(context)
    SwitchRow(
        tr("Win Launcher lock screen"),
        tr("Comes up in front of the phone's own lock screen when the screen turns on. Swipe it up, then your fingerprint, face or PIN works as before."),
        state.lockScreen, state.rounded
    ) { on ->
        state.lockScreen = on
        if (on && !allowed) actions.startIntent(com.winlauncher.app.core.LockScreen.permissionIntent(context))
    }
    if (state.lockScreen && !allowed) {
        ActionRow(tr("Allow display over other apps"), tr("Needed so the lock screen can come up when the screen turns off. Tap, then turn on Win Launcher.")) {
            actions.startIntent(com.winlauncher.app.core.LockScreen.permissionIntent(context))
        }
    }
    Hint(tr("Android does not let an app replace the phone's lock screen, so this one shows in front of it. A fingerprint on the sensor unlocks straight away."))
    SectionTitle(tr("Picture"))
    ListPicker(
        listOf(tr("your Start photo") to "start", tr("a photo of your own") to "own", tr("accent colour") to "accent"),
        state.lockPicture, state.rounded
    ) { pick ->
        state.lockPicture = pick
        if (pick == "own" && !com.winlauncher.app.core.LockScreen.ownPhoto(context).exists()) pickLockPhoto(context, actions)
    }
    if (state.lockPicture == "own") {
        ActionRow(tr("pick a photo"), tr("The picture behind the time on the lock screen.")) { pickLockPhoto(context, actions) }
    }
    if (state.lockPicture == "start") Hint(tr("Uses the photo of the Photo look in start+theme; without one, your accent colour."))
    SectionTitle(tr("Shows"))
    SwitchRow(tr("Music"), tr("While a song plays, the music buttons with the artist and song show at the top, as on Windows Phone 8.1."), state.lockMusic, state.rounded) { state.lockMusic = it }
    SwitchRow(tr("Weather"), tr("The temperature and sky, from the weather tile, in one short row with the steps."), state.lockWeather, state.rounded) { state.lockWeather = it }
    SwitchRow(tr("Steps"), tr("Today's steps, from the steps tile's step counter."), state.lockSteps, state.rounded) { state.lockSteps = it }
    SwitchRow(tr("Next event"), tr("Your next event from the calendar, today or tomorrow."), state.lockEvent, state.rounded) { state.lockEvent = it }
    SwitchRow(tr("Next alarm"), tr("The time of your next alarm, when it rings within a day, in the row with the weather and steps."), state.lockAlarm, state.rounded) { state.lockAlarm = it }
    SwitchRow(tr("Charging"), tr("While plugged in: the charge and the time to full under the time, and a thin bar along the bottom."), state.lockCharging, state.rounded) { state.lockCharging = it }
    SwitchRow(tr("Unread counts"), tr("The apps with new notifications, each with its count (needs notification access)."), state.lockCounts, state.rounded) { state.lockCounts = it }
    if (state.lockCounts) {
        SectionTitle(tr("Icons for the counts"))
        ListPicker(listOf(tr("white icons") to "white", tr("app icons") to "apps"), state.lockIcons, state.rounded) { state.lockIcons = it }
        Hint(tr("White icons, as on Windows Phone: messages, mail, calendar and calls get their own; other apps their one-colour icon where they have one."))
    }
    Hint(tr("Over a light picture, the time, date and icons turn black so they stay easy to read."))
}

/** Copies a picked photo, sized down, to the lock screen's own picture file. */
private fun pickLockPhoto(context: android.content.Context, actions: LauncherActions) {
    actions.pickIconPicture { uri ->
        Thread {
            runCatching {
                val cr = context.contentResolver
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                val target = maxOf(context.resources.displayMetrics.heightPixels, 1)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
                val bitmap = cr.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return@runCatching
                com.winlauncher.app.core.LockScreen.ownPhoto(context).outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
            }
        }.start()
    }
}

@Composable
private fun GesturesPage(state: LauncherState, actions: LauncherActions) {
    SwitchRow(tr("Animations"), tr("Turnstile when apps open, tilt when you press a tile"), state.animations, state.rounded) {
        state.animations = it
    }
    Hint(tr("Haptics (the short taps you feel) have their own page: Win Settings > haptics."))
    // Both switches set every tile at once; a tile's own menu can still change it for that tile afterwards
    SectionTitle(tr("Live tiles, for all tiles"))
    if (!state.liveTiles) Hint(tr("Live tiles are off (Settings > live tiles), so no tile animates."))
    SwitchRow(
        tr("Animate with news"),
        tr("Tiles turn over to show notifications, events or info."),
        state.newsTiles, state.rounded
    ) { state.setNewsForAll(it) }
    SwitchRow(
        tr("Animate with nothing new"),
        tr("App and contact tiles turn over to their name, and the people tile swaps faces, even with no notifications."),
        state.idleTiles, state.rounded
    ) { state.setIdleForAll(it) }
    SectionTitle(tr("Motion"))
    ChoiceRow(listOf(tr("Flip") to "flip", tr("Slide up") to "slide", tr("Peek") to "peek"), state.tileMotion, state.rounded) { state.setMotionForAll(it) }
    Hint(
        when (state.tileMotion) {
            "slide" -> tr("The other side slides up from below and stays until the next turn.")
            "peek" -> tr("The other side slides up for a moment, then the tile slides back.")
            else -> tr("The tile turns over, Windows Phone style.")
        } + tr(" Changing these resets every tile to match. Afterwards, a single tile can still be changed from its own menu.")
    )
    SectionTitle(tr("Screen rotation"))
    SwitchRow(
        tr("Portrait only"),
        tr("Start and Win Launcher's own apps stay upright, as on Windows Phone, and Android's rotate button no longer appears. Off: they turn with the phone when auto-rotate is on. Other apps are not affected."),
        state.portraitOnly, state.rounded
    ) { state.portraitOnly = it }
    SectionTitle(tr("Refresh rate"))
    ChoiceRow(
        listOf(tr("dynamic") to RefreshMode.Dynamic, tr("always highest") to RefreshMode.High, tr("phone decides") to RefreshMode.Auto),
        state.refreshMode, state.rounded
    ) { state.refreshMode = it }
    Hint(
        when (state.refreshMode) {
            RefreshMode.Dynamic -> tr("Fastest rate (90 or 120 Hz) while you touch, scroll or swipe and as apps open, then the phone's own rate, ") +
                tr("so an LTPO screen can drop as low as 1 Hz when Start is still. Smooth and light on the battery.")
            RefreshMode.High -> tr("The fastest rate all the time Start is open, even when nothing moves. Smoothest, but uses the most battery.")
            RefreshMode.Auto -> tr("Win Launcher never asks: the phone picks the rate. Some phones then keep apps at 60 Hz.")
        }
    )
    SwitchRow(
        tr("Double-tap to lock"),
        tr("Double-tap an empty part of Start to turn the screen off. Pick how below."),
        state.doubleTapLock, state.rounded
    ) { actions.setLockEnabled(it) }
    LockChoice(state.lockMethod, state.rounded) { actions.setLockMethod(it) }
}

@Composable
private fun HiddenAppsPage(state: LauncherState, repo: AppRepository, actions: LauncherActions) {
    if (!state.hiddenVisible) {
        Hint(tr("Hidden apps are locked. Confirm it is you with the phone's fingerprint, face or PIN to see and change them."))
        MetroButton(tr("unlock"), state.rounded) { actions.unlockHidden { state.hiddenUnlocked = true } }
        return
    }
    SwitchRow(
        tr("Lock hidden apps"),
        if (state.lockHidden) tr("Search and this page need your fingerprint, face or PIN first. They lock again when you leave Win Launcher.")
        else tr("Ask for the phone's fingerprint, face or PIN before hidden apps show in search or on this page."),
        state.lockHidden, state.rounded
    ) { on ->
        if (on) actions.unlockHidden { state.lockHidden = true; state.hiddenUnlocked = true } else state.lockHidden = false
    }
    val apps by repo.apps.collectAsState()
    var query by remember { mutableStateOf("") }
    fun nameOf(app: AppItem) = state.customs[app.key]?.label?.takeIf { it.isNotBlank() } ?: app.label
    fun letterOf(name: String) = indexLetter(name)
    Hint(tr("Tick an app to hide it from the app list. It stays installed, keeps its tile on Start, and search still finds it."))
    SearchBox(query, tr("Search apps"), state.rounded) { query = it }
    // Every app with its icon is a long page: drawn once the page has swung in, so the turnstile stays smooth
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(if (state.animations) 330L else 0L); ready = true }
    if (!ready) { MetroLoading(tr("Reading your apps...")); return }
    val q = query.trim()
    val list = remember(apps, q, state.customs.toMap()) {
        apps.map { it to nameOf(it) }
            .filter { (_, name) -> q.isEmpty() || name.contains(q, ignoreCase = true) }
            .sortedBy { it.second.lowercase() }
    }
    // The hidden ones first, so they are easy to find again
    val hidden = list.filter { it.first.key in state.hidden }
    if (q.isEmpty()) {
        GroupLabel(if (hidden.isEmpty()) tr("nothing hidden") else tr("hidden · {0}", hidden.size))
        if (hidden.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            hidden.forEach { (app, name) -> HideRow(app, name, true, state, repo) }
        }
        // Hidden apps since uninstalled: only their key is left
        state.hidden.filter { k -> apps.none { it.key == k } }.forEach { key ->
            ActionRow(tr("Uninstalled app"), tr("Hidden, but no longer on the phone. Tap to forget it.")) { state.setHidden(key, false) }
        }
    }
    if (list.isEmpty()) Hint(tr("No app matches."))
    list.groupBy { letterOf(it.second) }.toSortedMap(compareBy(::letterRank)).forEach { (letter, group) ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier.padding(top = 4.dp, bottom = 4.dp).size(48.dp).border(2.dp, LocalPalette.current.accent, shapeOf(state.rounded))
                    .padding(start = 8.dp, bottom = 2.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                BasicText(letter.lowercase(), style = textStyle(26, FontWeight.Light, LocalPalette.current.fg))
            }
            group.forEach { (app, name) -> HideRow(app, name, app.key in state.hidden, state, repo) }
        }
    }
}

/** An app as in the app list (icon on its accent square, name), with a Windows Phone check box in front. */
@Composable
private fun HideRow(app: AppItem, name: String, hidden: Boolean, state: LauncherState, repo: AppRepository) {
    val p = LocalPalette.current
    val custom = state.customs[app.key]
    val white = state.whiteIcons
    val pack = state.iconPack
    val icon by produceState<ImageBitmap?>(null, app.key, white, pack, custom?.icon) { value = repo.icon(app, white, 128, pack, custom?.icon) }
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = hidden, interactionSource = null, indication = null, role = Role.Checkbox) { state.setHidden(app.key, it) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MetroCheckBox(hidden, state.rounded)
        Spacer(Modifier.width(16.dp))
        Box(
            Modifier.size(48.dp).background(custom?.tileColor?.let { Color(it) } ?: p.accent, shapeOf(state.rounded)),
            contentAlignment = Alignment.Center
        ) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(32.dp)) }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            BasicText(name, style = textStyle(20, SemiLight, if (hidden) p.muted else p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val tags = listOfNotNull(if (hidden) tr("hidden") else null, if (!app.isMainUser) tr("work") else null)
            if (tags.isNotEmpty()) BasicText(tags.joinToString(" · "), style = textStyle(12, FontWeight.SemiBold, if (hidden) p.accentText else p.muted))
        }
    }
}

@Composable
private fun BackupPage(actions: LauncherActions) {
    ActionRow(tr("Save a backup"), tr("Your tiles, folders, names, colours, people and settings, as one file you choose where to keep.")) {
        actions.exportBackup()
    }
    ActionRow(tr("Restore a backup"), tr("Replaces the current layout and settings with the ones in the file.")) {
        actions.importBackup()
    }
    Hint(tr("Photos are not in the file: pick them again after a restore."))
}

@Composable
private fun UpdatesPage(state: LauncherState, actions: LauncherActions) {
    val p = LocalPalette.current
    val u = actions.updater
    val s by u.state.collectAsState()
    BasicText(tr("Win Launcher {0}", actions.version), style = textStyle(22, androidx.compose.ui.text.font.FontWeight.Light, p.fg))
    when (val st = s) {
        UpdateState.Idle -> MetroButton(tr("check for updates"), state.rounded) { u.check() }
        UpdateState.Checking -> MetroLoading(tr("Looking for a new version..."))
        UpdateState.UpToDate -> {
            Hint(tr("You have the newest version."))
            MetroButton(tr("check again"), state.rounded) { u.check() }
        }
        is UpdateState.Available -> {
            SectionTitle(tr("Version {0} is ready", st.release.version))
            if (st.release.notes.isNotBlank()) ReleaseNotes(st.release.notes.take(4000))
            MetroButton(tr("download"), state.rounded) { u.download(st.release) }
        }
        is UpdateState.Downloading -> {
            SectionTitle(tr("Downloading {0}", st.release.version), "${(st.progress * 100).toInt()}%")
            MetroBar(st.progress)
            MetroButton(tr("cancel"), state.rounded) { u.cancel() }
        }
        is UpdateState.Downloaded -> {
            SectionTitle(tr("Version {0} downloaded", st.release.version))
            st.note?.let { Hint(it) }
            if (st.release.notes.isNotBlank()) ReleaseNotes(st.release.notes.take(4000))
            MetroButton(tr("install"), state.rounded) { u.install(st.release) }
        }
        is UpdateState.Installing -> MetroLoading(tr("Android is installing the update. Win Launcher restarts when it is done."))
        is UpdateState.Error -> {
            Hint(st.message)
            MetroButton(tr("try again"), state.rounded) { u.check() }
        }
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    SwitchRow(
        tr("Check for updates"),
        tr("Looks for a new version a few times a day in the background and tells you with a notification, once per version."),
        state.autoUpdate, state.rounded
    ) {
        state.autoUpdate = it
        com.winlauncher.app.core.UpdateJob.schedule(ctx)
    }
    if (state.autoUpdate && android.os.Build.VERSION.SDK_INT >= 33 && !com.winlauncher.app.core.UpdateJob.canNotify(ctx)) {
        ActionRow(tr("Allow notifications"), tr("So Win Launcher can tell you when a new version is out.")) {
            actions.requestPermission(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val autoWifi by u.autoWifi.collectAsState()
    SwitchRow(tr("Download on Wi-Fi"), if (autoWifi) tr("A new version downloads by itself on Wi-Fi; you still tap install.") else tr("Nothing is downloaded until you tap download."), autoWifi, state.rounded) {
        u.setAutoWifi(it)
    }
    // The last three releases' notes, read from GitHub only when asked for
    var lately by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(tr("What changed lately"))
        MoreToggle(lately, if (lately) tr("hide") else tr("see the last 3 updates")) { lately = !lately }
        Unfold(lately, 16.dp) {
            val recent by produceState<Result<List<Pair<String, String>>>?>(null) { value = runCatching { u.recentReleases(3) } }
            val r = recent
            when {
                r == null -> MetroLoading(tr("Reading the release notes..."))
                r.isFailure -> Hint(r.exceptionOrNull()?.message ?: tr("Could not read the release notes."))
                r.getOrNull().isNullOrEmpty() -> Hint(tr("No releases yet."))
                else -> r.getOrNull()!!.forEach { (version, notes) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BasicText(
                            tr("version {0}", version) + if (version == actions.version) tr(" (yours)") else "",
                            style = textStyle(20, androidx.compose.ui.text.font.FontWeight.Light, p.accentText)
                        )
                        if (notes.isBlank()) Hint(tr("No notes for this version.")) else ReleaseNotes(notes, shown = 3)
                    }
                }
            }
        }
    }
    ActionRow(tr("All releases"), tr("Opens the release page on GitHub.")) { actions.openUrl("$SOURCE_URL/releases") }
}

@Composable
private fun AboutPage(state: LauncherState, actions: LauncherActions, onLicence: () -> Unit) {
    Hint(tr("Win Launcher {0}", actions.version))
    ActionRow(tr("Font: Selawik"), tr("By Microsoft, under the SIL Open Font License 1.1. Tap to read it."), onLicence)
    ActionRow(tr("Source code"), SOURCE_URL.removePrefix("https://")) { actions.openUrl(SOURCE_URL) }
    ActionRow(tr("Show the guide again"), tr("The first-run tour: colours, gestures and live tiles.")) {
        state.settingsOpen = false
        state.onboarded = false
    }
    Hint(tr("Inspired by the Windows Phone Start screen. Not made by or connected with Microsoft."))
    // Crashes are kept on the phone only; copied by hand to whoever helps (nothing is sent by itself)
    val context = androidx.compose.ui.platform.LocalContext.current
    var crashTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val crashes = remember(crashTick) { com.winlauncher.app.core.CrashLog.count(context) }
    if (crashes > 0) {
        val last = remember(crashTick) { com.winlauncher.app.core.CrashLog.newest(context) }
        ActionRow(tr("Copy crash log"), tr("Times Win Launcher stopped: {0}, last on {1}. Copy the details and paste them in a message to get it fixed. Nothing is sent by itself.", crashes, last)) {
            com.winlauncher.app.core.CrashLog.read(context)?.let { log ->
                runCatching {
                    context.getSystemService(android.content.ClipboardManager::class.java)
                        ?.setPrimaryClip(android.content.ClipData.newPlainText("Win Launcher crash log", log))
                }
            }
        }
        ActionRow(tr("Clear crash log"), tr("Forget the saved crashes.")) { com.winlauncher.app.core.CrashLog.clear(context); crashTick++ }
    } else {
        Hint(tr("No crashes recorded. If Win Launcher ever stops, \"copy crash log\" appears here."))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PhotosPage(state: LauncherState, repo: AppRepository, actions: LauncherActions) {
    // Which gallery a tap on the tile opens (set here, changed any time)
    SectionTitle(tr("Photos tile opens"))
    val galleries = remember { repo.galleryApps() }
    val builtIn = com.winlauncher.app.data.PHOTOS_BUILTIN
    ListPicker(
        listOf(tr("Win Launcher photos (built in)") to builtIn, tr("Phone decides (default gallery)") to "") + galleries.map { it.label to it.packageName },
        state.photosApp.takeIf { pkg -> pkg == builtIn || galleries.any { it.packageName == pkg } } ?: "",
        state.rounded
    ) { state.photosApp = it }
    Hint(tr("Built in: collection, albums and favorites here in Win Launcher. Pick your own gallery any time to have the tile open that instead."))
    if (state.photosApp == builtIn) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val lib = remember { com.winlauncher.app.core.MediaLibrary(context.applicationContext) }
        @Suppress("UNUSED_VARIABLE") val tick = state.resumeSignal
        if (!lib.canRead()) ActionRow(tr("Allow photos and videos"), tr("So the built-in photos app can show them. They stay on your phone.")) {
            actions.requestPermissions(lib.permissions())
        }
    }
    SectionTitle(tr("Pictures on the tile"))
    val n = state.tilePhotos.size
    // The pictures on the tile now: tap one to take it off
    if (n > 0) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.tilePhotos.forEachIndexed { i, bmp ->
                Box(Modifier.size(60.dp).plainClick(tr("Remove picture {0}", i + 1)) { actions.removeTilePhoto(i) }) {
                    androidx.compose.foundation.Image(
                        bmp, contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().then(Modifier.clip(shapeOf(state.rounded)))
                    )
                    Box(
                        Modifier.align(Alignment.TopEnd).size(20.dp).background(Color.Black.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center
                    ) { BasicText("\u00D7", style = textStyle(14, androidx.compose.ui.text.font.FontWeight.SemiBold, Color.White)) }
                }
            }
        }
        Hint(tr("Tap a picture to take it off the tile."))
    }
    if (n < 10) {
        ActionRow(
            if (n == 0) tr("Pick pictures") else tr("Add pictures"),
            tr("{0} of 10. Pick one or several at once (in some galleries: hold a picture to select more). The tile fades from one to the next.", n),
            actions::addTilePhotos
        )
    }
    if (n > 0) ActionRow(tr("Pick all again"), tr("Replaces every picture on the tile."), actions::pickTilePhotos)
    SwitchRow(tr("Moving photos"), tr("Each picture zooms in slowly. Uses a little more battery."), state.photoMotion, state.rounded) {
        state.photoMotion = it
    }
    SwitchRow(
        tr("Mosaic on the wide tile"),
        tr("A wide photos tile shows five pictures (one big, four small) and turns one at a time to the next. Needs three pictures or more."),
        state.photoMosaic, state.rounded
    ) { state.photoMosaic = it }
}

@Composable
private fun PeoplePage(state: LauncherState, actions: LauncherActions) {
    ActionRow(tr("Add someone"), tr("Pick a contact for the people tile."), actions::pickPerson)
    if (state.people.isEmpty()) Hint(tr("Nobody on the people tile yet."))
    state.people.toList().forEach { person ->
        ActionRow(person.name, tr("Tap to take them off the people tile.")) { state.removePerson(person.lookup) }
    }
    ActionRow(tr("Show their photos"), tr("Needs contacts access. It is only used for the photos of the people you picked.")) {
        actions.requestPermission(Manifest.permission.READ_CONTACTS)
    }
}

@Composable
private fun StepsPage(state: LauncherState, live: LiveInfo, actions: LauncherActions) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Daily goal"))
        ChoiceRow(listOf(5000, 8000, 10000, 12000, 15000).map { "%,d".format(it) to it }, state.stepGoal, state.rounded) { state.stepGoal = it }
    }
    if (!live.hasStepPermission()) {
        ActionRow(tr("Allow activity access"), tr("So the steps tile and app can read the phone's step counter.")) {
            actions.requestPermission(Manifest.permission.ACTIVITY_RECOGNITION)
        }
    }
    Hint(tr("Tap the steps tile for today and the last days."))
}

@Composable
private fun CalendarPage(state: LauncherState, live: LiveInfo, actions: LauncherActions) {
    if (!live.hasCalendarPermission()) {
        ActionRow(tr("Allow calendar access"), tr("For the next event on the calendar tile and the agenda. Events stay on your phone.")) {
            actions.requestPermission(Manifest.permission.READ_CALENDAR)
        }
    }
    SwitchRow(
        tr("Calendar tile opens the agenda"),
        tr("Your next 30 days and a month view, in Win Launcher. Off opens your calendar app straight away."),
        state.calendarAgenda, state.rounded
    ) { state.calendarAgenda = it }
}

@Composable
private fun WeatherSection(state: LauncherState, weather: WeatherRepository, onRequestPermission: (String) -> Unit) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<City>>(emptyList()) }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
        delay(450)
        results = weather.searchCities(query)
    }
    val place = when {
        weather.useLocation -> tr("my location")
        else -> weather.cityName ?: tr("not set")
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Place"), place)
        ChoiceRow(listOf("°C" to false, "°F" to true), weather.fahrenheit, state.rounded) { weather.fahrenheit = it }
        ChoiceRow(listOf(tr("Use my location") to true), weather.useLocation, state.rounded) {
            if (weather.useLocation) {
                weather.useLocation = false
            } else {
                weather.useLocation = true
                if (!weather.hasLocationPermission()) onRequestPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                else scope.launch { weather.refresh(force = true) }
            }
        }
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = textStyle(16, color = p.fg),
            cursorBrush = SolidColor(p.accent),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = tr("Search a city") },
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().height(44.dp).border(2.dp, p.outline, shapeOf(state.rounded)).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Glyph(Glyphs.search, p.fg, 20.dp)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) BasicText(tr("Search a city"), style = textStyle(16, color = Color(0xFF8A8A8A)))
                        inner()
                    }
                }
            }
        )
        results.forEach { city ->
            ActionRow(city.name, city.detail.ifBlank { "%.2f, %.2f".format(city.lat, city.lon) }) {
                weather.setCity(city)
                query = ""
                results = emptyList()
                if (!state.isPinned(WEATHER_TILE)) state.pin(WEATHER_TILE, TileSize.Wide)
                scope.launch { weather.refresh(force = true) }
            }
        }
        Hint(tr("Forecasts come from Open-Meteo. Only the place is sent, nothing about you."))
    }
}

@Composable
private fun LicencePage(animate: Boolean, onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val text by produceState("") {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("licenses/Selawik-OFL.txt").bufferedReader().use { it.readText() } }.getOrDefault("")
        }
    }
    MetroPage(app = tr("win settings"), pivots = listOf(tr("font licence")), onBack = onClose, turnstile = animate) {
        BasicText(text, style = textStyle(13, color = p.muted).copy(lineHeight = 19.sp))
    }
}

/** The three ways double-tap-to-lock can work, each with what it needs and what it costs. */
private fun lockChoices() = listOf(
    Triple(
        com.winlauncher.app.data.LockMethod.Screen, tr("screen off (best for banking)"),
        tr("Black at once; the phone really locks about 10 seconds later. Fingerprint and banking apps keep working. Until then, waking the phone goes straight back to Start. Needs: change system settings.")
    ),
    Triple(
        com.winlauncher.app.data.LockMethod.Access, tr("accessibility (instant)"),
        tr("Locks at once and fingerprint keeps working. Some banking and UPI apps refuse to open while it is on. Needs: Win Launcher screen lock in Accessibility (if greyed out: App info > menu > Allow restricted settings).")
    ),
    Triple(
        com.winlauncher.app.data.LockMethod.Admin, tr("device admin (instant)"),
        tr("Locks at once, but the next unlock needs your PIN, not your fingerprint, and many banking apps refuse to open. Needs: the screen-lock permission. Turn the switch off before uninstalling Win Launcher.")
    )
)

@Composable
private fun LockChoice(selected: com.winlauncher.app.data.LockMethod, rounded: Boolean, onPick: (com.winlauncher.app.data.LockMethod) -> Unit) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lockChoices().forEach { (method, title, about) ->
            val on = method == selected
            Row(Modifier.fillMaxWidth().plainClick(title) { onPick(method) }.padding(vertical = 2.dp)) {
                Box(
                    Modifier.padding(top = 3.dp).size(20.dp)
                        .border(2.dp, if (on) p.accent else p.fg, androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (on) Box(Modifier.size(10.dp).background(p.accent, androidx.compose.foundation.shape.CircleShape))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(title, style = textStyle(17, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) p.accentText else p.fg))
                    BasicText(about, style = textStyle(13, color = p.muted))
                }
            }
        }
    }
}

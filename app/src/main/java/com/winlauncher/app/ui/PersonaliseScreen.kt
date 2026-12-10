package com.winlauncher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.winlauncher.app.data.BATTERY_TILE
import com.winlauncher.app.data.Background
import com.winlauncher.app.data.CLOCK_TILE
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.TileSize
import android.Manifest
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.City
import com.winlauncher.app.core.IconPackInfo
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.WeatherRepository
import com.winlauncher.app.data.PHOTOS_TILE
import com.winlauncher.app.data.PEOPLE_TILE
import com.winlauncher.app.data.STEPS_TILE
import com.winlauncher.app.data.STORAGE_TILE
import com.winlauncher.app.data.WEATHER_TILE
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
        weather.useLocation -> "my location"
        else -> weather.cityName ?: "not set"
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Weather", place)
        ChipRow(listOf("°C" to false, "°F" to true), weather.fahrenheit, state.rounded) { weather.fahrenheit = it }
        ChipRow(listOf("Use my location" to true), weather.useLocation, state.rounded) {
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
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search a city" },
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().height(44.dp).border(2.dp, p.outline, shapeOf(state.rounded)).padding(horizontal = 12.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Glyph(Glyphs.search, p.fg, 20.dp)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) BasicText("Search a city", style = textStyle(16, color = Color(0xFF8A8A8A)))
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
        Hint("Forecasts come from Open-Meteo. Only the place is sent, nothing about you.")
    }
}

const val SOURCE_URL = "https://github.com/Abhi-DBZ/Win-Launcher"

@Composable
fun PersonaliseScreen(
    state: LauncherState,
    repo: AppRepository,
    live: LiveInfo,
    weather: WeatherRepository,
    version: String,
    actions: LauncherActions,
    onClose: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickTilePhotos: () -> Unit,
    onRequestPermission: (String) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val p = LocalPalette.current
    var licenceOpen by remember { mutableStateOf(false) }
    var hiddenOpen by remember { mutableStateOf(false) }
    BackHandler {
        when {
            licenceOpen -> licenceOpen = false
            hiddenOpen -> hiddenOpen = false
            else -> onClose()
        }
    }
    // Permissions can change while this is open; resumeSignal moves after each answer, so read it to redraw
    @Suppress("UNUSED_VARIABLE") val permissionTick = state.resumeSignal

    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Box(
                    Modifier.offset(x = (-10).dp).size(44.dp).plainClick("Back to Start", onClose),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) { Glyph(Glyphs.back, p.fg, 24.dp) }
                BasicText(
                    "WIN LAUNCHER",
                    style = textStyle(13, FontWeight.SemiBold, p.muted).copy(letterSpacing = 1.sp)
                )
            }
            BasicText("personalise", style = textStyle(44, FontWeight.Light, p.fg), modifier = Modifier.offset(y = (-14).dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Accent colour", Accents.firstOrNull { it.second == state.accent }?.first ?: "Custom")
                Accents.chunked(5).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { (name, colour) ->
                            val on = colour == state.accent
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .then(if (on) Modifier.border(3.dp, p.fg, shapeOf(state.rounded)) else Modifier)
                                    .padding(if (on) 6.dp else 0.dp)
                                    .background(Color(colour), shapeOf(state.rounded))
                                    .plainClick("Accent $name") { state.accent = colour }
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Background")
                ChipRow(
                    listOf("Dark" to Background.Dark, "Light" to Background.Light, "Photo" to Background.Photo, "Wallpaper" to Background.Wallpaper),
                    state.background, state.rounded
                ) { b ->
                    if (b == Background.Photo && state.photo == null) onPickPhoto() else state.background = b
                }
                Hint(
                    when (state.background) {
                        Background.Dark -> "Black background, tiles in your accent colour. Black saves battery on OLED screens."
                        Background.Light -> "White background, tiles in your accent colour."
                        Background.Photo -> "Your photo shows through the tiles, as one picture across Start."
                        Background.Wallpaper -> "Your phone's wallpaper shows through the tiles. Change it in the phone's own settings."
                    }
                )
                if (state.background == Background.Photo) {
                    ChipRow(listOf("choose another photo" to 0), -1, state.rounded) { onPickPhoto() }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Tiles per row")
                ChipRow(listOf("4 per row" to 4, "6 per row" to 6), state.columns, state.rounded) { state.columns = it }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Tile corners")
                ChipRow(listOf("Square" to false, "Rounded" to true), state.rounded, state.rounded) { state.rounded = it }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Tile icons")
                ChipRow(listOf("White" to true, "Original colours" to false), state.whiteIcons, state.rounded) { state.whiteIcons = it }
                Hint("White uses the app's themed icon. Apps without one keep their colours.")
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val packs by produceState<List<IconPackInfo>?>(null) { value = repo.installedPacks() }
                SectionTitle("Icon pack", packs?.firstOrNull { it.packageName == state.iconPack }?.label ?: "none")
                when {
                    packs == null -> Hint("Looking for icon packs...")
                    packs!!.isEmpty() -> Hint("No icon pack installed. Any pack made for Nova, ADW or Lawnchair works.")
                    else -> ChipRow(listOf("None" to "") + packs!!.map { it.label to it.packageName }, state.iconPack, state.rounded) {
                        state.iconPack = it
                    }
                }
                Hint("Apps the pack does not cover keep the tile icon style above. To change one app, hold its tile and tap the pencil, or hold it in the app list.")
            }

            SwitchRow("Live tiles", "Tiles flip to show the next alarm, events, messages and music", state.liveTiles, state.rounded) {
                state.liveTiles = it
            }
            SwitchRow("Animations", "Turnstile when apps open, tilt when you press a tile", state.animations, state.rounded) {
                state.animations = it
            }
            ActionRow(
                "Live tiles from your apps",
                if (state.notificationAccess) "Allowed. Tiles show unread counts, the newest message and the song playing."
                else "Not allowed yet. Tap to let tiles show unread counts, messages and music. Nothing leaves your phone.",
                onOpenNotificationAccess
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Add a tile")
                val extra = listOf(CLOCK_TILE, WEATHER_TILE, PHOTOS_TILE, PEOPLE_TILE, BATTERY_TILE, STEPS_TILE, STORAGE_TILE).map { key ->
                    val name = builtInName(key).orEmpty().lowercase()
                    (if (state.isPinned(key)) "$name (on Start)" else name) to key
                }
                ChipRow(extra, "", state.rounded) { key ->
                    if (state.isPinned(key)) state.unpinKey(key)
                    else {
                        state.pin(key, if (key == CLOCK_TILE || key == WEATHER_TILE) TileSize.Wide else TileSize.Medium)
                        if (key == STEPS_TILE && !live.hasStepPermission()) onRequestPermission(Manifest.permission.ACTIVITY_RECOGNITION)
                        if (key == PHOTOS_TILE && state.tilePhotos.isEmpty()) onPickTilePhotos()
                        if (key == PEOPLE_TILE && state.people.isEmpty()) actions.pickPerson()
                    }
                }
                Hint("Tap again to take it off Start. Apps are pinned from the app list: hold an app. For a folder, hold a tile and drag it onto another.")
                ActionRow(
                    "Photos tile",
                    if (state.tilePhotos.isEmpty()) "Pick up to 10 pictures. The tile fades from one to the next."
                    else "${state.tilePhotos.size} pictures. Tap to pick again.",
                    onPickTilePhotos
                )
                if (state.tilePhotos.isNotEmpty()) {
                    SwitchRow(
                        "Moving photos",
                        "Each picture zooms in slowly. Uses a little more battery.",
                        state.photoMotion, state.rounded
                    ) { state.photoMotion = it }
                }
                if (!live.hasCalendarPermission()) {
                    ActionRow("Next event on the calendar tile", "Tap to allow calendar access. Events stay on your phone.") {
                        onRequestPermission(Manifest.permission.READ_CALENDAR)
                    }
                }
                if (state.isPinned(STEPS_TILE) && !live.hasStepPermission()) {
                    ActionRow("Steps tile", "Tap to allow activity access, so the tile can read the step counter.") {
                        onRequestPermission(Manifest.permission.ACTIVITY_RECOGNITION)
                    }
                }
            }

            WeatherSection(state, weather, onRequestPermission)

            SwitchRow(
                "Double-tap to lock",
                "Double-tap an empty part of Start to turn the screen off. Needs the screen-lock permission. " +
                    "After a lock like this the phone asks for your PIN once, not your fingerprint. " +
                    "Turn this off before you uninstall Win Launcher.",
                state.doubleTapLock, state.rounded
            ) { actions.setLockEnabled(it) }

            ActionRow(
                "Hidden apps",
                if (state.hidden.isEmpty()) "None. Hold an app in the list to hide it." else "${state.hidden.size} hidden. Tap to show them again."
            ) { if (state.hidden.isNotEmpty()) hiddenOpen = true }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Backup")
                ActionRow("Save a backup", "Your tiles, folders, names, colours and settings, as one file you choose where to keep.") {
                    actions.exportBackup()
                }
                ActionRow("Restore a backup", "Replaces the current layout and settings with the ones in the file.") {
                    actions.importBackup()
                }
                Hint("Photos are not in the file: pick them again after a restore.")
            }

            ActionRow(
                "Home app",
                if (state.isDefaultHome) "Win Launcher is your home app." else "Tap to make Win Launcher your home app.",
                onOpenHomeSettings
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("About")
                Hint("Win Launcher $version")
                ActionRow("Font: Selawik", "By Microsoft, under the SIL Open Font License 1.1. Tap to read it.") { licenceOpen = true }
                ActionRow("Source code", SOURCE_URL.removePrefix("https://")) { onOpenUrl(SOURCE_URL) }
                ActionRow("Show the guide again", "The first-run tour: colours, gestures and live tiles.") {
                    state.onboarded = false
                }
                Hint("Inspired by the Windows Phone Start screen. Not made by or connected with Microsoft.")
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
        if (hiddenOpen) HiddenAppsPage(state, repo) { hiddenOpen = false }
        if (licenceOpen) LicencePage { licenceOpen = false }
    }
}

/** The hidden apps; tap one to put it back in the app list. */
@Composable
private fun HiddenAppsPage(state: LauncherState, repo: AppRepository, onClose: () -> Unit) {
    val p = LocalPalette.current
    val apps by repo.apps.collectAsState()
    val hidden = state.hidden
    LaunchedEffect(hidden.isEmpty()) { if (hidden.isEmpty()) onClose() }
    Column(
        Modifier
            .fillMaxSize()
            .background(p.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(
                Modifier.offset(x = (-10).dp).size(44.dp).plainClick("Close", onClose),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) { Glyph(Glyphs.back, p.fg, 24.dp) }
            BasicText("hidden apps", style = textStyle(28, FontWeight.Light, p.fg))
        }
        hidden.sorted().forEach { key ->
            val app = apps.firstOrNull { it.key == key }
            val name = state.customs[key]?.label?.takeIf { it.isNotBlank() } ?: app?.label ?: "Uninstalled app"
            ActionRow(name, "Tap to show it in the app list again.") { state.setHidden(key, false) }
        }
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun LicencePage(onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val text by produceState("") {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("licenses/Selawik-OFL.txt").bufferedReader().use { it.readText() } }.getOrDefault("")
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(p.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(
                Modifier.offset(x = (-10).dp).size(44.dp).plainClick("Close", onClose),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) { Glyph(Glyphs.back, p.fg, 24.dp) }
            BasicText("font licence", style = textStyle(28, FontWeight.Light, p.fg))
        }
        BasicText(text, style = textStyle(13, color = p.muted).copy(lineHeight = 19.sp))
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.width(1.dp).windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

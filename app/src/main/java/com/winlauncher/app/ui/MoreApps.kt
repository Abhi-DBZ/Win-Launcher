package com.winlauncher.app.ui

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.storage.StorageManager
import android.provider.AlarmClock
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.draggable
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.winlauncher.app.core.AppItem
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.ClockData
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.QuickControls
import com.winlauncher.app.core.TimerAlarm
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.QuickNote
import com.winlauncher.app.service.NotificationHub
import com.winlauncher.app.service.NotifItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.winlauncher.app.core.tr
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds

private fun fmtTime(pattern: String, ms: Long) = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ms))

private fun gbText(bytes: Long): String {
    val g = bytes / 1_000_000_000.0
    return if (g >= 10) "${g.roundToInt()} GB" else String.format(Locale.getDefault(), "%.1f GB", g)
}

/** "now", "5 min", "3 h", "yesterday", else the date. */
private fun agoText(ms: Long, now: Long): String {
    val min = (now - ms) / 60_000L
    return when {
        min < 1 -> tr("now")
        min < 60 -> tr("{0} min", min)
        min < 24 * 60 -> "${min / 60} h"
        min < 48 * 60 -> tr("yesterday")
        else -> fmtTime("d MMM", ms)
    }
}

/** "1 h 5 min", "12 min", "a moment". */
private fun untilText(ms: Long): String {
    val min = ((ms + 59_999L) / 60_000L).coerceAtLeast(0)
    return when {
        min < 1 -> tr("a moment")
        min < 60 -> tr("{0} min", min)
        min % 60 == 0L -> "${min / 60} h"
        else -> tr("{0} h {1} min", min / 60, min % 60)
    }
}

@Composable
private fun Big(text: String, size: Int = 88, color: Color = LocalPalette.current.fg) {
    BasicText(text, style = textStyle(size, FontWeight.Light, color), maxLines = 1)
}

@Composable
private fun Muted(text: String, size: Int = 16) {
    BasicText(text, style = textStyle(size, color = LocalPalette.current.muted))
}

/** A search box in the page style. */
@Composable
fun SearchBox(value: String, placeholder: String, rounded: Boolean, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = textStyle(16, color = p.fg),
        cursorBrush = SolidColor(p.accent),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(44.dp).border(2.dp, p.outline, shapeOf(rounded)).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Glyph(Glyphs.search, p.fg, 20.dp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) BasicText(placeholder, style = textStyle(16, color = Color(0xFF8A8A8A)))
                    inner()
                }
            }
        }
    )
}

// ---------------------------------------------------------------- clock

/** City part of a time zone id: "America/New_York" -> "New York". */
private fun cityOf(zone: String) = zone.substringAfterLast('/').replace('_', ' ')

private val ALL_ZONES: List<String> by lazy {
    ZoneId.getAvailableZoneIds()
        .filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") && !it.startsWith("US/") }
        .sortedBy { cityOf(it) }
}

@Composable
fun ClockApp(state: LauncherState, live: LiveInfo, actions: LauncherActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val is24 = DateFormat.is24HourFormat(context)
    val clock = remember { ClockData(context) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Fast while the stopwatch runs (hundredths), else four times a second for the timer
    // Paused while the launcher is off screen; the stopwatch keeps its start time, so it never loses any
    LaunchedEffect(clock.swRunning, state.visible) {
        while (state.visible) {
            now = System.currentTimeMillis()
            delay(if (clock.swRunning) 41L else 250L)
        }
    }
    val timePattern = if (is24) "HH:mm" else "h:mm"
    val zoneFormat = remember(is24) { DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", Locale.getDefault()) }

    MetroPage(
        app = tr("clock"),
        pivots = listOf(tr("alarms"), tr("world"), tr("timer"), tr("stopwatch")),
        onBack = onClose,
        turnstile = state.animations,
        actions = listOf(
            BarAction(Glyphs.plus, tr("new alarm")) { actions.startIntent(Intent(AlarmClock.ACTION_SET_ALARM)) },
            BarAction(Glyphs.open, tr("clock app")) { actions.startIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
        )
    ) { page ->
        when (page) {
            0 -> {
                val alarm = live.nextAlarmMs
                if (alarm != null && alarm > now) {
                    GroupLabel(tr("next alarm"))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Big(fmtTime(timePattern, alarm))
                        if (!is24) {
                            Spacer(Modifier.width(8.dp))
                            BasicText(fmtTime("a", alarm).lowercase(), style = textStyle(26, FontWeight.Light, p.muted), modifier = Modifier.padding(bottom = 16.dp))
                        }
                    }
                    BasicText(fmtTime("EEEE d MMMM", alarm).lowercase(), style = textStyle(22, FontWeight.Light, p.fg))
                    Muted(tr("Rings in {0}", untilText(alarm - now)))
                } else {
                    Big(tr("no alarm"), 56)
                    Muted(tr("No alarm is set."))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetroButton(tr("new alarm"), state.rounded, Modifier.weight(1f)) { actions.startIntent(Intent(AlarmClock.ACTION_SET_ALARM)) }
                    MetroButton(tr("all alarms"), state.rounded, Modifier.weight(1f)) { actions.startIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
                }
                Hint(tr("Android lets other apps see only your next alarm. The full list stays in your clock app."))
            }
            1 -> {
                var query by remember { mutableStateOf("") }
                val local = ZoneId.systemDefault()
                val here = Instant.ofEpochMilli(now).atZone(local)
                GroupLabel(tr("here"))
                BasicText(here.format(zoneFormat).lowercase(), style = textStyle(56, FontWeight.Light, p.fg))
                Muted(cityOf(local.id).lowercase() + " · " + here.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())).lowercase())
                if (state.worldClocks.isNotEmpty()) GroupLabel(tr("world"))
                state.worldClocks.toList().forEach { id ->
                    val zone = runCatching { ZoneId.of(id) }.getOrNull() ?: return@forEach
                    val t = Instant.ofEpochMilli(now).atZone(zone)
                    val days = t.toLocalDate().toEpochDay() - here.toLocalDate().toEpochDay()
                    val diffMin = (t.offset.totalSeconds - here.offset.totalSeconds) / 60
                    val diff = when {
                        diffMin == 0 -> tr("same time")
                        diffMin % 60 == 0 -> "%+d h".format(diffMin / 60)
                        else -> "%s%d:%02d h".format(if (diffMin < 0) "-" else "+", abs(diffMin) / 60, abs(diffMin) % 60)
                    }
                    val day = when (days) { 0L -> tr("today"); 1L -> tr("tomorrow"); -1L -> tr("yesterday"); else -> "" }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            BasicText(cityOf(id).lowercase(), style = textStyle(22, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Muted(listOf(day, diff).filter { it.isNotEmpty() }.joinToString(", "), 14)
                        }
                        BasicText(t.format(zoneFormat).lowercase(), style = textStyle(34, FontWeight.Light, p.fg))
                        Box(Modifier.size(44.dp).plainClick(tr("Remove {0}", cityOf(id))) { state.removeWorldClock(id) }, contentAlignment = Alignment.Center) {
                            Glyph(Glyphs.close, p.muted, 14.dp)
                        }
                    }
                }
                GroupLabel(tr("add a city"))
                SearchBox(query, tr("Search a city"), state.rounded) { query = it }
                val q = query.trim()
                if (q.length >= 2) {
                    val hits = remember(q) { ALL_ZONES.filter { cityOf(it).contains(q, ignoreCase = true) || it.contains(q, ignoreCase = true) }.take(8) }
                    if (hits.isEmpty()) Hint(tr("No time zone matches. Try the nearest big city."))
                    hits.forEach { id ->
                        ActionRow(cityOf(id), id.substringBeforeLast('/').replace('_', ' ') + " · " + Instant.ofEpochMilli(now).atZone(ZoneId.of(id)).format(zoneFormat).lowercase()) {
                            state.addWorldClock(id)
                            query = ""
                        }
                    }
                }
            }
            2 -> {
                val finished = clock.timerRunning && now >= clock.timerEnd
                when {
                    finished -> {
                        Big("0:00", color = p.accent)
                        BasicText(tr("time's up"), style = textStyle(26, FontWeight.Light, p.fg))
                        MetroButton(tr("stop"), state.rounded, Modifier.fillMaxWidth()) { clock.timerStop() }
                    }
                    clock.timerRunning -> {
                        val left = clock.timerEnd - now
                        Big(ClockData.timerText(left))
                        MetroBar(1f - left.toFloat() / clock.timerLength.coerceAtLeast(1L), 10.dp)
                        Muted(tr("Rings at {0}", fmtTime(if (is24) "HH:mm" else "h:mm a", clock.timerEnd)))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MetroButton(tr("pause"), state.rounded, Modifier.weight(1f)) { clock.timerPause(System.currentTimeMillis()) }
                            MetroButton(tr("cancel"), state.rounded, Modifier.weight(1f)) { clock.timerStop() }
                        }
                    }
                    clock.timerPaused -> {
                        Big(ClockData.timerText(clock.timerLeft), color = p.muted)
                        Muted(tr("Paused"))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MetroButton(tr("resume"), state.rounded, Modifier.weight(1f)) { clock.timerResume(System.currentTimeMillis()) }
                            MetroButton(tr("cancel"), state.rounded, Modifier.weight(1f)) { clock.timerStop() }
                        }
                    }
                    else -> {
                        Big(ClockData.timerText(clock.timerLength))
                        // Steps, not choices: nothing shows as picked
                        ChipRow(
                            listOf(tr("- 1 min") to -60_000L, "+ 10 s" to 10_000L, tr("+ 1 min") to 60_000L, tr("+ 5 min") to 300_000L),
                            Long.MIN_VALUE, state.rounded
                        ) { d -> clock.timerLength = (clock.timerLength + d).coerceIn(10_000L, 24 * 3_600_000L) }
                        ChipRow(
                            listOf(1, 3, 5, 10, 15, 30, 60).map { (if (it == 60) "1 h" else tr("{0} min", it)) to it * 60_000L },
                            clock.timerLength, state.rounded
                        ) { clock.timerLength = it }
                        MetroButton(tr("start"), state.rounded, Modifier.fillMaxWidth()) {
                            clock.timerStart(System.currentTimeMillis())
                            if (Build.VERSION.SDK_INT >= 33 && !TimerAlarm.canNotify(context)) actions.requestPermission(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
                @Suppress("UNUSED_VARIABLE") val tick = state.resumeSignal
                if (!TimerAlarm.canNotify(context)) {
                    Hint(tr("Notifications are off for Win Launcher, so the timer can only show here, without a sound."))
                    if (Build.VERSION.SDK_INT >= 33) MetroButton(tr("allow notifications"), state.rounded) { actions.requestPermission(Manifest.permission.POST_NOTIFICATIONS) }
                } else {
                    Hint(tr("The timer rings with your alarm sound, even when Win Launcher is closed."))
                }
            }
            else -> {
                val elapsed = clock.swElapsed(now)
                Big(ClockData.stopwatchText(elapsed), 64)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetroButton(if (clock.swRunning) tr("stop") else if (elapsed > 0) tr("resume") else tr("start"), state.rounded, Modifier.weight(1f)) {
                        clock.swToggle(System.currentTimeMillis())
                    }
                    if (clock.swRunning) MetroButton(tr("lap"), state.rounded, Modifier.weight(1f)) { clock.swLap(System.currentTimeMillis()) }
                    else MetroButton(tr("reset"), state.rounded, Modifier.weight(1f)) { clock.swReset() }
                }
                val laps = clock.laps
                laps.forEachIndexed { i, total ->
                    val split = total - (laps.getOrNull(i + 1) ?: 0L)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(tr("lap {0}", laps.size - i), style = textStyle(18, FontWeight.Light, p.muted), modifier = Modifier.width(80.dp))
                        BasicText(ClockData.stopwatchText(split), style = textStyle(22, FontWeight.Light, p.fg), modifier = Modifier.weight(1f))
                        BasicText(ClockData.stopwatchText(total), style = textStyle(16, color = p.muted))
                    }
                }
                if (laps.isEmpty()) Hint(tr("The stopwatch keeps running when you leave this page."))
            }
        }
    }
}

// ---------------------------------------------------------------- storage

@Composable
fun StorageApp(state: LauncherState, live: LiveInfo, actions: LauncherActions, onClose: () -> Unit) {
    LaunchedEffect(Unit) { live.refresh() }
    val st = live.storage
    val mem = remember(state.resumeSignal, st) { live.memory() }
    val context = LocalContext.current
    // Split by kind (apps, photos, audio...) when usage access is on; read again after coming back from Settings
    val split by produceState<com.winlauncher.app.core.StorageSplit?>(null, state.resumeSignal) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.winlauncher.app.core.StorageBreakdown.read(context) }
    }
    fun open(vararg intents: Intent) { intents.firstOrNull { actions.startIntent(it) } }
    MetroPage(
        app = tr("storage"),
        pivots = listOf(tr("phone"), tr("memory")),
        onBack = onClose,
        turnstile = state.animations,
        actions = listOf(
            BarAction(Glyphs.trash, tr("free up")) { open(Intent(StorageManager.ACTION_MANAGE_STORAGE), Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) },
            BarAction(Glyphs.gear, tr("settings")) { open(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), Intent(Settings.ACTION_SETTINGS)) }
        )
    ) { page ->
        if (page == 0) {
            if (st == null || st.totalBytes <= 0) { MetroLoading(tr("Reading storage...")); return@MetroPage }
            val used = st.totalBytes - st.freeBytes
            Row(verticalAlignment = Alignment.Bottom) {
                Big(gbText(st.freeBytes), 72)
                Spacer(Modifier.width(8.dp))
                BasicText(tr("free"), style = textStyle(22, FontWeight.Light, LocalPalette.current.muted), modifier = Modifier.padding(bottom = 12.dp))
            }
            val sp = split
            if (sp != null && sp.total > 0) {
                StorageKinds(sp, state.rounded, state.animations)
            } else {
                MetroBar(used.toFloat() / st.totalBytes, 14.dp, if (st.freeBytes * 10 < st.totalBytes) Color(0xFFE51400) else LocalPalette.current.accent)
                Muted(tr("{0} used of {1}", gbText(used), gbText(st.totalBytes)))
                ActionRow(tr("See what uses the space"), tr("Allow usage access to split this into apps, photos and videos, audio, other files and system. Nothing leaves your phone.")) {
                    open(*com.winlauncher.app.core.StorageBreakdown.accessIntents(context).toTypedArray())
                }
            }
            GroupLabel(tr("make room"))
            ActionRow(tr("Free up space"), tr("Android's clean-up: old downloads, photos already backed up, apps you don't use.")) {
                open(Intent(StorageManager.ACTION_MANAGE_STORAGE), Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
            }
            ActionRow(tr("What uses the space"), tr("Apps, photos, videos, audio and files, in Android's storage settings.")) {
                open(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), Intent(Settings.ACTION_SETTINGS))
            }
            ActionRow(tr("Apps by size"), tr("Clear an app's cache or uninstall the big ones.")) {
                open(Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS), Intent(Settings.ACTION_APPLICATION_SETTINGS))
            }
            if (Build.VERSION.SDK_INT >= 29) {
                ActionRow(tr("Files"), tr("Open your files app.")) {
                    open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_FILES))
                }
            }
        } else {
            if (mem == null) { Hint(tr("This phone does not report its memory.")); return@MetroPage }
            val (used, total) = mem
            Row(verticalAlignment = Alignment.Bottom) {
                Big(gbText(total - used), 72)
                Spacer(Modifier.width(8.dp))
                BasicText(tr("free"), style = textStyle(22, FontWeight.Light, LocalPalette.current.muted), modifier = Modifier.padding(bottom = 12.dp))
            }
            MetroBar(used.toFloat() / total.coerceAtLeast(1L), 14.dp)
            Muted(tr("{0} in use of {1}", gbText(used), gbText(total)))
            StatSquares(listOf(tr("In use") to gbText(used), tr("Free") to gbText(total - used)), state.rounded)
            Hint(tr("Android frees memory by itself when an app needs it, so a full bar is normal. Closing apps does not make the phone faster."))
        }
    }
}

/** The kinds of things on the phone: a bar in colours that grow in one after another, and a row for each kind. */
@Composable
private fun StorageKinds(sp: com.winlauncher.app.core.StorageSplit, rounded: Boolean, animate: Boolean) {
    val p = LocalPalette.current
    val kinds = listOf(
        Triple(tr("Apps"), sp.apps, p.accent),
        Triple(tr("Photos and videos"), sp.media, Color(0xFFF0A30A)),
        Triple(tr("Music and audio"), sp.audio, Color(0xFFAA00FF)),
        Triple(tr("Other files"), sp.other, Color(0xFF00ABA9)),
        Triple(tr("System"), sp.system, p.fg.copy(alpha = 0.45f))
    )
    val grow = remember { androidx.compose.animation.core.Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { if (animate) grow.animateTo(1f, androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
    val total = sp.total.coerceAtLeast(1L).toFloat()
    Row(Modifier.fillMaxWidth().height(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        kinds.forEachIndexed { i, (_, bytes, color) ->
            val f = bytes / total
            if (f > 0.002f) Box(
                Modifier
                    .weight(f)
                    .fillMaxSize()
                    .graphicsLayer {
                        // Each part grows from its left edge a little after the one before
                        val t = ((grow.value * 1.6f - i * 0.15f) / 1f).coerceIn(0f, 1f)
                        scaleX = t
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }
                    .background(color)
            )
        }
        val free = sp.free / total
        if (free > 0.002f) Box(Modifier.weight(free).fillMaxSize().background(p.fg.copy(alpha = 0.12f)))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (kinds + Triple(tr("Free"), sp.free, p.fg.copy(alpha = 0.12f))).forEach { (name, bytes, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).background(color, shapeOf(rounded, 3)))
                Spacer(Modifier.width(12.dp))
                BasicText(name, style = textStyle(18, FontWeight.Light, p.fg), modifier = Modifier.weight(1f))
                BasicText(gbText(bytes), style = textStyle(16, color = p.muted))
            }
        }
    }
}

// ---------------------------------------------------------------- music

@Composable
fun MusicApp(state: LauncherState, live: LiveInfo, actions: LauncherActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    val np = live.nowPlaying
    val version = live.mediaVersion
    var pos by remember { mutableStateOf(live.mediaPosition()) }
    LaunchedEffect(np?.playing, np?.title, version) {
        while (true) {
            pos = live.mediaPosition()
            if (np?.playing != true) break
            delay(500L)
        }
    }
    val queue = remember(version, np?.title) { live.mediaQueue() }
    val active = remember(version, np?.title) { live.activeQueueId() }
    // Nothing playing: the last song, ready to go on
    val shown = np ?: live.lastSong
    val musicBackdrop: @Composable (() -> Float) -> Unit = { pos -> PageBackdrop(shown?.art, state.animations, pos, drift = np?.playing == true) }
    // The library of a music app that shares it: connected while this page is open
    val context = androidx.compose.ui.platform.LocalContext.current
    val library = remember { com.winlauncher.app.core.MusicLibrary(context) }
    DisposableEffect(library) { onDispose { live.offerPlayer(null); library.disconnect() } }
    // Nothing playing when the page opens: connect to the player in the background, so its song and queue show
    // here without opening it first
    LaunchedEffect(state.musicLibrary) {
        live.loadLastSong()
        if (live.nowPlaying == null) library.connect(state.musicLibrary, live.lastPlayer)
    }
    val offered = library.player
    LaunchedEffect(offered) {
        // With another player used last, that one's song stays (unless this one was picked in Win Settings)
        val last = live.lastPlayer
        val pkg = library.source?.pkg
        live.offerPlayer(offered.takeIf { last == null || last == pkg || state.musicLibrary == pkg })
    }
    fun openLastPlayer() {
        val launch = live.lastSong?.let { context.packageManager.getLaunchIntentForPackage(it.packageName) }
        if (launch == null || !actions.startIntent(launch)) actions.startIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
    }
    // Play on the last song: the player goes on in the background; one that does not answer is opened
    var starting by remember { mutableStateOf(false) }
    LaunchedEffect(starting, np?.playing) {
        if (!starting) return@LaunchedEffect
        if (np?.playing == true) { starting = false; return@LaunchedEffect }
        delay(5000L)
        starting = false
        openLastPlayer()
    }
    fun goOn() {
        if (starting) return
        com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, com.winlauncher.app.core.HapticArea.Music)
        starting = true
        if (library.source?.pkg != live.lastSong?.packageName || !library.resume()) live.pressPlay()
    }
    val folders = remember { androidx.compose.runtime.mutableStateListOf<com.winlauncher.app.core.MusicLibrary.Entry>() }

    MetroPage(
        app = tr("music"),
        pivots = listOf(tr("now playing"), tr("queue"), tr("library")),
        onBack = onClose,
        turnstile = state.animations,
        fillPage = { it == 0 && state.notificationAccess && shown != null },
        // The song's picture fills the page behind the player, zooming slowly while it plays
        backdrop = musicBackdrop.takeIf { state.photosBackdrop && state.notificationAccess && shown?.art != null },
        actions = listOf(
            BarAction(Glyphs.open, tr("player")) { if (!live.openPlayer()) openLastPlayer() }
        )
    ) { page ->
        if (page == 2) {
            MusicLibraryPage(state, library, folders, live.lastPlayer) { }
            return@MetroPage
        }
        if (!state.notificationAccess) {
            Hint(tr("Win Launcher needs notification access to see and control the music playing. Nothing leaves your phone."))
            MetroButton(tr("allow"), state.rounded) { actions.openNotificationAccess() }
            return@MetroPage
        }
        if (shown == null || (np == null && page != 0)) {
            Hint(tr("Nothing playing. Start a song in any music app (YouTube Music, Spotify...) and it shows here."))
            MetroButton(tr("open a music app"), state.rounded) {
                actions.startIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
            }
            return@MetroPage
        }
        if (page == 0) {
            // The page does not scroll: the title, seek bar and buttons are laid out first and the art
            // gets whatever height is left, so the buttons are never pushed under the app bar
            // From Xbox Music 8.1: the song and "by artist" above the art, the times beside the seek bar
            // (time left as -m:ss) and the next song under it
            val next = queue.indexOfFirst { it.id == active }.let { if (it >= 0) queue.getOrNull(it + 1) else null }
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
                if (np == null) BasicText(if (starting) tr("starting...") else tr("last played"), style = textStyle(14, color = p.accentText))
                BasicText(shown.title, style = textStyle(if (state.playerArt) 22 else 30, FontWeight.Light, p.fg), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (shown.artist.isNotBlank()) BasicText(tr("by {0}", shown.artist), style = textStyle(16, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    // The art (80% of the width at most), then the seek bar and "up next" right under it. The
                    // buttons sit in the middle of the space that is left, so nothing floats in a gap.
                    val reserve = (if (next != null) 190 else 145).dp
                    val side = androidx.compose.ui.unit.min(maxWidth * 0.8f, maxHeight - reserve)
                    Column(Modifier.fillMaxSize()) {
                        if (state.playerArt && side >= 64.dp) {
                            Box(Modifier.size(side).background(p.accent, shapeOf(state.rounded)), contentAlignment = Alignment.Center) {
                                val art: ImageBitmap? = shown.art
                                if (art != null) Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                else Glyph(Glyphs.music, Color.White, side * 0.35f)
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        pos?.let { (at, length) ->
                            if (length > 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Muted(ClockData.timerText(at - 999L), 13)
                                    Spacer(Modifier.width(10.dp))
                                    Box(Modifier.weight(1f)) { SeekBar(at, length) { live.seekTo(it); pos = it to length } }
                                    Spacer(Modifier.width(10.dp))
                                    Muted("-" + ClockData.timerText((length - at).coerceAtLeast(0L)), 13)
                                }
                            }
                        }
                        if (next != null) {
                            Spacer(Modifier.height(6.dp))
                            Muted(tr("Up next:"), 14)
                            BasicText(
                                next.title.ifBlank { tr("untitled") } + if (next.subtitle.isNotBlank()) " - ${next.subtitle}" else "",
                                style = textStyle(15, FontWeight.SemiBold, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                if (np == null) RoundButton(Glyphs.play, tr("Play"), 76) { goOn() }
                                else {
                                    RoundButton(Glyphs.prev, tr("Previous"), 60) { live.skip(next = false) }
                                    Spacer(Modifier.width(24.dp))
                                    RoundButton(if (np.playing) Glyphs.pause else Glyphs.play, if (np.playing) tr("Pause") else tr("Play"), 76) { live.playPause() }
                                    Spacer(Modifier.width(24.dp))
                                    RoundButton(Glyphs.next, tr("Next"), 60) { live.skip(next = true) }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        } else {
            if (queue.isEmpty()) Hint(tr("This player does not share its queue."))
            queue.forEach { q ->
                val on = q.id == active
                Column(Modifier.fillMaxWidth().plainClick(q.title) { live.skipToQueueItem(q.id) }) {
                    BasicText(q.title.ifBlank { tr("untitled") }, style = textStyle(20, if (on) FontWeight.Normal else FontWeight.Light, if (on) p.accentText else p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (q.subtitle.isNotBlank()) BasicText(q.subtitle, style = textStyle(14, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: Int, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(size.dp).border(2.dp, p.fg, CircleShape).plainClick(label, onClick), contentAlignment = Alignment.Center) {
        Glyph(icon, p.fg, (size * 0.4f).dp)
    }
}

/** Tap or drag along the bar to move in the song. */
@Composable
private fun SeekBar(at: Long, length: Long, onSeek: (Long) -> Unit) {
    var width by remember { mutableIntStateOf(1) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val fraction = drag ?: (at.toFloat() / length.coerceAtLeast(1L))
    Box(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(length) { detectTapGestures { o -> onSeek(((o.x / width).coerceIn(0f, 1f) * length).toLong()) } }
            .pointerInput(length) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> drag = (o.x / width).coerceIn(0f, 1f) },
                    onDragEnd = { drag?.let { onSeek((it * length).toLong()) }; drag = null },
                    onDragCancel = { drag = null }
                ) { change, _ ->
                    change.consume()
                    drag = (change.position.x / width).coerceIn(0f, 1f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        MetroBar(fraction, 6.dp)
    }
}

// ---------------------------------------------------------------- notifications

/**
 * The action center, as on Windows Phone 8.1: pulled down over Start (or opened by the notifications or
 * quick settings tile). The time, date and battery; quick settings (four, more under "expand"); and the
 * notifications by app. Back, the bar at the bottom or a drag up puts it away. It reads nothing once closed.
 */
@Composable
fun ActionCenter(state: LauncherState, repo: AppRepository, live: LiveInfo, actions: LauncherActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    androidx.activity.compose.BackHandler(onBack = onClose)
    val quick = remember { QuickControls(context) }
    DisposableEffect(Unit) {
        quick.start()
        onDispose { quick.stop() }
    }
    var torchFailed by remember { mutableStateOf(false) }
    var allQuick by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // Opening: the quick-tile rows flip down one after another, then the notifications slide in (Animations on)
    val enter = remember { androidx.compose.animation.core.Animatable(if (state.animations) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (state.animations) enter.animateTo(1f, androidx.compose.animation.core.tween(AC_ENTER_MS, easing = androidx.compose.animation.core.LinearEasing))
    }
    /** 0..1 for a part that starts [delayMs] into the opening and takes [durMs], eased out. */
    fun part(delayMs: Int, durMs: Int): Float {
        val t = ((enter.value * AC_ENTER_MS - delayMs) / durMs).coerceIn(0f, 1f)
        return 1f - (1f - t) * (1f - t) * (1f - t)
    }
    // Coming back from one of Android's panels (a resume) reads the states again
    val tick = state.resumeSignal + quick.changes
    val wifi = remember(tick) { quick.wifiOn() }
    val bluetooth = remember(tick) { quick.bluetoothOn() }
    val data = remember(tick) { quick.mobileDataOn() }
    val dnd = remember(tick) { quick.doNotDisturbOn() }
    val plane = remember(tick) { quick.airplaneOn() }
    val location = remember(tick) { quick.locationOn() }
    val saver = remember(tick) { quick.batterySaverOn() }
    val rotate = remember(tick) { quick.autoRotateOn() }
    val bright = remember(tick) { quick.brightness() }
    val autoBright = remember(tick) { quick.autoBrightnessOn() }
    val canWrite = remember(tick) { quick.canWrite() }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.visible) {
        while (state.visible) {
            now = System.currentTimeMillis()
            delay(15_000L)
        }
    }
    val allItems by NotificationHub.items.collectAsState()
    // The song playing (or paused) has its own row with buttons, so its player's notification is not listed twice
    val song = live.nowPlaying.takeIf { state.mediaControls && state.notificationAccess }
    val items = remember(allItems, song?.packageName) { allItems.filterNot { it.media && it.packageName == song?.packageName } }
    val apps by repo.apps.collectAsState()
    val byPkg = remember(apps) { apps.filter { it.isMainUser }.associateBy { it.packageName } }
    fun label(pkg: String) = byPkg[pkg]?.let { state.customs[it.key]?.label?.takeIf { l -> l.isNotBlank() } ?: it.label } ?: pkg
    fun open(vararg intents: Intent) { if (intents.any { actions.startIntent(it) }) onClose() }
    fun panel(action: String, fallback: String) =
        if (Build.VERSION.SDK_INT >= 29) open(Intent(action), Intent(fallback)) else open(Intent(fallback))
    fun onOff(on: Boolean?) = when (on) { true -> tr("on"); false -> tr("off"); null -> "" }
    // A tap switches what can be switched here, else opens Android's small panel; a long press opens the full settings page
    fun page(vararg names: String): () -> Unit = { open(*names.map { Intent(it) }.toTypedArray()) }
    val squares: List<QuickSquareInfo> = listOf(
        QuickSquareInfo("torch", Glyphs.torch, if (!quick.hasTorch) tr("none") else onOff(quick.torchOn), quick.torchOn, null) {
            torchFailed = !quick.toggleTorch()
        },
        QuickSquareInfo("wifi", Glyphs.wifi, onOff(wifi), wifi == true, page(Settings.ACTION_WIFI_SETTINGS)) {
            panel(Settings.Panel.ACTION_WIFI, Settings.ACTION_WIFI_SETTINGS)
        },
        QuickSquareInfo("bluetooth", Glyphs.bluetooth, onOff(bluetooth), bluetooth == true, page(Settings.ACTION_BLUETOOTH_SETTINGS)) {
            open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        },
        QuickSquareInfo("rotation", Glyphs.rotate, onOff(rotate), rotate, page(Settings.ACTION_DISPLAY_SETTINGS)) {
            if (!quick.setAutoRotate(!rotate)) open(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        },
        QuickSquareInfo("data", Glyphs.signal, onOff(data), data == true, page(Settings.ACTION_DATA_USAGE_SETTINGS, Settings.ACTION_DATA_ROAMING_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)) {
            panel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY, Settings.ACTION_DATA_ROAMING_SETTINGS)
        },
        QuickSquareInfo("plane", Glyphs.plane, onOff(plane), plane, page(Settings.ACTION_AIRPLANE_MODE_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)) {
            open(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS))
        },
        QuickSquareInfo("dnd", Glyphs.moon, onOff(dnd), dnd, page("android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_SOUND_SETTINGS)) {
            open(Intent("android.settings.ZEN_MODE_SETTINGS"), Intent(Settings.ACTION_SOUND_SETTINGS))
        },
        QuickSquareInfo("location", Glyphs.location, onOff(location), location == true, page(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) {
            open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        },
        QuickSquareInfo("saver", Glyphs.battery, onOff(saver), saver, page(Settings.ACTION_BATTERY_SAVER_SETTINGS, Intent.ACTION_POWER_USAGE_SUMMARY)) {
            open(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        },
        QuickSquareInfo("brightness", Glyphs.sun, if (autoBright) tr("auto") else bright?.let { "${(it * 100).roundToInt()}%" } ?: "", false, page(Settings.ACTION_DISPLAY_SETTINGS)) {
            if (!quick.setAutoBrightness(!autoBright)) open(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        },
        QuickSquareInfo("volume", Glyphs.volume, "", false, page(Settings.ACTION_SOUND_SETTINGS)) {
            panel(Settings.Panel.ACTION_VOLUME, Settings.ACTION_SOUND_SETTINGS)
        },
        QuickSquareInfo("settings", Glyphs.gear, "", false, null) { open(Intent(Settings.ACTION_SETTINGS)) },
        QuickSquareInfo("statusbar", Glyphs.statusBar, onOff(state.winStatusBar), state.winStatusBar, null) {
            state.winStatusBar = !state.winStatusBar
        }
    )
    // A swipe up anywhere puts it away, the panel following the finger (the list scrolls first when it is long)
    var drag by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val close by androidx.compose.runtime.rememberUpdatedState(onClose)
    val swipeUp = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                // Pulled up and now moving back down: the panel comes back before the list scrolls
                if (drag < 0f && available.y > 0f) {
                    val used = minOf(available.y, -drag)
                    drag += used
                    return androidx.compose.ui.geometry.Offset(0f, used)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
            ): androidx.compose.ui.geometry.Offset {
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && available.y < 0f) {
                    drag += available.y
                    return androidx.compose.ui.geometry.Offset(0f, available.y)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (drag >= 0f) return androidx.compose.ui.unit.Velocity.Zero
                if (drag < -140f || available.y < -1200f) close()
                else androidx.compose.animation.core.animate(drag, 0f) { v, _ -> drag = v }
                return available
            }
        }
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val handleDrag = Modifier.draggable(
        state = androidx.compose.foundation.gestures.rememberDraggableState { d -> drag = (drag + d).coerceAtMost(0f) },
        orientation = androidx.compose.foundation.gestures.Orientation.Vertical,
        onDragStopped = { v ->
            if (drag < -60f || v < -1200f) close()
            else scope.launch { androidx.compose.animation.core.animate(drag, 0f) { x, _ -> drag = x } }
        }
    )
    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = drag }
            .background(p.bg)
            // Taps on empty parts must not reach Start underneath
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.topBar))
        Column(
            Modifier.weight(1f).fillMaxWidth().nestedScroll(swipeUp).verticalScroll(rememberScrollState())
        ) {
            // As on Windows Phone: the date and the battery on one small line (the time is in the status bar)
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(fmtTime("EEEE, d MMMM", now), style = textStyle(14, color = p.fg), modifier = Modifier.weight(1f), maxLines = 1)
                // Win Launcher's own status bar, right above, already shows it
                if (!state.winStatusBar) live.battery?.let { b ->
                    Glyph(if (b.charging) Glyphs.bolt else Glyphs.battery, p.fg, 16.dp)
                    Spacer(Modifier.width(4.dp))
                    BasicText("${b.level}%", style = textStyle(14, color = p.fg))
                }
            }
            // Two rows of four quick tiles (grey, accent when on), "all settings" among them; four more under expand
            val order = QuickControls.order(state.quickOrder)
            val tiles = squares.sortedBy { q -> order.indexOf(q.id) }
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                tiles.take(QuickControls.SHOWN).chunked(4).forEachIndexed { r, row ->
                    Box(Modifier.graphicsLayer {
                        val t = part(100 + r * 90, 320)
                        rotationX = -90f * (1f - t)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                        alpha = t
                        cameraDistance = 12f * density
                    }) { QuickRow(row, state.rounded) }
                }
                Unfold(allQuick, 4.dp) { tiles.drop(QuickControls.SHOWN).chunked(4).forEach { QuickRow(it, state.rounded) } }
            }
            if (state.brightnessSlider) BrightnessSlider(
                position = bright ?: 0.5f, auto = autoBright, allowed = canWrite,
                onMove = { quick.setBrightness(it) },
                onAuto = { quick.setAutoBrightness(!autoBright) },
                onAllow = { actions.startIntent(quick.writeAccessIntent()) }
            )
            if (song != null) SongRow(song, live, state.rounded, Modifier.graphicsLayer { alpha = part(260, 320) }) {
                // The song opens the music page, or the player itself when the music page is off
                if (state.isOn(com.winlauncher.app.data.InnerApp.Music)) { state.innerApp = com.winlauncher.app.data.InnerApp.Music; onClose() }
                else if (live.openPlayer()) onClose()
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.notificationAccess && items.any { it.clearable }) BasicText(
                    tr("Clear all"),
                    style = textStyle(13, color = p.fg),
                    modifier = Modifier.plainClick(tr("Clear all notifications")) { NotificationHub.dismissAll() }.padding(vertical = 12.dp)
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    if (allQuick) tr("Collapse") else tr("Expand"),
                    style = textStyle(13, color = p.fg),
                    modifier = Modifier.plainClick(if (allQuick) tr("Fewer quick settings") else tr("All quick settings")) { allQuick = !allQuick }.padding(vertical = 12.dp)
                )
            }
            if (torchFailed) Box(Modifier.padding(horizontal = 16.dp)) { Hint(tr("The flashlight could not be switched. Another app may be using the camera.")) }
            // A dismissed notification first slides out, then folds away while the ones below it slide up into its place
            val leaving = remember { androidx.compose.runtime.mutableStateMapOf<String, Float>() }
            val foldScope = androidx.compose.runtime.rememberCoroutineScope()
            fun leave(key: String) {
                if (key in leaving) return
                leaving[key] = 1f
                foldScope.launch {
                    androidx.compose.animation.core.animate(1f, 0f, animationSpec = androidx.compose.animation.core.tween(if (state.animations) 260 else 0, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { x, _ -> leaving[key] = x }
                    NotificationHub.dismiss(key)
                }
            }
            // Kept folded until the notification is really gone, so it cannot spring back for a frame
            LaunchedEffect(items) { val keys = items.map { it.key }.toSet(); leaving.keys.retainAll(keys) }
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                when {
                    !state.notificationAccess -> {
                        Hint(tr("Win Launcher needs notification access to show your notifications here. Nothing leaves your phone."))
                        MetroButton(tr("allow"), state.rounded) { actions.openNotificationAccess() }
                    }
                    items.isEmpty() -> BasicText(tr("No new notifications"), style = textStyle(16, color = p.muted))
                    else -> Column { items.groupBy { it.packageName }.toList().forEachIndexed { g, (pkg, list) ->
                        // The last of an app's notifications leaving: its name folds away with it
                        val whole = list.all { it.key in leaving }
                        // The app's icon and name in bold, then its notifications, as on Windows Phone
                        Column(
                            Modifier
                                .foldAway { if (whole) list.minOf { leaving[it.key] ?: 1f } else 1f }
                                .graphicsLayer {
                                    val t = part(260 + g.coerceAtMost(6) * 70, 340)
                                    translationX = 48.dp.toPx() * (1f - t)
                                    alpha = t
                                }
                                .padding(bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                byPkg[pkg]?.let { AppIcon(it, state, repo, 20) }
                                Spacer(Modifier.width(8.dp))
                                BasicText(label(pkg), style = textStyle(15, FontWeight.SemiBold, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (list.size > 1) BasicText("${list.size}", style = textStyle(13, color = p.muted))
                            }
                            Column(Modifier.padding(start = 28.dp)) {
                                list.forEachIndexed { i, n ->
                                    androidx.compose.runtime.key(n.key) {
                                        Box(Modifier.foldAway { if (whole) 1f else leaving[n.key] ?: 1f }.padding(top = if (i == 0) 0.dp else 10.dp)) {
                                            NotifRow(n, null, now, actions) { leave(n.key) }
                                        }
                                    }
                                }
                            }
                        }
                    } }
                }
            }
        }
        // The accent bar with its handle, as on Windows Phone: tap or drag it up to put the action center away
        // A slim strip; the gesture area under it stays the page colour but still takes the drag and the tap
        Column(Modifier.fillMaxWidth().then(handleDrag).plainClick(tr("Close the action center")) { close() }) {
            Box(Modifier.fillMaxWidth().height(16.dp).background(p.accent), contentAlignment = Alignment.Center) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(Modifier.size(width = 16.dp, height = 1.5.dp).background(Color.White))
                    Box(Modifier.size(width = 16.dp, height = 1.5.dp).background(Color.White))
                }
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** The song playing or paused: its art, title and artist, and previous, play or pause, and next. */
@Composable
private fun SongRow(song: com.winlauncher.app.core.NowPlaying, live: LiveInfo, rounded: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    val p = LocalPalette.current
    Row(modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).plainClick(tr("Open {0}", song.title), onOpen), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).background(p.accent, shapeOf(rounded)), contentAlignment = Alignment.Center) {
                song.art?.let { SquareIcon(it, true, 52.dp, rounded) } ?: Glyph(Glyphs.music, Color.White, 26.dp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                BasicText(song.title, style = textStyle(15, FontWeight.SemiBold, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (song.artist.isNotBlank()) BasicText(song.artist, style = textStyle(13, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Glyphs.prevSolid, tr("Previous song"), 40) { live.skip(next = false) }
            RoundButton(if (song.playing) Glyphs.pauseSolid else Glyphs.playSolid, if (song.playing) tr("Pause") else tr("Play"), 48) { live.playPause() }
            RoundButton(Glyphs.nextSolid, tr("Next song"), 40) { live.skip(next = true) }
        }
    }
}

/** How long the action center's opening motion takes, from the first tile row to the last notification. */
private const val AC_ENTER_MS = 1000

@Composable
private fun QuickRow(row: List<QuickSquareInfo>, rounded: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        row.forEach { QuickSquare(it, rounded, Modifier.weight(1f)) }
        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun AppIcon(app: AppItem, state: LauncherState, repo: AppRepository, size: Int) {
    val spec = state.customs[app.key]?.icon
    val bmp by produceState<ImageBitmap?>(null, app.key, state.iconPack, spec) { value = repo.icon(app, false, 96, state.iconPack, spec) }
    val b = bmp
    if (b != null) Image(b, contentDescription = null, modifier = Modifier.size(size.dp)) else Spacer(Modifier.size(size.dp))
}

@Composable
private fun NotifRow(n: NotifItem, appName: String?, now: Long, actions: LauncherActions, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    // Swiped sideways past a third of the width (or flicked) it slides out and is dismissed, as on Windows Phone
    var dx by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var width by remember { androidx.compose.runtime.mutableIntStateOf(1) }
    val swipe = if (!n.clearable) Modifier else Modifier.draggable(
        state = androidx.compose.foundation.gestures.rememberDraggableState { d -> dx += d },
        orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
        onDragStopped = { v ->
            if (abs(dx) > width / 3f || abs(v) > 1500f) {
                val out = if (dx + v * 0.05f >= 0f) width.toFloat() else -width.toFloat()
                androidx.compose.animation.core.animate(dx, out, animationSpec = androidx.compose.animation.core.tween(160)) { x, _ -> dx = x }
                onDismiss()
            } else androidx.compose.animation.core.animate(dx, 0f) { x, _ -> dx = x }
        }
    )
    Row(
        Modifier
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .graphicsLayer { translationX = dx; alpha = 1f - (abs(dx) / width).coerceIn(0f, 1f) }
            .then(swipe),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            Column(Modifier.fillMaxWidth().plainClick(n.title.ifBlank { n.text }) { actions.openNotification(n) }) {
                if (n.title.isNotBlank()) BasicText(n.title, style = textStyle(17, FontWeight.SemiBold, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (n.text.isNotBlank()) BasicText(n.text, style = textStyle(15, color = p.fg.copy(alpha = 0.85f)), maxLines = 3, overflow = TextOverflow.Ellipsis)
                BasicText(listOfNotNull(appName, agoText(n.postedAt, now)).joinToString(" · "), style = textStyle(12, color = p.muted))
            }
            // A one-time code (bank, sign-in): copy it right here; a message the app takes an answer to: reply here
            NotifCode(n)
            if (n.canReply) NotifReply(n)
        }
        if (n.clearable) {
            Box(Modifier.size(40.dp).plainClick(tr("Dismiss"), onDismiss), contentAlignment = Alignment.Center) {
                Glyph(Glyphs.close, p.muted, 14.dp)
            }
        }
    }
}

/** Shows only [fraction] (1 = all, 0 = none) of the height, from the top: things below move up as it shrinks. */
private fun Modifier.foldAway(fraction: () -> Float): Modifier = this
    .clipToBounds()
    .layout { m, c ->
        val placed = m.measure(c)
        val f = fraction().coerceIn(0f, 1f)
        layout(placed.width, (placed.height * f).roundToInt()) { placed.place(0, 0) }
    }

/** "copy code 482913" under a notification that carries a one-time code. */
@Composable
private fun NotifCode(n: NotifItem) {
    val p = LocalPalette.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val code = remember(n.key, n.text) { com.winlauncher.app.core.SmsRepository.codeIn(n.title + " " + n.text) } ?: return
    var copied by remember(n.key) { mutableStateOf(false) }
    BasicText(
        if (copied) tr("copied {0}", code) else tr("copy code {0}", code),
        style = textStyle(14, FontWeight.SemiBold, p.accentText),
        modifier = Modifier.plainClick(tr("Copy code {0}", code)) {
            runCatching {
                context.getSystemService(android.content.ClipboardManager::class.java)
                    ?.setPrimaryClip(android.content.ClipData.newPlainText("code", code))
            }
            copied = true
        }.padding(top = 6.dp, bottom = 2.dp, end = 12.dp)
    )
}

/** "reply" under a message: opens a box to type the answer, sent through the notification. */
@Composable
private fun NotifReply(n: NotifItem) {
    val p = LocalPalette.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var open by remember(n.key) { mutableStateOf(false) }
    var text by remember(n.key) { mutableStateOf("") }
    var failed by remember(n.key) { mutableStateOf(false) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (!open) {
        BasicText(
            tr("reply"), style = textStyle(14, FontWeight.SemiBold, p.accentText),
            modifier = Modifier.plainClick(tr("Reply to {0}", n.title)) { open = true }.padding(top = 6.dp, bottom = 2.dp, end = 12.dp)
        )
        return
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun send() {
        if (text.isBlank()) return
        if (NotificationHub.reply(context, n.key, text)) { keyboard?.hide(); open = false; text = "" } else failed = true
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.text.BasicTextField(
            value = text,
            onValueChange = { text = it; failed = false },
            textStyle = textStyle(15, color = Color(0xFF111111)),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { send() }),
            maxLines = 4,
            modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = tr("Reply to {0}", n.title) },
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().inputBox(false, p.dark).padding(horizontal = 10.dp, vertical = 8.dp)) {
                    if (text.isEmpty()) BasicText(tr("type a reply"), style = textStyle(15, color = Color(0xFF767676)))
                    inner()
                }
            }
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(38.dp).border(2.dp, p.fg, CircleShape).plainClick(tr("Send")) { send() },
            contentAlignment = Alignment.Center
        ) { Glyph(Glyphs.send, p.fg, 16.dp) }
    }
    if (failed) BasicText(tr("Couldn't send. Open the app to answer."), style = textStyle(12, color = p.muted), modifier = Modifier.padding(top = 4.dp))
}

// ---------------------------------------------------------------- quick settings

private class QuickSquareInfo(
    val id: String, val icon: ImageVector, val status: String, val on: Boolean, val onLong: (() -> Unit)?, val onClick: () -> Unit
) {
    val label: String get() = QuickControls.NAMES[id]?.let { tr(it) } ?: id
}

@Composable
private fun QuickSquare(q: QuickSquareInfo, rounded: Boolean, modifier: Modifier) {
    val p = LocalPalette.current
    // Windows Phone quick tiles: wider than tall, grey, the accent colour when on
    val ink = if (q.on || p.dark) Color.White else p.fg
    val haptic = LocalHapticFeedback.current
    val latestTap by androidx.compose.runtime.rememberUpdatedState(q.onClick)
    val latestLong = q.onLong
    Box(
        modifier
            .aspectRatio(1.3f)
            .background(if (q.on) p.accent else if (p.dark) Color(0xFF2B2B2B) else Color(0xFFD6D6D6), shapeOf(rounded, 2))
            .semantics { contentDescription = q.label + if (q.status.isNotEmpty()) ", ${q.status}" else "" }
            .pointerInput(q.id) {
                detectTapGestures(
                    onTap = { latestTap() },
                    onLongPress = latestLong?.let { long -> { _: androidx.compose.ui.geometry.Offset -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); long() } }
                )
            }
            .padding(7.dp)
    ) {
        Glyph(q.icon, ink, 18.dp)
        Column(Modifier.align(Alignment.BottomStart)) {
            BasicText(q.label, style = textStyle(11, FontWeight.SemiBold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (q.status.isNotEmpty()) BasicText(q.status, style = textStyle(10, color = ink.copy(alpha = 0.8f)), maxLines = 1)
        }
    }
}

/**
 * Windows 10 Mobile's brightness bar under the quick tiles: drag or tap along it, "auto" at the end. Before
 * "modify system settings" is allowed, a tap on it opens Android's page to allow it.
 */
@Composable
private fun BrightnessSlider(position: Float, auto: Boolean, allowed: Boolean, onMove: (Float) -> Unit, onAuto: () -> Unit, onAllow: () -> Unit) {
    val p = LocalPalette.current
    // Follows the finger while dragging; otherwise it follows the phone's setting
    var dragging by remember { mutableStateOf(false) }
    var local by remember { androidx.compose.runtime.mutableFloatStateOf(position) }
    val shown = if (dragging) local else position
    var width by remember { androidx.compose.runtime.mutableIntStateOf(1) }
    fun at(x: Float) = (x / width).coerceIn(0f, 1f)
    val track = if (p.dark) Color(0xFF2B2B2B) else Color(0xFFD6D6D6)
    if (!allowed) {
        // Not allowed yet: the empty bar with its hint on a line of its own under it, the whole row a tap target
        Row(
            Modifier.fillMaxWidth().plainClick(tr("Allow brightness control"), onAllow).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Glyph(Glyphs.sun, p.fg, 18.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(track))
                BasicText(tr("tap to allow brightness control"), style = textStyle(12, color = p.muted), maxLines = 1)
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(Glyphs.sun, p.fg, 18.dp)
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .weight(1f)
                .height(28.dp)
                .onSizeChanged { width = it.width.coerceAtLeast(1) }
                .then(
                    Modifier
                        .semantics { contentDescription = tr("Brightness {0}%", (shown * 100).roundToInt()) }
                        .pointerInput(Unit) { detectTapGestures { o -> onMove(at(o.x)) } }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { o -> dragging = true; local = at(o.x); onMove(local) },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false }
                            ) { change, _ -> local = at(change.position.x); onMove(local) }
                        }
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp).background(track))
            Box(Modifier.fillMaxWidth(shown).height(4.dp).background(p.accent))
            Box(
                Modifier
                    .graphicsLayer { translationX = shown * (width - 10.dp.toPx()) }
                    .size(width = 10.dp, height = 24.dp)
                    .background(p.fg)
            )
        }
        Spacer(Modifier.width(12.dp))
        BasicText(
            tr("auto"),
            style = textStyle(13, FontWeight.SemiBold, if (auto) p.accentText else p.muted),
            modifier = Modifier.plainClick(if (auto) tr("Automatic brightness on") else tr("Automatic brightness off"), onAuto).padding(vertical = 6.dp)
        )
    }
}

// ---------------------------------------------------------------- notes

@Composable
fun NotesApp(state: LauncherState, onClose: () -> Unit) {
    val p = LocalPalette.current
    var editing by remember { mutableStateOf<QuickNote?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    val now = remember(state.notes.size, editorOpen) { System.currentTimeMillis() }
    Box(Modifier.fillMaxSize()) {
        MetroPage(
            app = tr("notes"),
            pivots = listOf(tr("notes")),
            onBack = onClose,
            turnstile = state.animations,
            actions = listOf(BarAction(Glyphs.plus, tr("new")) { editing = null; editorOpen = true })
        ) {
            if (state.notes.isEmpty()) Hint(tr("No notes yet. Tap new to write one. The newest note shows on the notes tile."))
            state.notes.toList().forEach { n ->
                val first = n.text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim()
                val rest = n.text.trim().removePrefix(first).trim()
                Row(Modifier.fillMaxWidth().plainClick(first) { editing = n; editorOpen = true }) {
                    Box(Modifier.width(5.dp).heightIn(min = 52.dp).background(p.accent))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        BasicText(first, style = textStyle(22, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (rest.isNotEmpty()) BasicText(rest, style = textStyle(15, color = p.fg.copy(alpha = 0.8f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        BasicText(agoText(n.updated, now), style = textStyle(12, color = p.muted))
                    }
                }
            }
        }
        if (editorOpen) NoteEditor(state, editing) { editorOpen = false }
    }
}

@Composable
private fun NoteEditor(state: LauncherState, note: QuickNote?, onClose: () -> Unit) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf(note?.text.orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (note == null) runCatching { focus.requestFocus() } }
    // Home pressed mid-note closes the page without back: the note is saved then too
    val handled = remember { booleanArrayOf(false) }
    val latestText = rememberUpdatedState(text)
    DisposableEffect(Unit) {
        onDispose { if (!handled[0]) state.saveNote(note?.id ?: 0L, latestText.value.trimEnd()) }
    }
    fun saveAndClose() {
        handled[0] = true
        state.saveNote(note?.id ?: 0L, text.trimEnd())
        onClose()
    }
    Box(Modifier.fillMaxSize().imePadding()) {
        MetroPage(
            app = tr("notes"),
            pivots = listOf(if (note == null) tr("new note") else tr("note")),
            onBack = ::saveAndClose,
            turnstile = state.animations,
            actions = listOf(
                BarAction(Glyphs.trash, tr("delete")) { handled[0] = true; note?.let { state.deleteNote(it.id) }; onClose() },
                BarAction(Glyphs.back, tr("save")) { saveAndClose() }
            )
        ) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                textStyle = textStyle(20, FontWeight.Light, p.fg),
                cursorBrush = SolidColor(p.accent),
                modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp).focusRequester(focus).semantics { contentDescription = tr("Note") },
                decorationBox = { inner ->
                    Box {
                        if (text.isEmpty()) BasicText(tr("Write something"), style = textStyle(20, FontWeight.Light, p.muted))
                        inner()
                    }
                }
            )
        }
    }
}

// ---------------------------------------------------------------- data sense

/** Data Sense, as on Windows Phone 8.1: mobile data used in this period against a limit, and which apps used it. */
@Composable
fun DataSenseApp(state: LauncherState, live: LiveInfo, actions: LauncherActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    // Read again on opening, after coming back from Android's settings, and when the start day changes
    LaunchedEffect(state.resumeSignal, state.dataCycleDay) { live.refreshData() }
    val d = live.dataUsage
    val apps by produceState<List<com.winlauncher.app.core.DataUsage.AppUse>?>(null, state.resumeSignal, state.dataCycleDay, d != null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.winlauncher.app.core.DataUsage.apps(context, state.dataCycleDay) }
    }
    fun open(vararg intents: Intent) { intents.firstOrNull { actions.startIntent(it) } }
    MetroPage(
        app = tr("data sense"),
        pivots = listOf(tr("this month"), tr("apps")),
        onBack = onClose,
        turnstile = state.animations,
        actions = listOf(
            BarAction(Glyphs.gear, tr("settings")) { open(Intent(Settings.ACTION_DATA_USAGE_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        )
    ) { page ->
        if (d == null) {
            Hint(tr("Data Sense needs usage access to count the data apps use. Android shares these numbers only through that switch. Nothing leaves your phone."))
            MetroButton(tr("allow usage access"), state.rounded) { open(*com.winlauncher.app.core.StorageBreakdown.accessIntents(context).toTypedArray()) }
            return@MetroPage
        }
        val limit = state.dataLimitMb * 1_000_000L
        if (page == 0) {
            Row(verticalAlignment = Alignment.Bottom) {
                Big(com.winlauncher.app.core.DataUsage.text(d.mobile), 72)
                Spacer(Modifier.width(8.dp))
                BasicText(tr("mobile data"), style = textStyle(22, FontWeight.Light, p.muted), modifier = Modifier.padding(bottom = 12.dp))
            }
            if (limit > 0L) {
                val f = d.mobile.toFloat() / limit
                MetroBar(f.coerceIn(0f, 1f), 14.dp, if (f >= 0.9f) Color(0xFFE51400) else p.accent)
                Muted(
                    when {
                        f >= 1f -> tr("Over your limit of {0}.", com.winlauncher.app.core.DataUsage.text(limit))
                        f >= 0.9f -> tr("Near your limit: {0} left of {1}.", com.winlauncher.app.core.DataUsage.text(limit - d.mobile), com.winlauncher.app.core.DataUsage.text(limit))
                        else -> tr("{0} left of {1}.", com.winlauncher.app.core.DataUsage.text(limit - d.mobile), com.winlauncher.app.core.DataUsage.text(limit))
                    }
                )
            }
            StatSquares(
                listOf(
                    tr("Today") to com.winlauncher.app.core.DataUsage.text(d.mobileToday),
                    tr("Wi-fi") to com.winlauncher.app.core.DataUsage.text(d.wifi),
                    tr("Days left") to d.daysLeft.toString(),
                    tr("Per day left") to if (limit > d.mobile) com.winlauncher.app.core.DataUsage.text((limit - d.mobile) / d.daysLeft) else "-"
                ),
                state.rounded
            )
            DataSenseOptions(state, live, actions)
        } else {
            val list = apps
            when {
                list == null -> MetroLoading(tr("Counting..."))
                list.isEmpty() -> Hint(tr("No mobile data used in this period yet."))
                else -> {
                    val top = list.first().bytes.coerceAtLeast(1L)
                    list.take(40).forEach { a ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BasicText(a.label, style = textStyle(19, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(10.dp))
                                Muted(com.winlauncher.app.core.DataUsage.text(a.bytes), 14)
                            }
                            Spacer(Modifier.height(4.dp))
                            MetroBar(a.bytes.toFloat() / top, 4.dp)
                        }
                    }
                }
            }
        }
    }
}

/** The limit and the day a new period starts: on the Data Sense page and in Win Settings. */
@Composable
internal fun DataSenseOptions(state: LauncherState, live: LiveInfo, actions: LauncherActions) {
    SectionTitle(tr("Monthly limit"))
    ListPicker(
        listOf(tr("No limit") to 0) + listOf(500, 1000, 2000, 3000, 5000, 10_000, 15_000, 20_000, 30_000, 50_000, 100_000).map { com.winlauncher.app.core.DataUsage.text(it * 1_000_000L) to it },
        state.dataLimitMb, state.rounded
    ) { state.dataLimitMb = it }
    SectionTitle(tr("New period starts on"))
    ListPicker((1..28).map { tr("day {0}", it) to it }, state.dataCycleDay, state.rounded) { state.dataCycleDay = it; live.refreshData() }
    Hint(tr("The tile warns you near your limit. Win Launcher only counts: to stop mobile data at the limit, use Android's own data warning and limit."))
    ActionRow(tr("Android's data warning and limit"), tr("Opens the phone's own mobile data settings.")) {
        listOf(Intent(Settings.ACTION_DATA_USAGE_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS)).firstOrNull { actions.startIntent(it) }
    }
}

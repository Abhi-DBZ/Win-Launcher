package com.winlauncher.app.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.WeatherRepository
import com.winlauncher.app.data.Background
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.TileSize
import com.winlauncher.app.data.WEATHER_TILE
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.winlauncher.app.core.tr

private const val PAGES = 6

/**
 * The first-run guide: hello, colours, how it works, built-in apps, live tiles, home app. Everything on it can be
 * skipped and changed later in Win Settings, where the guide can also be opened again.
 */
@Composable
fun WelcomeScreen(
    state: LauncherState,
    live: LiveInfo,
    weather: WeatherRepository,
    onRequestPermission: (String) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onDone: () -> Unit,
    onRequestPermissions: (List<String>) -> Unit = {},
    onSetLock: (Boolean) -> Unit = {}
) {
    val p = LocalPalette.current
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    // Permissions and the home app change while this is open; resumeSignal moves after each, so read it to redraw
    @Suppress("UNUSED_VARIABLE") val permissionTick = state.resumeSignal
    BackHandler(enabled = pager.currentPage > 0) {
        scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
    }

    // pointerInput: taps on bare parts of the guide must not reach Start underneath
    Column(Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) { detectTapGestures { } }) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        BasicText(
            tr("WIN LAUNCHER"),
            style = textStyle(13, FontWeight.SemiBold, p.muted).copy(letterSpacing = 1.sp),
            modifier = Modifier.padding(start = 20.dp, top = 18.dp)
        )
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                when (page) {
                    0 -> HelloPage(pager, page, state)
                    1 -> ColoursPage(pager, page, state)
                    2 -> HowPage(pager, page, state, onSetLock)
                    3 -> AppsPage(pager, page, state)
                    4 -> LivePage(pager, page, state, live, weather, onRequestPermission, onRequestPermissions, onOpenNotificationAccess) {
                        scope.launch { weather.refresh(force = true) }
                    }
                    else -> DonePage(pager, page, state, onOpenHomeSettings, onRequestPermission, onDone)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        BottomBar(
            page = pager.currentPage,
            rounded = state.rounded,
            onSkip = onDone,
            onNext = {
                if (pager.currentPage >= PAGES - 1) onDone()
                else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }
        )
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

/** A big light title that slides a little faster than its page, like the old panorama headers. */
@Composable
private fun PageTitle(pager: PagerState, page: Int, text: String) {
    val p = LocalPalette.current
    BasicText(
        text,
        style = textStyle(48, FontWeight.Light, p.fg),
        maxLines = 1,
        modifier = Modifier.padding(top = 4.dp).graphicsLayer {
            val off = (pager.currentPage - page) + pager.currentPageOffsetFraction
            translationX = off * 90.dp.toPx()
        }
    )
}

@Composable
private fun Body(text: String) {
    val p = LocalPalette.current
    BasicText(text, style = textStyle(17, SemiLight, p.fg).copy(lineHeight = 24.sp))
}

@Composable
private fun HelloPage(pager: PagerState, page: Int, state: LauncherState) {
    PageTitle(pager, page, tr("hello"))
    TileMosaic(state)
    Body(
        tr("Win Launcher brings back the Start screen: live tiles in your colour, a turnstile when ") +
            tr("apps open, and every app one swipe away.")
    )
    Hint(tr("This takes a minute. Everything here can be changed later in Win Settings."))
}

@Composable
private fun ColoursPage(pager: PagerState, page: Int, state: LauncherState) {
    PageTitle(pager, page, tr("your colours"))
    MiniStart(state)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Accent colour"), Accents.firstOrNull { it.second == state.accent }?.first?.let { tr(it) })
        SwatchGrid(Accents, state.accent, state.rounded) { state.accent = it }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Background"))
        ChipRow(listOf(tr("Dark") to Background.Dark, tr("Light") to Background.Light), state.background, state.rounded) {
            state.background = it
        }
        Hint(tr("A photo of your own behind the tiles is in Win Settings."))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Tile corners"))
        ChipRow(listOf(tr("Square") to false, tr("Rounded") to true), state.rounded, state.rounded) { state.rounded = it }
    }
}

@Composable
private fun HowPage(pager: PagerState, page: Int, state: LauncherState, onSetLock: (Boolean) -> Unit) {
    PageTitle(pager, page, tr("how it works"))
    GuideRow(null, state, tr("Tap a tile"), tr("Opens the app. The tiles swing away like a turnstile."))
    GuideRow(Glyphs.pencil, state, tr("Hold a tile"), tr("Edit mode: drag it to a new place, or use its buttons to resize it, unpin it, or change its name, icon and colours."))
    GuideRow(Glyphs.folder, state, tr("Folders"), tr("Hold an empty spot on Start, add a tile, new folder. Tap a folder and it opens right there on Start."))
    GuideRow(Glyphs.plus, state, tr("Hold an empty spot"), tr("Add a widget or a tile, or go straight to Win Settings."))
    GuideRow(Glyphs.arrowCircle, state, tr("Swipe left"), tr("Every app from A to Z. Tap a letter to jump, type to search, hold an app to pin it to Start."))
    GuideRow(Glyphs.gear, state, tr("win settings"), tr("First in the app list, or its tile: colours, tiles, live tiles, weather, updates and more."))
    GuideRow(Glyphs.down, state, tr("Pull down on Start"), tr("The action center: quick settings, brightness and your notifications."))
    GuideRow(Glyphs.back, state, tr("Home or Back"), tr("Takes you to the top of Start."))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).background(LocalPalette.current.accent, shapeOf(state.rounded)), contentAlignment = Alignment.Center) {
            Glyph(Glyphs.lock, androidx.compose.ui.graphics.Color.White, 26.dp)
        }
        Spacer(Modifier.width(16.dp))
        Box(Modifier.weight(1f)) {
            SwitchRow(
                tr("Double-tap to lock"),
                tr("Double-tap empty space on Start to turn the screen off. Start goes black at once and the phone locks a few seconds later; fingerprint and banking apps keep working. Other ways: Win Settings > gestures+animations."),
                state.doubleTapLock, state.rounded
            ) { onSetLock(it) }
        }
    }
}

/** Win Launcher's own small apps: each one on, or the phone's own app instead. */
@Composable
private fun AppsPage(pager: PagerState, page: Int, state: LauncherState) {
    PageTitle(pager, page, tr("built-in apps"))
    Body(tr("Some tiles open Win Launcher's own apps, made to look like Windows Phone. Turn one off and its tile opens your phone's own app instead."))
    listOf(
        Triple(com.winlauncher.app.data.InnerApp.Phone, Glyphs.phone, tr("Phone") to tr("History, speed dial, contacts and a keypad.")),
        Triple(com.winlauncher.app.data.InnerApp.Clock, Glyphs.clock, tr("Clock") to tr("Alarms, world clocks, a timer and a stopwatch.")),
        Triple(com.winlauncher.app.data.InnerApp.Music, Glyphs.music, tr("Music") to tr("The song playing, with its controls and queue.")),
        Triple(com.winlauncher.app.data.InnerApp.Calendar, Glyphs.calendar, tr("Calendar") to tr("Your agenda for the days ahead.")),
        Triple(com.winlauncher.app.data.InnerApp.Calc, Glyphs.calculator, tr("Calculator") to tr("Standard, scientific and a unit converter.")),
        Triple(com.winlauncher.app.data.InnerApp.Notes, Glyphs.note, tr("Notes") to tr("Quick notes; the newest shows on its tile.")),
        Triple(com.winlauncher.app.data.InnerApp.Battery, Glyphs.battery, tr("Battery") to tr("Charge, time left and the charging speed.")),
        Triple(com.winlauncher.app.data.InnerApp.Storage, Glyphs.storage, tr("Storage") to tr("Free space, memory and clean-up shortcuts."))
    ).forEach { (app, glyph, text) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(LocalPalette.current.accent, shapeOf(state.rounded)), contentAlignment = Alignment.Center) {
                Glyph(glyph, androidx.compose.ui.graphics.Color.White, 22.dp)
            }
            Spacer(Modifier.width(14.dp))
            Box(Modifier.weight(1f)) {
                SwitchRow(text.first, text.second, state.isOn(app), state.rounded) { state.setOn(app, it) }
            }
        }
    }
    Hint(tr("Change these any time in Win Settings, or from a tile's edit page."))
}

@Composable
private fun LivePage(
    pager: PagerState,
    page: Int,
    state: LauncherState,
    live: LiveInfo,
    weather: WeatherRepository,
    onRequestPermission: (String) -> Unit,
    onRequestPermissions: (List<String>) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRefreshWeather: () -> Unit
) {
    PageTitle(pager, page, tr("live tiles"))
    Body(tr("Tiles turn over to show what is new: unread counts, the newest message, the song playing, your next event and the weather."))
    ActionRow(
        tr("Messages and music") + if (state.notificationAccess) "  ✓" else "",
        if (state.notificationAccess) tr("Allowed.") else tr("Tap to allow notification access. Counts and previews stay on your phone."),
        onOpenNotificationAccess
    )
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun has(perm: String) = androidx.core.content.ContextCompat.checkSelfPermission(ctx, perm) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val calls = has(Manifest.permission.READ_CALL_LOG) && has(Manifest.permission.READ_CONTACTS)
    ActionRow(
        tr("Calls and contacts") + if (calls) "  ✓" else "",
        if (calls) tr("Allowed. The phone app shows your calls, contacts and speed dial.")
        else tr("Tap so the phone app can show your recent calls and contacts. They stay on your phone.")
    ) { if (!calls) onRequestPermissions(listOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)) }
    val calendar = live.hasCalendarPermission()
    ActionRow(
        tr("Next event") + if (calendar) "  ✓" else "",
        if (calendar) tr("Allowed. The calendar tile shows what is next.") else tr("Tap to let the calendar tile show your next event.")
    ) { if (!calendar) onRequestPermission(Manifest.permission.READ_CALENDAR) }
    val located = weather.useLocation && weather.hasLocationPermission()
    ActionRow(
        tr("Weather") + if (located) "  ✓" else "",
        if (located) tr("Using your approximate location. A weather tile is on Start.")
        else tr("Tap to use your approximate location, or pick a city later in Win Settings.")
    ) {
        if (!state.isPinned(WEATHER_TILE)) state.pin(WEATHER_TILE, TileSize.Wide)
        weather.useLocation = true
        if (weather.hasLocationPermission()) onRefreshWeather() else onRequestPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    Hint(tr("All optional. Only the place goes out, to Open-Meteo, for the forecast."))
}

@Composable
private fun DonePage(pager: PagerState, page: Int, state: LauncherState, onOpenHomeSettings: () -> Unit, onRequestPermission: (String) -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    PageTitle(pager, page, tr("all set"))
    Body(tr("One last thing: make Win Launcher your home app, so the Home button brings you here."))
    ActionRow(
        tr("Home app") + if (state.isDefaultHome) "  ✓" else "",
        if (state.isDefaultHome) tr("Win Launcher is your home app.") else tr("Tap, then pick Win Launcher as the Home app."),
        onOpenHomeSettings
    )
    // Update notices need Android's notification permission from Android 13 on
    if (android.os.Build.VERSION.SDK_INT >= 33) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val told = com.winlauncher.app.core.UpdateJob.canNotify(ctx)
        ActionRow(
            tr("Tell me about updates") + if (told) "  ✓" else "",
            if (told) tr("A notification comes when a new version is out.") else tr("Tap to allow a notification when a new version of Win Launcher is out.")
        ) { if (!told) onRequestPermission(Manifest.permission.POST_NOTIFICATIONS) }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(p.accent, shapeOf(state.rounded))
            .plainClick(tr("Go to Start"), onDone),
        contentAlignment = Alignment.CenterStart
    ) {
        BasicText(tr("go to Start"), style = textStyle(20, SemiLight, androidx.compose.ui.graphics.Color.White), modifier = Modifier.padding(start = 16.dp))
    }
    Hint(tr("You can open this guide again from Win Settings."))
}

@Composable
private fun BottomBar(page: Int, rounded: Boolean, onSkip: () -> Unit, onNext: () -> Unit) {
    val p = LocalPalette.current
    val last = page >= PAGES - 1
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(88.dp)) {
            if (!last) BasicText(
                tr("skip"),
                style = textStyle(16, color = p.muted),
                modifier = Modifier.plainClick(tr("Skip the guide"), onSkip).padding(12.dp)
            )
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
            repeat(PAGES) { i ->
                val c by animateColorAsState(if (i == page) p.fg else p.muted.copy(alpha = 0.45f), label = "dot")
                Box(Modifier.padding(horizontal = 4.dp).size(if (i == page) 9.dp else 7.dp).background(c, shapeOf(rounded, 5)))
            }
        }
        Box(Modifier.width(88.dp), contentAlignment = Alignment.CenterEnd) {
            BasicText(
                if (last) tr("done") else tr("next"),
                style = textStyle(16, FontWeight.SemiBold, p.fg),
                modifier = Modifier.plainClick(if (last) tr("Done") else tr("Next page"), onNext).padding(12.dp)
            )
        }
    }
}

/** One gesture: a small tile (null glyph = a looping turnstile demo), then what it does. */
@Composable
private fun GuideRow(glyph: ImageVector?, state: LauncherState, title: String, text: String) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(52.dp)) {
            if (glyph == null) TurnstileDemo(state.rounded)
            else Box(Modifier.fillMaxSize().background(p.accent, shapeOf(state.rounded)), contentAlignment = Alignment.Center) {
                Glyph(glyph, androidx.compose.ui.graphics.Color.White, 26.dp)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(title, style = textStyle(17, FontWeight.SemiBold, p.fg))
            Hint(text)
        }
    }
}

/** A tile that swings out on its left edge and back, over and over. */
@Composable
private fun TurnstileDemo(rounded: Boolean) {
    val p = LocalPalette.current
    val t = rememberInfiniteTransition(label = "demo")
    val v by t.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 2600
                0f at 0
                0f at 1000
                1f at 1300 using LinearEasing
                1f at 1800
                0f at 2200 using FastOutSlowInEasing
            },
            RepeatMode.Restart
        ),
        label = "swing"
    )
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0.5f)
            rotationY = -80f * v
            alpha = 1f - 0.8f * v
            cameraDistance = 10f * density
        }.background(p.accent, shapeOf(rounded))
    )
}

private data class MosaicTile(val col: Int, val row: Int, val w: Int, val h: Int, val glyph: ImageVector)

private val Mosaic = listOf(
    MosaicTile(0, 0, 2, 2, Glyphs.clock),
    MosaicTile(2, 0, 1, 1, Glyphs.sun),
    MosaicTile(3, 0, 1, 1, Glyphs.photo),
    MosaicTile(2, 1, 2, 1, Glyphs.cloud),
    MosaicTile(0, 2, 1, 1, Glyphs.steps),
    MosaicTile(1, 2, 1, 1, Glyphs.battery),
    MosaicTile(2, 2, 2, 1, Glyphs.palette)
)

/** Tiles swing in one by one, then now and then one turns over, like Start's live tiles. */
@Composable
private fun TileMosaic(state: LauncherState) {
    val p = LocalPalette.current
    val swing = remember { Mosaic.map { Animatable(if (state.animations) 0f else 1f) } }
    val turn = remember { Mosaic.map { Animatable(0f) } }
    // Restarts when the guide comes back on screen; no timer runs while it is hidden
    LaunchedEffect(state.visible) {
        if (!state.animations || !state.visible) return@LaunchedEffect
        Mosaic.forEachIndexed { i, m ->
            launch {
                delay(250L + m.row * 110L + m.col * 55L)
                swing[i].animateTo(1f, tween(500, easing = FastOutSlowInEasing))
            }
        }
        delay(2200)
        var last = -1
        while (true) {
            val i = Mosaic.indices.filter { it != last }.random()
            last = i
            turn[i].animateTo(360f, tween(900, easing = FastOutSlowInEasing))
            turn[i].snapTo(0f)
            delay(1800)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 8.dp
        val unit: Dp = (maxWidth - gap * 3) / 4
        Box(Modifier.fillMaxWidth().height(unit * 3 + gap * 2)) {
            Mosaic.forEachIndexed { i, m ->
                val x = (unit + gap) * m.col
                val y = (unit + gap) * m.row
                val w = unit * m.w + gap * (m.w - 1)
                val h = unit * m.h + gap * (m.h - 1)
                Box(
                    Modifier
                        .offset(x, y)
                        .size(w, h)
                        .graphicsLayer {
                            val s = swing[i].value
                            // Hinged on the left edge of the mosaic, like the turnstile
                            transformOrigin = TransformOrigin(-x.toPx() / w.toPx(), 0.5f)
                            rotationY = -80f * (1f - s)
                            rotationX = turn[i].value
                            alpha = s
                            cameraDistance = 14f * density
                        }
                        .background(p.accent, shapeOf(state.rounded)),
                    contentAlignment = Alignment.Center
                ) {
                    val r = turn[i].value
                    Box(Modifier.graphicsLayer { alpha = if (r > 90f && r < 270f) 0f else 1f }) {
                        Glyph(m.glyph, androidx.compose.ui.graphics.Color.White, if (m.w == 2 && m.h == 2) 48.dp else 26.dp)
                    }
                }
            }
        }
    }
}

/** A few tiles on the chosen background, to see the colours together. */
@Composable
private fun MiniStart(state: LauncherState) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().background(p.fg.copy(alpha = 0.06f), shapeOf(state.rounded)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val tile = Modifier.background(p.accent, shapeOf(state.rounded))
        Box(tile.size(84.dp), contentAlignment = Alignment.Center) { Glyph(Glyphs.clock, androidx.compose.ui.graphics.Color.White, 34.dp) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(tile.size(39.dp), contentAlignment = Alignment.Center) { Glyph(Glyphs.sun, androidx.compose.ui.graphics.Color.White, 20.dp) }
                Box(tile.size(39.dp), contentAlignment = Alignment.Center) { Glyph(Glyphs.photo, androidx.compose.ui.graphics.Color.White, 20.dp) }
            }
            Box(tile.size(84.dp, 39.dp), contentAlignment = Alignment.Center) { Glyph(Glyphs.steps, androidx.compose.ui.graphics.Color.White, 20.dp) }
        }
        Spacer(Modifier.weight(1f))
        BasicText(
            tr("Start"),
            style = textStyle(26, FontWeight.Light, p.fg),
            modifier = Modifier.align(Alignment.Bottom)
        )
    }
}

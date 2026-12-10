package com.winlauncher.app.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.winlauncher.app.core.AppItem
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.data.BATTERY_TILE
import com.winlauncher.app.data.CLOCK_TILE
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.Phase
import com.winlauncher.app.data.Placed
import com.winlauncher.app.data.Tile
import com.winlauncher.app.data.TileLayout
import com.winlauncher.app.data.TileSize
import com.winlauncher.app.service.LatestNote
import com.winlauncher.app.service.NotificationHub
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What one side of a tile shows. */
sealed interface Face {
    /** The app's icon, with the unread count beside it when there is one. */
    data class Iconic(val count: Int) : Face
    /** A big number or time, then a few short lines. */
    data class Text(val big: String?, val lines: List<Line>) : Face
}

data class Line(val text: String, val bold: Boolean = false)

data class TileModel(
    val tile: Tile,
    val app: AppItem?,
    val label: String,
    val front: Face,
    /** The face a live tile flips to; null for tiles with nothing more to show. */
    val back: Face?,
    /** Built-in tiles draw a line icon instead of an app icon. */
    val glyph: ImageVector?
)

// Turnstile timing, in ms
private const val ROW_STEP = 28f
private const val COL_STEP = 14f
private const val OUT_MS = 240f
private const val IN_MS = 320f

@Composable
fun StartScreen(
    state: LauncherState,
    repo: AppRepository,
    live: LiveInfo,
    apps: List<AppItem>,
    scroll: ScrollState,
    onTileLaunch: (TileModel, outTotalMs: Float) -> Unit,
    onOpenApps: () -> Unit,
    onOpenPersonalise: () -> Unit,
    onOpenHomeSettings: () -> Unit
) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val counts by NotificationHub.counts.collectAsState()
    val latest by NotificationHub.latest.collectAsState()
    val now = rememberMinuteClock(state.resumeSignal)
    val is24 = DateFormat.is24HourFormat(context)
    val byKey = remember(apps) { apps.associateBy { it.key } }

    // Tiles whose app is gone (or not loaded yet) stay saved but are not drawn
    val models: List<Pair<Int, TileModel>> = state.tiles.mapIndexedNotNull { i, t ->
        buildModel(t, byKey, repo, live, counts, latest, now, is24, state.liveTiles)?.let { i to it }
    }
    val cols = state.columns
    val packed = TileLayout.pack(models.map { it.second.tile.size }, cols)
    val delays = packed.placed.map { it.row * ROW_STEP + it.col * COL_STEP }
    val maxDelay = delays.maxOrNull() ?: 0f
    val outTotal = maxDelay + 90f + OUT_MS
    SideEffect { state.inTotalMs = maxDelay + IN_MS }

    // Live tiles flip one at a time, at random, every few seconds
    val flips = remember { mutableStateMapOf<Long, Boolean>() }
    val flippable = models.filter { it.second.back != null && it.second.tile.size != TileSize.Small }.map { it.second.tile.id }
    val flippableNow = rememberUpdatedState(flippable)
    LaunchedEffect(state.liveTiles) {
        flips.clear()
        if (!state.liveTiles) return@LaunchedEffect
        var last = -1L
        while (true) {
            delay(2600)
            if (state.phase != Phase.Idle || state.editingId != null) continue
            val ids = flippableNow.value
            if (ids.isEmpty()) continue
            val id = ids.filter { it != last || ids.size == 1 }.random()
            last = id
            flips[id] = !(flips[id] ?: false)
        }
    }

    val photo = if (state.background == com.winlauncher.app.data.Background.Photo) state.photo else null
    val screen = LocalScreenSize.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = constraints.maxWidth.toFloat()
        val margin = with(density) { 12.dp.toPx() }
        val gap = with(density) { 8.dp.toPx() }
        val unit = (widthPx - 2 * margin - (cols - 1) * gap) / cols
        val step = unit + gap
        val gridHeight = with(density) { max(0f, packed.rows * step - gap).toDp() }

        Column(Modifier.fillMaxSize().verticalScroll(scroll, enabled = state.phase == Phase.Idle)) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Spacer(Modifier.height(28.dp))
            if (!state.isDefaultHome) {
                DefaultHomeCard(state.rounded, onOpenHomeSettings)
                Spacer(Modifier.height(16.dp))
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(gridHeight)
                    .pointerInput(state.editingId != null, packed, step) {
                        // A tap on empty space ends edit mode
                        detectTapGestures { o ->
                            if (state.editingId != null &&
                                TileLayout.indexAt(packed, o.y / step, (o.x - margin) / step) < 0
                            ) state.editingId = null
                        }
                    }
            ) {
                models.forEachIndexed { vi, (stateIndex, m) ->
                    val placed = packed.placed[vi]
                    val x = margin + placed.col * step
                    val y = placed.row * step
                    key(m.tile.id) {
                        TileView(
                            m = m,
                            placed = placed,
                            x = x, y = y,
                            wPx = placed.w * unit + (placed.w - 1) * gap,
                            hPx = placed.h * unit + (placed.h - 1) * gap,
                            delayMs = if (m.tile.id == state.launchId) maxDelay + 90f else delays[vi],
                            state = state,
                            repo = repo,
                            photo = photo,
                            screen = screen,
                            flipped = flips[m.tile.id] == true && state.liveTiles,
                            onTap = {
                                if (state.editingId != null) state.editingId = m.tile.id
                                else if (state.phase == Phase.Idle) onTileLaunch(m, outTotal)
                            },
                            onLongPress = { if (state.phase == Phase.Idle) state.editingId = m.tile.id },
                            onDrop = { center ->
                                val target = TileLayout.indexAt(packed, center.y / step, (center.x - margin) / step)
                                val to = when {
                                    target >= 0 -> models[target].first
                                    center.y >= packed.rows * step -> models.last().first
                                    else -> -1
                                }
                                if (to >= 0) state.move(stateIndex, to)
                            }
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.plainClick(onClick = onOpenPersonalise).padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Glyph(Glyphs.palette, p.fg, 24.dp)
                    Spacer(Modifier.width(10.dp))
                    BasicText("personalise", style = textStyle(16, color = p.fg))
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(48.dp).plainClick("All apps", onOpenApps), contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.arrowCircle, p.fg, 40.dp)
                }
            }
            Spacer(Modifier.height(48.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

@Composable
private fun DefaultHomeCard(rounded: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .border(2.dp, p.accent, shapeOf(rounded))
            .plainClick(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        BasicText("Make Win Launcher your home app", style = textStyle(16, FontWeight.SemiBold, p.fg))
        Hint("Tap here, then pick Win Launcher as the Home app.")
    }
}

@Composable
private fun TileView(
    m: TileModel,
    placed: Placed,
    x: Float,
    y: Float,
    wPx: Float,
    hPx: Float,
    delayMs: Float,
    state: LauncherState,
    repo: AppRepository,
    photo: ImageBitmap?,
    screen: IntSize,
    flipped: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onDrop: (Offset) -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val editing = state.editingId != null
    val selected = state.editingId == m.tile.id
    val small = placed.w == 1
    val target = IntOffset(x.roundToInt(), y.roundToInt())

    // Tiles glide to their new place after a resize, unpin, drop or column change
    val pos = remember { Animatable(target, IntOffset.VectorConverter) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(target) { if (!dragging) pos.animateTo(target, spring(stiffness = 500f)) }

    val editScale by animateFloatAsState(if (!editing) 1f else if (selected) 1.05f else 0.9f, label = "editScale")
    val editAlpha by animateFloatAsState(if (!editing || selected) 1f else 0.55f, label = "editAlpha")

    // Tilt: the tile leans toward the finger; a press near the middle just sinks
    var press by remember { mutableStateOf<Offset?>(null) }
    val pr = press
    val flat = pr == null || (abs(pr.x / wPx - 0.5f) < 0.18f && abs(pr.y / hPx - 0.5f) < 0.18f)
    val tiltX by animateFloatAsState(if (pr == null || flat) 0f else (0.5f - pr.y / hPx) * 18f, tween(120), label = "tiltX")
    val tiltY by animateFloatAsState(if (pr == null || flat) 0f else (pr.x / wPx - 0.5f) * 18f, tween(120), label = "tiltY")
    val sink by animateFloatAsState(if (pr == null) 1f else if (flat) 0.95f else 0.98f, tween(120), label = "sink")

    val flip by animateFloatAsState(if (flipped) 180f else 0f, tween(800, easing = FastOutSlowInEasing), label = "flip")
    val rootPos = remember { mutableStateOf(Offset.Zero) }
    val white = state.whiteIcons
    val icon by produceState<ImageBitmap?>(null, m.app?.key, white) {
        value = m.app?.let { repo.icon(it, white) }
    }
    val shape = shapeOf(state.rounded)
    val wDp = with(density) { wPx.toDp() }
    val hDp = with(density) { hPx.toDp() }

    Box(
        Modifier
            .offset { if (dragging) target + drag.round() else pos.value }
            .size(wDp, hDp)
            .zIndex(if (dragging) 10f else if (selected) 5f else 0f)
            .onGloballyPositioned { rootPos.value = it.positionInRoot() }
            .graphicsLayer {
                val prog = turnstileProgress(state, delayMs)
                if (prog > 0f) {
                    // Hinge on the left edge of the screen, like a turnstile
                    transformOrigin = TransformOrigin(-x / wPx, 0.5f)
                    rotationY = -80f * prog
                    cameraDistance = 14f * density.density
                }
                scaleX = editScale
                scaleY = editScale
                alpha = editAlpha * (1f - prog)
            }
            .semantics {
                contentDescription = m.label
                role = Role.Button
                onClick { onTap(); true }
                onLongClick { onLongPress(); true }
            }
            .pointerInput(m.tile.id, editing, state.animations) {
                detectTapGestures(
                    onPress = { o ->
                        if (!editing && state.animations) press = o
                        tryAwaitRelease()
                        press = null
                    },
                    onTap = { onTap() },
                    onLongPress = { press = null; onLongPress() }
                )
            }
            .pointerInput(m.tile.id, editing) {
                if (!editing) return@pointerInput
                detectDragGestures(
                    onDragStart = { dragging = true; state.editingId = m.tile.id },
                    onDrag = { change, amount -> change.consume(); drag += amount },
                    onDragEnd = {
                        val dropped = target + drag.round()
                        scope.launch { pos.snapTo(dropped) }
                        onDrop(Offset(x + drag.x + wPx / 2f, y + drag.y + hPx / 2f))
                        drag = Offset.Zero
                        dragging = false
                    },
                    onDragCancel = { drag = Offset.Zero; dragging = false }
                )
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationX = tiltX
                    rotationY = tiltY
                    scaleX = sink
                    scaleY = sink
                    cameraDistance = 8f * density.density
                }
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationX = flip
                        cameraDistance = 14f * density.density
                    }
            ) {
                val showBack = flip > 90f && m.back != null && !small
                val face = if (small) Face.Iconic((m.front as? Face.Iconic)?.count ?: 0) else if (showBack) m.back!! else m.front
                Box(Modifier.fillMaxSize().graphicsLayer { rotationX = if (showBack) 180f else 0f }) {
                    FaceView(face, m, icon, small, hDp.value, wDp.value, shape, photo, screen, rootPos)
                }
            }
        }
        if (selected) {
            val btn = min(36f, min(wDp.value, hDp.value) / 2.3f).dp
            EditButton(Glyphs.close, "Unpin ${m.label}", btn, Modifier.align(Alignment.TopEnd).padding(3.dp)) {
                state.unpin(m.tile.id)
            }
            EditButton(Glyphs.resize, "Resize ${m.label}", btn, Modifier.align(Alignment.BottomEnd).padding(3.dp)) {
                state.resize(m.tile.id)
            }
        }
    }
}

/** 0 = in place, 1 = swung away. Read inside graphicsLayer, so only the layer redraws. */
private fun turnstileProgress(state: LauncherState, delayMs: Float): Float {
    val t = state.turnstile.value
    return when (state.phase) {
        Phase.Idle -> 0f
        Phase.Out -> {
            val local = ((t - delayMs) / OUT_MS).coerceIn(0f, 1f)
            local * local
        }
        Phase.In -> {
            val local = ((t - delayMs) / IN_MS).coerceIn(0f, 1f)
            val eased = 1f - (1f - local) * (1f - local) * (1f - local)
            1f - eased
        }
    }
}

@Composable
private fun EditButton(icon: ImageVector, label: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(p.fg)
            .plainClick(label, onClick),
        contentAlignment = Alignment.Center
    ) {
        Glyph(icon, p.bg, size * 0.5f)
    }
}

@Composable
private fun FaceView(
    face: Face,
    m: TileModel,
    icon: ImageBitmap?,
    small: Boolean,
    hDp: Float,
    wDp: Float,
    shape: androidx.compose.ui.graphics.Shape,
    photo: ImageBitmap?,
    screen: IntSize,
    rootPos: State<Offset>
) {
    val p = LocalPalette.current
    val bgModifier = if (photo != null && screen.width > 0) {
        Modifier.drawBehind {
            // One picture across all of Start: each tile shows its own slice of it
            val s = max(screen.width / photo.width.toFloat(), screen.height / photo.height.toFloat())
            val dw = (photo.width * s).roundToInt()
            val dh = (photo.height * s).roundToInt()
            val origin = rootPos.value
            drawImage(
                photo,
                dstOffset = IntOffset(((screen.width - dw) / 2f - origin.x).roundToInt(), ((screen.height - dh) / 2f - origin.y).roundToInt()),
                dstSize = IntSize(dw, dh)
            )
            drawRect(Color.Black.copy(alpha = 0.18f))
        }
    } else Modifier.background(p.accent)

    Box(Modifier.fillMaxSize().clip(shape).then(bgModifier)) {
        when (face) {
            is Face.Iconic -> {
                val iconDp = if (small) wDp * 0.46f else min(wDp, hDp) * 0.32f
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        m.glyph != null -> Glyph(m.glyph, Color.White, iconDp.dp)
                        icon != null -> Image(icon, contentDescription = null, modifier = Modifier.size(iconDp.dp))
                    }
                    if (face.count > 0) {
                        Spacer(Modifier.width(6.dp))
                        BasicText(
                            if (face.count > 99) "99+" else face.count.toString(),
                            style = textStyle((iconDp * 0.62f).roundToInt().coerceAtLeast(11), FontWeight.Light, Color.White)
                        )
                    }
                }
            }
            is Face.Text -> {
                val lineSize = if (hDp > 150f) 14 else 12
                Column(
                    Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    face.big?.let {
                        BasicText(
                            it,
                            style = textStyle(min(hDp * 0.26f, 46f).roundToInt(), FontWeight.Light, Color.White)
                                .copy(lineHeight = (min(hDp * 0.26f, 46f) * 1.08f).sp),
                            maxLines = 1
                        )
                    }
                    face.lines.forEach { line ->
                        BasicText(
                            line.text,
                            style = textStyle(if (line.bold) lineSize + 1 else lineSize, if (line.bold) FontWeight.SemiBold else FontWeight.Normal, Color.White),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (!small) {
            BasicText(
                m.label,
                style = textStyle(13, SemiLight, Color.White),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = 9.dp, bottom = 6.dp)
            )
        }
    }
}

@Composable
private fun rememberMinuteClock(resumeSignal: Int): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(resumeSignal) {
        while (true) {
            val n = System.currentTimeMillis()
            now = n
            delay(60_000L - n % 60_000L + 50L)
        }
    }
    return now
}

private fun fmt(pattern: String, ms: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ms))

private fun dayLabel(ms: Long, now: Long): String {
    val a = Calendar.getInstance().apply { timeInMillis = now }
    val b = Calendar.getInstance().apply { timeInMillis = ms }
    val days = (b.get(Calendar.YEAR) - a.get(Calendar.YEAR)) * 366 + b.get(Calendar.DAY_OF_YEAR) - a.get(Calendar.DAY_OF_YEAR)
    return when (days) {
        0 -> "Today"
        1 -> "Tomorrow"
        else -> fmt("EEEE", ms)
    }
}

private fun buildModel(
    t: Tile,
    byKey: Map<String, AppItem>,
    repo: AppRepository,
    live: LiveInfo,
    counts: Map<String, Int>,
    latest: Map<String, LatestNote>,
    now: Long,
    is24: Boolean,
    liveOn: Boolean
): TileModel? {
    val timePattern = if (is24) "H:mm" else "h:mm"
    val alarm = live.nextAlarmMs
    val alarmFace = alarm?.let { Face.Text(fmt(timePattern, it), listOf(Line("Next alarm", true), Line(dayLabel(it, now)))) }
    when (t.key) {
        CLOCK_TILE -> return TileModel(
            t, null, "Clock",
            front = Face.Text(fmt(timePattern, now), listOf(Line(fmt("EEEE", now)), Line(fmt("d MMMM", now)))),
            back = if (liveOn) alarmFace else null,
            glyph = Glyphs.clock
        )
        BATTERY_TILE -> {
            val b = live.battery
            return TileModel(
                t, null, "Battery",
                front = Face.Text(b?.let { "${it.level}%" } ?: "", listOf(Line(if (b?.charging == true) "charging" else "battery"))),
                back = if (liveOn && b != null) Face.Text(
                    null,
                    listOf(
                        Line("Battery", true),
                        Line(if (b.charging) "Charging" else "Not charging"),
                        Line("${b.tempC.roundToInt()}°C")
                    )
                ) else null,
                glyph = if (b?.charging == true) Glyphs.bolt else Glyphs.battery
            )
        }
    }
    val app = byKey[t.key] ?: return null
    val pkg = app.packageName
    val count = if (app.isMainUser && liveOn) counts[pkg] ?: 0 else 0
    val note = if (app.isMainUser && liveOn) latest[pkg] else null
    val playing = live.nowPlaying?.takeIf { liveOn && it.packageName == pkg }
    val isCalendar = pkg == repo.calendarPackage
    val front: Face = if (isCalendar && liveOn) Face.Text(fmt("d", now), listOf(Line(fmt("EEEE", now)))) else Face.Iconic(count)
    val back: Face? = when {
        !liveOn -> null
        playing != null -> Face.Text(null, listOf(Line("Now playing", true), Line(playing.title), Line(playing.artist)).filter { it.text.isNotBlank() })
        note != null -> Face.Text(null, listOf(Line(note.title.ifBlank { app.label }, true), Line(note.text)).filter { it.text.isNotBlank() })
        pkg == repo.clockPackage && alarmFace != null -> alarmFace
        isCalendar -> Face.Iconic(count)
        else -> null
    }
    return TileModel(t, app, app.label, front, back, null)
}

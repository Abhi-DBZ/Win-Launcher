package com.winlauncher.app.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import com.winlauncher.app.data.PEOPLE_TILE
import com.winlauncher.app.data.SETTINGS_TILE
import com.winlauncher.app.data.MUSIC_TILE
import com.winlauncher.app.data.ME_TILE
import com.winlauncher.app.data.QUICK_TILE
import com.winlauncher.app.data.NOTES_TILE
import com.winlauncher.app.data.CALC_TILE
import com.winlauncher.app.data.InnerApp
import com.winlauncher.app.data.QuickNote
import com.winlauncher.app.data.Person
import com.winlauncher.app.data.isFolderKey
import com.winlauncher.app.data.parseShortcut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import com.winlauncher.app.data.AppCustom
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.WeatherParser
import com.winlauncher.app.core.WeatherRepository
import com.winlauncher.app.data.PHOTOS_TILE
import com.winlauncher.app.data.STEPS_TILE
import com.winlauncher.app.data.STORAGE_TILE
import com.winlauncher.app.data.WEATHER_TILE
import com.winlauncher.app.data.BATTERY_TILE
import com.winlauncher.app.data.CLOCK_TILE
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.Phase
import com.winlauncher.app.data.Packed
import com.winlauncher.app.data.Placed
import com.winlauncher.app.data.Tile
import com.winlauncher.app.data.TileLayout
import com.winlauncher.app.data.TileSize
import com.winlauncher.app.service.LatestNote
import com.winlauncher.app.service.NotificationHub
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.clipToBounds
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.winlauncher.app.core.tr

/** What one side of a tile shows. */
sealed interface Face {
    /**
     * The app's icon, with the unread count beside it when there is one, and a small preview of
     * the newest message ([from]: [text]) on medium and wide tiles.
     */
    data class Iconic(val count: Int, val from: String? = null, val text: String? = null) : Face
    /** A big number or time, then a few short lines. */
    /** [hero]: the big text fills the tile and the lines stand under it, in place of the name (the clock). */
    data class Text(val big: String?, val lines: List<Line>, val hero: Boolean = false) : Face
    /** A folder: small icons of the apps inside, and their unread total. */
    data class Folder(val apps: List<AppItem>, val count: Int) : Face
    /** The people tile: favourite contacts' photos. */
    data class People(val people: List<Person>) : Face
    /** One person's tile: their photo (or initials); tap for call, message and their card. */
    data class Contact(val person: Person) : Face
    /** The back of a tile with nothing new: its icon small, its name big (Win Settings > live tiles). */
    data object Brand : Face
    /** An Android widget, drawn by its app. */
    data class Widget(val id: Int) : Face
    /** A music app's tile while it plays (or is paused): album art, song, and controls. */
    /** [last]: nothing plays, this is the last song (only a play button, which goes on with it). */
    data class Music(val title: String, val artist: String, val playing: Boolean, val art: ImageBitmap?, val last: Boolean = false) : Face
}

/** A tile's place on screen (root coordinates) for the wallpaper look's see-through holes. */
private data class Hole(val rect: Rect, val delayMs: Float)

data class Line(val text: String, val bold: Boolean = false, val maxLines: Int = 1)

data class TileModel(
    val tile: Tile,
    val app: AppItem?,
    val label: String,
    val front: Face,
    /** The face a live tile flips to; null for tiles with nothing more to show. */
    val back: Face?,
    /** Built-in tiles draw a line icon instead of an app icon. */
    val glyph: ImageVector?,
    /** Icon the user picked: "pack:<package>/<name>" from an icon pack, "file:<name>" from the gallery. */
    val iconSpec: String? = null,
    /** The icon is a gallery picture that covers the whole tile. */
    val pictureFill: Boolean = false,
    /** The user's tile colour, null for the accent (or the photo). */
    val tileColor: Color? = null,
    /** Colour of the name and the text on the tile. */
    val textColor: Color = Color.White,
    /** Icon size, 1 = normal. */
    val iconScale: Float = 1f,
    /** The user turned this tile's live updates off: no flip, no photo cycling. */
    val still: Boolean = false,
    /** The newest message, when it can be answered from Start. */
    val reply: LatestNote? = null,
    /** How the other side comes in: null = flip, "slide" or "peek" (see AppCustom.anim). */
    val anim: String? = null
)

/** Time between two live tile flips. Longer means fewer frames drawn, so less battery. */
private const val FLIP_EVERY_MS = 7000L

/**
 * When the screen was last touched. Live tiles and the photos tile rest after [IDLE_MS] without a touch
 * (Start left on screen while reading something else, for one), and go on at the next touch.
 */
object Idle {
    @Volatile private var last = System.currentTimeMillis()
    fun touched() { last = System.currentTimeMillis() }
    fun resting(): Boolean = System.currentTimeMillis() - last > IDLE_MS
}

private const val IDLE_MS = 90_000L

/** Battery saver is on, or the battery is under 15% and not charging. Cheap: no broadcast is registered. */
internal fun lowPower(context: android.content.Context): Boolean = runCatching {
    val pm = context.getSystemService(android.os.PowerManager::class.java)
    if (pm?.isPowerSaveMode == true) return@runCatching true
    val bm = context.getSystemService(android.os.BatteryManager::class.java) ?: return@runCatching false
    val level = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
    level in 0 until 15 && !bm.isCharging
}.getOrDefault(false)
/** Time each picture of the photos tile stays. */
private const val PHOTO_EVERY_MS = 8000L

// Turnstile timing, in ms
private const val ROW_STEP = 25f
private const val COL_STEP = 12.6f
private const val OUT_MS = 216f
private const val IN_MS = 288f
/** The tapped tile goes last, this long after the rest. */
private const val LAUNCH_GAP = 81f

@Composable
fun StartScreen(
    state: LauncherState,
    /** Start is on screen (not behind another page, an overlay or another app): live tiles may move. */
    active: Boolean,
    repo: AppRepository,
    live: LiveInfo,
    weather: WeatherRepository,
    apps: List<AppItem>,
    scroll: ScrollState,
    onTileLaunch: (TileModel, outTotalMs: Float) -> Unit,
    /** An app tapped inside an open folder. */
    onOpenApp: (AppItem) -> Unit,
    onOpenApps: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    /** Double-tap on empty space (locks the phone when that is turned on). */
    onDoubleTapEmpty: () -> Unit,
    /** An empty spot on Start was held. */
    onHoldEmpty: () -> Unit,
    /** Start pulled down while at the top: the action center. */
    onPullDown: () -> Unit = {}
) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val counts by NotificationHub.counts.collectAsState()
    val latest by NotificationHub.latest.collectAsState()
    val now = rememberMinuteClock(state.resumeSignal, active)
    val is24 = DateFormat.is24HourFormat(context)
    val byKey = remember(apps) { apps.associateBy { it.key } }

    // Tiles whose app is gone (or not loaded yet) stay saved but are not drawn
    val models: List<Pair<Int, TileModel>> = state.tiles.mapIndexedNotNull { i, t ->
        buildModel(t, byKey, repo, live, weather, if (state.unreadCounts) counts else emptyMap(), latest, now, is24, state.liveTiles, state.folders, state.people, state.stepGoal, state.offApps, state.notes, state.dataLimitMb)
            ?.let { withCustom(it, state.customs[t.key]) }
            // The tile's own motion, else the one for all tiles (Win Settings > gestures+animations)
            ?.let { it.copy(anim = state.customs[t.key]?.anim ?: state.tileMotion) }
            // "Animate with news" off (for all tiles, or in the tile's own menu): no turning over to notifications or info
            ?.let { if (state.customs[t.key]?.news ?: state.newsTiles) it else it.copy(back = null) }
            ?.let { if (state.liveTiles) withIdleBack(it, state.customs[t.key]?.idle ?: state.idleTiles) else it }
            ?.let { i to it }
    }
    val cols = state.columns
    val packed = TileLayout.pack(models.map { it.second.tile.size }, cols)
    val delays = packed.placed.map { it.row * ROW_STEP + it.col * COL_STEP }
    val maxDelay = delays.maxOrNull() ?: 0f
    val outTotal = maxDelay + LAUNCH_GAP + OUT_MS
    SideEffect { state.inTotalMs = maxDelay + IN_MS; state.outTotalMs = outTotal }

    // Live tiles flip one at a time, at random, every few seconds. Only while Start is on screen:
    // each flip draws frames for most of a second, so the loop stops (no timer, no frames) otherwise.
    val flips = remember { mutableStateMapOf<Long, Boolean>() }
    val flippable = models.filter { (_, m) ->
        val sz = m.tile.size
        val backFits = sz.look != TileSize.Small || (sz.h == 1 && sz.w >= 2) || m.front is Face.Contact
        // The people tile turns its faces by itself (see PeopleFace), so it does not take turns from the others
        m.back != null && backFits
    }.map { it.second.tile.id }
    val flippableNow = rememberUpdatedState(flippable)
    // Tiles at least partly on screen (each tile reports it as it moves): only these flip, so a flip is never
    // spent, and drawn, on a tile scrolled out of sight
    val onScreenIds = remember { HashSet<Long>() }
    LaunchedEffect(state.liveTiles) { if (!state.liveTiles) flips.clear() }
    LaunchedEffect(state.liveTiles, active) {
        if (!state.liveTiles || !active) return@LaunchedEffect
        var last = -1L
        while (true) {
            delay(FLIP_EVERY_MS)
            if (state.phase != Phase.Idle || state.editingId != null) continue
            // Battery saver on, or under 15% and not charging: the tiles stay still
            if (lowPower(context) || Idle.resting()) continue
            val ids = flippableNow.value.filter { it in onScreenIds }
            if (ids.isEmpty()) continue
            val id = ids.filter { it != last || ids.size == 1 }.random()
            last = id
            flips[id] = !(flips[id] ?: false)
        }
    }

    val photo = if (state.background == com.winlauncher.app.data.Background.Photo) state.photo else null
    val screen = LocalScreenSize.current
    val wallpaper = state.background == com.winlauncher.app.data.Background.Wallpaper
    // Moving picture: how far Start is scrolled, for the photo look (drawn here) and the phone's wallpaper (moved by
    // Android, on phones whose wallpaper is taller than the screen)
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(scroll, wallpaper, state.parallax) {
        val wm = if (wallpaper) runCatching { android.app.WallpaperManager.getInstance(context) }.getOrNull() else null
        snapshotFlow { if (scroll.maxValue > 0) scroll.value.toFloat() / scroll.maxValue else 0f }.collect { f ->
            state.startScroll = f
            val token = view.windowToken
            if (wm != null && token != null) runCatching { wm.setWallpaperOffsets(token, 0.5f, if (state.parallax) f else 0.5f) }
        }
    }
    // Where each tile is, so the wallpaper look can leave the tiles see-through
    val holes = remember { mutableStateMapOf<Long, Hole>() }
    val origin = remember { mutableStateOf(Offset.Zero) }

    // Moving a tile in edit mode: the others make room under the finger while it moves, and Start
    // scrolls by itself when the finger is held near the top or bottom edge
    var dragId by remember { mutableStateOf<Long?>(null) }
    var dragTo by remember { mutableIntStateOf(-1) }
    val dragCenter0 = remember { mutableStateOf(Offset.Zero) }
    val dragDelta = remember { mutableStateOf(Offset.Zero) }
    val dragFingerY0 = remember { floatArrayOf(0f) }
    val autoScrolled = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.editingId == null) { if (state.editingId == null) { dragId = null; dragTo = -1 } }

    // A box that swings down under a tile's row: a reply box, or an open folder (one at a time).
    // The tile whose box is (or should be) open, and the one the box is drawn under.
    var replyId by remember { mutableStateOf<Long?>(null) }
    val folderId = state.openFolder?.let { k -> state.tiles.firstOrNull { it.key == k }?.id }
    val openId = replyId ?: folderId
    var panelTile by remember { mutableStateOf<Long?>(null) }
    var panelPx by remember { mutableFloatStateOf(0f) }
    val panelBottom = remember { mutableFloatStateOf(0f) }
    val swing = remember { Animatable(0f) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val dens = LocalDensity.current
    // Opening anything else, editing tiles or leaving Start folds the box away
    LaunchedEffect(active, state.editingId, state.phase) {
        if (!active || state.editingId != null || state.phase != Phase.Idle) replyId = null
        if (state.editingId != null || state.phase != Phase.Idle) state.openFolder = null
    }
    // Opening a folder folds a reply box away; a folder whose tile went is closed
    LaunchedEffect(state.openFolder) { if (state.openFolder != null) replyId = null }
    LaunchedEffect(state.openFolder, folderId) { if (state.openFolder != null && folderId == null) state.openFolder = null }
    androidx.activity.compose.BackHandler(enabled = openId != null) { if (replyId != null) replyId = null else state.openFolder = null }
    // The box swings down from its top edge, Windows Phone style, and back up when closed
    LaunchedEffect(openId) {
        val id = openId
        if (id != null) {
            if (panelTile != id) { swing.snapTo(0f); panelPx = 0f; panelBottom.floatValue = 0f; panelTile = id }
            swing.animateTo(1f, tween(if (state.animations) 320 else 0, easing = CubicBezierEasing(0.1f, 0.9f, 0.2f, 1f)))
        } else if (panelTile != null) {
            focusManager.clearFocus()
            keyboard?.hide()
            swing.animateTo(0f, tween(if (state.animations) 180 else 0))
            panelTile = null
            panelBottom.floatValue = 0f
        }
    }
    // An open folder that reaches past the bottom of the screen: Start scrolls just enough to show
    // it, without pushing the folder tile off the top
    val navBars = WindowInsets.navigationBars
    LaunchedEffect(folderId) {
        if (folderId == null) return@LaunchedEffect
        delay(if (state.animations) 340 else 60)
        val bottom = panelBottom.floatValue
        if (bottom <= 0f || screen.height <= 0) return@LaunchedEffect
        val limit = screen.height - navBars.getBottom(dens) - with(dens) { 16.dp.toPx() }
        val over = min(bottom - limit, (bottom - panelPx) - screen.height * 0.3f)
        if (over > 1f) scroll.animateScrollBy(over)
    }
    // Start rides up with the keyboard, frame by frame, only as far as it takes to keep the whole
    // box above the keys; as the keyboard goes down (or the box closes) it slides back
    val ime = WindowInsets.ime
    val lifted = remember { floatArrayOf(0f) }
    LaunchedEffect(replyId) {
        if (replyId == null) {
            if (lifted[0] > 0f) { val back = lifted[0]; lifted[0] = 0f; scroll.animateScrollBy(-back) }
            return@LaunchedEffect
        }
        val gapPx = with(dens) { 12.dp.toPx() }
        snapshotFlow { ime.getBottom(dens) to panelBottom.floatValue }.collect { (imePx, bottom) ->
            if (bottom <= 0f || screen.height <= 0) return@collect
            val over = bottom - (screen.height - imePx - gapPx)
            if (imePx > 0 && over > 1f) lifted[0] += scroll.dispatchRawDelta(over)
            else if (over < -1f && lifted[0] > 0f) lifted[0] += scroll.dispatchRawDelta(-min(lifted[0], -over))
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin.value = it.positionInRoot() }
            .drawBehind {
                if (!wallpaper) return@drawBehind
                // Black page with a hole per tile: the phone's wallpaper shows only through the tiles
                val o = origin.value
                val radius = CornerRadius(if (state.rounded) 10.dp.toPx() else 0f)
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    holes.values.forEach { h -> addRoundRect(RoundRect(h.rect.translate(-o), radius)) }
                }
                drawPath(path, p.bg)
                // A tile swinging away closes its hole as it goes
                holes.values.forEach { h ->
                    val a = turnstileProgress(state, h.delayMs)
                    if (a > 0f) {
                        val r = h.rect.translate(-o)
                        drawRoundRect(p.bg, r.topLeft, r.size, radius, alpha = a)
                    }
                }
            }
    ) {
        val density = LocalDensity.current
        val widthPx = constraints.maxWidth.toFloat()
        val margin = with(density) { 12.dp.toPx() }
        val gap = with(density) { state.tileGap.dp.toPx() }
        val unit = (widthPx - 2 * margin - (cols - 1) * gap) / cols
        val step = unit + gap
        // The reply box or open folder goes right under its tile. While it is open, Start is laid out
        // again with that row line kept free (no tile may cross it), and every tile below slides down
        // by the box's height, so the box always touches its tile.
        val panelIndex = panelTile?.let { id -> models.indexOfFirst { it.second.tile.id == id }.takeIf { it >= 0 } }
        val sizes = models.map { it.second.tile.size }
        val reflow: Pair<Int, Packed>? = panelIndex?.let { vi ->
            var line = packed.placed[vi].let { it.row + it.h }
            var lay = TileLayout.pack(sizes, cols, blockedRow = line)
            // Tiles that crossed the line move below it, which can let the tile itself move up: follow it
            for (i in 0 until 3) {
                val l = lay.placed[vi].let { it.row + it.h }
                if (l == line) break
                line = l
                lay = TileLayout.pack(sizes, cols, blockedRow = line)
            }
            line to lay
        }
        val cut: Int? = reflow?.first
        val boxOpen = reflow != null && openId != null && openId == panelTile
        // The tile being moved, and where the others would go if it were dropped now. Where the
        // finger is, is read against the layout before the move, so the target does not jump about.
        val dragFrom = dragId?.let { id -> models.indexOfFirst { it.second.tile.id == id }.takeIf { it >= 0 } }
        fun hoverIndex(c: Offset): Int {
            val t = TileLayout.indexAt(packed, c.y / step, (c.x - margin) / step)
            return when {
                t >= 0 -> t
                c.y >= packed.rows * step -> models.lastIndex
                else -> -1
            }
        }
        val preview: Packed? = if (dragFrom != null && dragTo in models.indices && dragTo != dragFrom) {
            val order = models.indices.toMutableList().apply { removeAt(dragFrom); add(dragTo, dragFrom) }
            val lay = TileLayout.pack(order.map { sizes[it] }, cols)
            val back = arrayOfNulls<Placed>(models.size)
            order.forEachIndexed { k, vi -> back[vi] = lay.placed[k] }
            Packed(back.map { it!! }, lay.rows)
        } else null
        val layout = if (boxOpen) reflow!!.second else preview ?: packed
        val statusTop = WindowInsets.topBar.getTop(density)
        val navBottom = navBars.getBottom(density)
        LaunchedEffect(dragId) {
            if (dragId == null) return@LaunchedEffect
            val edge = with(density) { 72.dp.toPx() }
            val fastest = with(density) { 16.dp.toPx() }
            while (true) {
                withFrameNanos { }
                val fy = dragFingerY0[0] + dragDelta.value.y
                val top = statusTop + edge
                val bottom = screen.height - navBottom - edge
                val v = when {
                    fy < top -> -fastest * ((top - fy) / edge).coerceIn(0.15f, 1f)
                    screen.height > 0 && fy > bottom -> fastest * ((fy - bottom) / edge).coerceIn(0.15f, 1f)
                    else -> 0f
                }
                if (v == 0f) continue
                val used = scroll.dispatchRawDelta(v)
                if (used == 0f) continue
                autoScrolled.floatValue += used
                val c = dragCenter0.value + dragDelta.value + Offset(0f, autoScrolled.floatValue)
                hoverIndex(c).let { if (it >= 0) dragTo = it }
            }
        }
        val panelNote = panelIndex?.let { models[it].second.reply }
        // The tile went away, or its message was cleared elsewhere: close (a sent reply closes itself)
        LaunchedEffect(panelTile != null && panelIndex == null) {
            if (panelTile != null && panelIndex == null) { replyId = null; state.openFolder = null }
        }
        val lastNote = remember { arrayOfNulls<LatestNote>(1) }
        if (panelNote != null) lastNote[0] = panelNote
        // Tiles under the box slide down to make room for it
        val shiftPx = if (boxOpen && panelPx > 0f) panelPx + gap else 0f
        // The kept-free row takes no room of its own: rows under it move up one, then down by the box
        fun tileY(pl: Placed): Float =
            if (boxOpen && cut != null && pl.row > cut) (pl.row - 1) * step + shiftPx else pl.row * step
        val contentBottom = layout.placed.maxOfOrNull { tileY(it) + it.h * step - gap } ?: 0f
        val panelEnd = if (cut != null && panelPx > 0f) cut * step + panelPx else 0f
        val gridHeight = with(density) { max(0f, max(contentBottom, panelEnd)).toDp() }
        // Height of the size picker, so the last tiles can still be scrolled up above it
        val pickerH = remember { mutableIntStateOf(0) }
        // A drag down that Start cannot scroll (it is at the top) adds up; far enough opens the action center
        val pullDownAt = with(density) { 90.dp.toPx() }
        val onPull by androidx.compose.runtime.rememberUpdatedState(onPullDown)
        val pullDown = remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                var pulled = 0f
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
                ): Offset {
                    if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && available.y > 0f && consumed.y == 0f) {
                        pulled += available.y
                        if (pulled > pullDownAt) { pulled = 0f; onPull() }
                    } else pulled = 0f
                    return Offset.Zero
                }
                override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                    pulled = 0f
                    return androidx.compose.ui.unit.Velocity.Zero
                }
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                // Taps that reach here hit empty space (tiles and buttons take their own)
                .pointerInput(state.doubleTapLock, state.editingId != null) {
                    detectTapGestures(
                        onDoubleTap = if (state.doubleTapLock && state.editingId == null) ({ _: Offset -> onDoubleTapEmpty() }) else null,
                        // Holding an empty spot: the menu to add a widget or a tile, or open Win Settings
                        onLongPress = {
                            if (state.editingId == null && state.phase == Phase.Idle) {
                                hapt(com.winlauncher.app.core.Feel.Thud)
                                onHoldEmpty()
                            }
                        },
                        onTap = { if (state.editingId != null) { hapt(com.winlauncher.app.core.Feel.Tick); state.editingId = null } }
                    )
                }
                .nestedScroll(pullDown)
                .verticalScroll(scroll, enabled = state.phase == Phase.Idle)
        ) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.topBar))
            Spacer(Modifier.height(state.topSpace.dp))
            if (!state.isDefaultHome) {
                DefaultHomeCard(state.rounded, onOpenHomeSettings)
                Spacer(Modifier.height(16.dp))
            }
            Box(Modifier.fillMaxWidth().height(gridHeight)) {
                models.forEachIndexed { vi, (_, m) ->
                    val placed = layout.placed[vi]
                    val x = margin + placed.col * step
                    val y = tileY(placed)
                    val delayMs = if (m.tile.id == state.launchId) maxDelay + LAUNCH_GAP else delays[vi]
                    key(m.tile.id) {
                        TileView(
                            m = m,
                            placed = placed,
                            x = x, y = y,
                            wPx = placed.w * unit + (placed.w - 1) * gap,
                            hPx = placed.h * unit + (placed.h - 1) * gap,
                            delayMs = delayMs,
                            state = state,
                            repo = repo,
                            live = live,
                            photo = photo,
                            screen = screen,
                            // A tile that lost its back face (a music app started playing) must not stay turned over
                            flipped = flips[m.tile.id] == true && state.liveTiles && m.back != null,
                            turn = flips[m.tile.id] == true,
                            active = active,
                            onVisible = { seen -> if (seen) onScreenIds.add(m.tile.id) else onScreenIds.remove(m.tile.id) },
                            replyOpen = replyId == m.tile.id,
                            folderOpen = folderId == m.tile.id && state.editingId == null,
                            onReply = { state.openFolder = null; replyId = if (replyId == m.tile.id) null else m.tile.id },
                            onTap = {
                                if (state.editingId != null) { if (state.editingId != m.tile.id) hapt(com.winlauncher.app.core.Feel.Tick); state.editingId = m.tile.id }
                                else if (state.phase == Phase.Idle) onTileLaunch(m, outTotal)
                            },
                            onLongPress = {
                                if (state.phase == Phase.Idle) {
                                    // Holding a tile: a heavy tap as edit mode opens (a lighter one for another tile)
                                    hapt(if (state.editingId == null) com.winlauncher.app.core.Feel.Thud else com.winlauncher.app.core.Feel.Tick)
                                    state.editingId = m.tile.id
                                }
                            },
                            // Dropping on another tile only moves: folders are made in Win Settings
                            dragShift = autoScrolled,
                            onDragStart = { center, fingerY ->
                                dragCenter0.value = center
                                dragDelta.value = Offset.Zero
                                dragFingerY0[0] = fingerY
                                autoScrolled.floatValue = 0f
                                dragTo = vi
                                dragId = m.tile.id
                                hapt(com.winlauncher.app.core.Feel.Click)
                            },
                            onDragMove = { delta ->
                                dragDelta.value = delta
                                val c = dragCenter0.value + delta + Offset(0f, autoScrolled.floatValue)
                                // A tick each time the tile settles over a new place
                                hoverIndex(c).let { if (it >= 0) { if (it != dragTo) hapt(com.winlauncher.app.core.Feel.Tick); dragTo = it } }
                            },
                            onDragEnd = { drop ->
                                val from = dragFrom
                                val to = dragTo
                                dragId = null
                                dragTo = -1
                                if (drop) hapt(com.winlauncher.app.core.Feel.Click)
                                if (drop && from != null && to in models.indices && to != from) state.move(models[from].first, models[to].first)
                            },
                            onBounds = { r ->
                                val id = m.tile.id
                                if (r == null) holes.remove(id)
                                else { val h = Hole(r, delayMs); if (holes[id] != h) holes[id] = h }
                            }
                        )
                    }
                }
                val note = panelNote ?: lastNote[0]
                val owner = panelIndex?.let { models[it].second }
                if (cut != null && owner != null) {
                    val panelModifier = Modifier
                        .zIndex(6f)
                        .offset { IntOffset(margin.roundToInt(), (cut * step).roundToInt()) }
                        .width(with(density) { (widthPx - 2 * margin).toDp() })
                        // Its own full height, not squeezed into the grid's (which grows after)
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .onSizeChanged { panelPx = it.height.toFloat() }
                        .onGloballyPositioned { panelBottom.floatValue = it.positionInRoot().y + it.size.height }
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 0f)
                            rotationX = -88f * (1f - swing.value)
                            alpha = swing.value.coerceIn(0f, 1f)
                            cameraDistance = 14f * density.density
                        }
                    key(panelTile) {
                        if (isFolderKey(owner.tile.key)) {
                            val pl = layout.placed[panelIndex ?: 0]
                            FolderPanel(
                                folderKey = owner.tile.key,
                                name = owner.label,
                                apps = state.folders[owner.tile.key].orEmpty().mapNotNull { byKey[it] },
                                cols = cols,
                                gapDp = state.tileGap.dp,
                                // The notch points up at the middle of the folder tile
                                notchX = pl.col * step + (pl.w * unit + (pl.w - 1) * gap) / 2f,
                                notchH = min(gap, with(density) { 9.dp.toPx() }),
                                state = state,
                                repo = repo,
                                modifier = panelModifier,
                                onOpenApp = onOpenApp,
                                onAdd = { state.pickFolder = owner.tile.key }
                            )
                        } else if (note != null) {
                            ReplyPanel(
                                note = note,
                                appLabel = owner.label,
                                rounded = state.rounded,
                                modifier = panelModifier,
                                onSend = { text ->
                                    val ok = NotificationHub.reply(context, note.key, text)
                                    if (ok) { focusManager.clearFocus(); keyboard?.hide() }
                                    ok
                                },
                                onDismiss = { NotificationHub.dismiss(note.key); replyId = null },
                                onClose = { replyId = null }
                            )
                        }
                    }
                }
            }
            // All apps, bottom right, as on Windows Phone (Win Settings is at the top of the app list)
            Row(Modifier.fillMaxWidth().padding(end = 12.dp, top = 22.dp), horizontalArrangement = Arrangement.End) {
                Row(
                    Modifier.plainClick(tr("All apps"), onOpenApps).padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(tr("All apps"), style = textStyle(18, FontWeight.Light, p.fg))
                    Spacer(Modifier.width(10.dp))
                    Glyph(Glyphs.arrowCircle, p.fg, 40.dp)
                }
            }
            Spacer(Modifier.height(48.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            // Room to scroll Start up above the keyboard while replying (zero otherwise)
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime))
            Spacer(Modifier.height(with(density) { (if (state.sizingId != null && state.editingId != null) pickerH.intValue else 0).toDp() }))
        }

        // Edit mode: every size at once for the tile being edited (the resize button opens it)
        val sizing = state.sizingId?.let { id -> state.tiles.firstOrNull { it.id == id } }
        LaunchedEffect(state.editingId) {
            val e = state.editingId
            // Leaving edit mode closes it; picking another tile moves it to that tile
            if (e == null) state.sizingId = null else if (state.sizingId != null && state.sizingId != e) state.sizingId = e
        }
        androidx.activity.compose.BackHandler(enabled = sizing != null) { state.sizingId = null }
        if (sizing != null && state.editingId != null) {
            SizePicker(
                current = sizing.size,
                cols = cols,
                modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { pickerH.intValue = it.height },
                onPick = { hapt(com.winlauncher.app.core.Feel.Click); state.setSize(sizing.id, it) },
                onDone = { hapt(com.winlauncher.app.core.Feel.Tick); state.sizingId = null }
            )
        }
    }
}

/**
 * The size picker of edit mode: each size drawn as its shape on a 4 by 4 grid, with "2×1" under
 * it. Tapping one resizes the tile at once (the tiles glide to their new places); done closes it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SizePicker(current: TileSize, cols: Int, modifier: Modifier, onPick: (TileSize) -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier
            .fillMaxWidth()
            .background(if (p.dark) Color(0xFF1F1F1F) else Color(0xFFDDDDDD))
            // Taps on the picker stay in it (they must not end edit mode)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 16.dp, end = 16.dp, top = 10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                tr("TILE SIZE"), style = textStyle(12, FontWeight.SemiBold, p.muted).copy(letterSpacing = 1.sp),
                modifier = Modifier.weight(1f)
            )
            BasicText(
                tr("done"), style = textStyle(15, FontWeight.SemiBold, p.fg),
                modifier = Modifier.plainClick(tr("Done choosing the size"), onDone).padding(horizontal = 8.dp, vertical = 10.dp)
            )
        }
        // Equal columns across the whole width (5 a row), not packed to the left
        val sizes = TileSize.picker.filter { it.w <= cols }
        Column(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          sizes.chunked(5).forEach { rowSizes ->
           Row(Modifier.fillMaxWidth()) {
            rowSizes.forEach { size ->
                val on = size == current
                val fill = if (on) p.accent else p.fg.copy(alpha = 0.7f)
                val faint = p.fg.copy(alpha = 0.12f)
                Column(
                    Modifier
                        .weight(1f)
                        .plainClick(tr("Size {0}", size.label) + if (on) tr(", current") else "") { onPick(size) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Canvas(Modifier.size(44.dp)) {
                        val n = maxOf(4, cols)
                        val gapPx = (if (n > 4) 1.5f else 2f).dp.toPx()
                        val cell = (this.size.width - (n - 1) * gapPx) / n
                        for (r in 0 until n) for (c in 0 until n) {
                            drawRect(
                                if (c < size.w && r < size.h) fill else faint,
                                topLeft = Offset(c * (cell + gapPx), r * (cell + gapPx)),
                                size = Size(cell, cell)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    BasicText(size.label, style = textStyle(13, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) p.accentText else p.fg))
                }
            }
            repeat(5 - rowSizes.size) { Spacer(Modifier.weight(1f)) }
           }
          }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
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
        BasicText(tr("Make Win Launcher your home app"), style = textStyle(16, FontWeight.SemiBold, p.fg))
        Hint(tr("Tap here, then pick Win Launcher as the Home app."))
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
    live: LiveInfo,
    photo: ImageBitmap?,
    screen: IntSize,
    flipped: Boolean,
    /** Changes at each live tile turn, back face or not (the people tile swaps faces on it). */
    turn: Boolean,
    active: Boolean,
    /** Called when the tile comes on screen or goes out of sight. */
    onVisible: (Boolean) -> Unit,
    replyOpen: Boolean,
    folderOpen: Boolean,
    onReply: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    dragShift: MutableFloatState,
    onDragStart: (center: Offset, fingerRootY: Float) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: (drop: Boolean) -> Unit,
    onBounds: (Rect?) -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val editing = state.editingId != null
    val selected = state.editingId == m.tile.id
    // One block wide or one block high: drawn like a small tile (icon only)
    val small = placed.w == 1 || placed.h == 1
    val target = IntOffset(x.roundToInt(), y.roundToInt())
    // The gesture blocks below outlive recompositions: read the latest values through these
    val tapNow by rememberUpdatedState(onTap)
    val longPressNow by rememberUpdatedState(onLongPress)
    val dragStartNow by rememberUpdatedState(onDragStart)
    val dragMoveNow by rememberUpdatedState(onDragMove)
    val dragEndNow by rememberUpdatedState(onDragEnd)
    val boundsNow by rememberUpdatedState(onBounds)
    val visibleNow by rememberUpdatedState(onVisible)
    // On screen right now (any part of it): the photo tile's slow zoom and slideshow run only then
    var seen by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { visibleNow(true); onDispose { boundsNow(null); visibleNow(false) } }
    val wallpaperNow = state.background == com.winlauncher.app.data.Background.Wallpaper
    val lastRect = remember { arrayOfNulls<Rect>(1) }
    // Switching to the Wallpaper look: report where this tile already is (nothing moved, so no layout pass)
    LaunchedEffect(wallpaperNow) { if (wallpaperNow) lastRect[0]?.let { boundsNow(it) } }
    val targetNow by rememberUpdatedState(target)
    val originNow by rememberUpdatedState(Offset(x + wPx / 2f, y + hPx / 2f))

    // Tiles glide to their new place after a resize, unpin, drop or column change
    val pos = remember { Animatable(target, IntOffset.VectorConverter) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf(false) }
    // Where the tile was when the drag began: the tile follows the finger from there even while the
    // others (and its own place) move around it
    var dragBase by remember { mutableStateOf(IntOffset.Zero) }
    LaunchedEffect(target) { if (!dragging) pos.animateTo(target, spring(stiffness = 500f)) }

    val editScale by animateFloatAsState(if (!editing) 1f else if (selected) 1.05f else 0.9f, label = "editScale")
    val editAlpha by animateFloatAsState(if (!editing || selected) 1f else 0.55f, label = "editAlpha")

    // Tilt: the tile leans toward the finger; a press near the middle just sinks
    var press by remember { mutableStateOf<Offset?>(null) }
    val pr = press
    val flat = pr == null || (abs(pr.x / wPx - 0.5f) < 0.18f && abs(pr.y / hPx - 0.5f) < 0.18f)
    // Pressed: quick lean in. Let go: back with a small spring, so the tile settles instead of stopping dead
    val pressSpec: androidx.compose.animation.core.AnimationSpec<Float> =
        if (pr != null) tween(120) else spring(dampingRatio = 0.45f, stiffness = 520f)
    val tiltX by animateFloatAsState(if (pr == null || flat) 0f else (0.5f - pr.y / hPx) * 18f, pressSpec, label = "tiltX")
    val tiltY by animateFloatAsState(if (pr == null || flat) 0f else (pr.x / wPx - 0.5f) * 18f, pressSpec, label = "tiltY")
    val sink by animateFloatAsState(if (pr == null) 1f else if (flat) 0.95f else 0.98f, pressSpec, label = "sink")

    val flip by animateFloatAsState(if (flipped) 180f else 0f, tween(800, easing = FastOutSlowInEasing), label = "flip")
    // Slide: the other side slides up and stays until the next turn. Peek: it slides up, then back
    // down after a moment, at every turn.
    // Of the tiles one block wide or high, only bars (2x1 and longer) and contact tiles turn over: a 1x1 app tile
    // has no room for a message or a name
    val backFits = !small || (placed.h == 1 && placed.w >= 2) || m.front is Face.Contact
    val sliding = (m.anim == "slide" || m.anim == "peek") && m.back != null && backFits
    var peekUp by remember { mutableStateOf(false) }
    val firstTurn = remember { booleanArrayOf(true) }
    LaunchedEffect(flipped, m.anim) {
        if (firstTurn[0]) { firstTurn[0] = false; return@LaunchedEffect }
        if (m.anim == "peek") { peekUp = true; delay(2600); peekUp = false } else peekUp = false
    }
    val slideOn = when (m.anim) { "slide" -> flipped; "peek" -> peekUp; else -> false }
    val slide by animateFloatAsState(if (sliding && slideOn) 1f else 0f, tween(650, easing = FastOutSlowInEasing), label = "slide")
    val rootPos = remember { mutableStateOf(Offset.Zero) }
    val white = state.whiteIcons
    val pack = state.iconPack
    // A picture that fills the tile is read at about the tile's size, an icon at icon size
    val iconPx = if (m.pictureFill) max(wPx, hPx).let { s -> if (s <= 180f) 180 else if (s <= 360f) 360 else 720 } else if (m.iconScale > 1.25f) 288 else 160
    val icon by produceState<ImageBitmap?>(null, m.tile.key, m.app?.key, white, pack, m.iconSpec, iconPx) {
        val sc = parseShortcut(m.tile.key)
        value = when {
            sc != null && m.app != null && m.iconSpec == null -> repo.shortcutIcon(m.app, sc.id) ?: repo.icon(m.app, white, 160, pack)
            m.app != null -> repo.icon(m.app, white, iconPx, pack, m.iconSpec)
            m.iconSpec != null -> repo.specIcon(m.iconSpec, iconPx)
            else -> null
        }
    }
    val shape = shapeOf(state.rounded)
    val wDp = with(density) { wPx.toDp() }
    val hDp = with(density) { hPx.toDp() }

    Box(
        Modifier
            .offset { if (dragging) dragBase + drag.round() + IntOffset(0, dragShift.floatValue.roundToInt()) else pos.value }
            .size(wDp, hDp)
            .zIndex(if (dragging) 10f else if (selected) 5f else 0f)
            .onGloballyPositioned {
                val at = it.positionInRoot()
                // Read only by the Photo look's drawing, so a write with no reader costs nothing
                rootPos.value = at
                // Written only when it changes, so scrolling costs no recomposition
                val vis = screen.height <= 0 || (at.y + it.size.height > 0f && at.y < screen.height)
                if (vis != seen) { seen = vis; visibleNow(vis) }
                val rect = Rect(at, Size(it.size.width.toFloat(), it.size.height.toFloat()))
                lastRect[0] = rect
                // Holes are needed only for the Wallpaper look: no map writes per frame otherwise
                if (wallpaperNow) boundsNow(rect)
            }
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
                    onTap = { tapNow() },
                    onLongPress = { press = null; longPressNow() }
                )
            }
            .pointerInput(m.tile.id, editing) {
                if (!editing) return@pointerInput
                detectDragGestures(
                    onDragStart = { at ->
                        dragBase = targetNow
                        drag = Offset.Zero
                        dragging = true
                        state.editingId = m.tile.id
                        dragStartNow(originNow, rootPos.value.y + at.y)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        drag += amount
                        dragMoveNow(drag)
                    },
                    onDragEnd = {
                        val dropped = dragBase + drag.round() + IntOffset(0, dragShift.floatValue.roundToInt())
                        dragEndNow(true)
                        // Glide from where it was let go to its place. Always: when the drop moves
                        // nothing (same spot, or outside the grid) the place does not change, and a
                        // tile left where it was dropped would sit on top of others. The other tiles
                        // have already moved, so its new place is known now.
                        scope.launch {
                            pos.snapTo(dropped)
                            pos.animateTo(targetNow, spring(stiffness = 500f))
                        }
                        drag = Offset.Zero
                        dragging = false
                    },
                    onDragCancel = {
                        val dropped = dragBase + drag.round() + IntOffset(0, dragShift.floatValue.roundToInt())
                        dragEndNow(false)
                        scope.launch {
                            pos.snapTo(dropped)
                            pos.animateTo(targetNow, spring(stiffness = 500f))
                        }
                        drag = Offset.Zero
                        dragging = false
                    }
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
                        // No back face: never shown turned over, even mid-flip
                        rotationX = if (m.back == null || sliding || !backFits) 0f else flip
                        cameraDistance = 14f * density.density
                    }
            ) {
                val peopleAlive = state.liveTiles && active && seen && !m.still &&
                    (state.customs[m.tile.key]?.idle ?: state.idleTiles)
                if (m.tile.key == PHOTOS_TILE && state.tilePhotos.size >= 3 && state.photoMosaic && m.tile.size == com.winlauncher.app.data.TileSize.Wide) {
                    PhotoMosaic(state.tilePhotos, m, shape, cycle = state.liveTiles && active && seen && !m.still, seed = m.tile.id)
                } else if (m.tile.key == PHOTOS_TILE && state.tilePhotos.isNotEmpty()) {
                    PhotoCycle(
                        state.tilePhotos, m, shape, small,
                        cycle = state.liveTiles && active && seen && !m.still,
                        zoom = state.animations && state.photoMotion && active && seen,
                        seed = m.tile.id
                    )
                } else {
                    val showBack = !sliding && flip > 90f && m.back != null && backFits
                    val front = m.front
                    val face = when {
                        showBack -> m.back!!
                        // A small music tile keeps its play/pause ring
                        small && (front is Face.Folder || front is Face.People || front is Face.Music || front is Face.Contact) -> front
                        // Battery, steps, notes, weather...: their value, laid out to fit (see CompactText)
                        small && front is Face.Text && (front.big != null || front.lines.isNotEmpty()) -> front
                        small -> Face.Iconic((front as? Face.Iconic)?.count ?: 0)
                        else -> front
                    }
                    if (sliding) {
                        Box(Modifier.fillMaxSize().clipToBounds()) {
                            Box(Modifier.fillMaxSize().graphicsLayer { translationY = -slide * size.height }) {
                                FaceView(face, m, icon, small, hDp.value, wDp.value, shape, photo, screen, rootPos, state, repo, live, turn, alive = peopleAlive)
                            }
                            if (slide > 0f) {
                                Box(Modifier.fillMaxSize().graphicsLayer { translationY = (1f - slide) * size.height }) {
                                    FaceView(m.back!!, m, icon, small, hDp.value, wDp.value, shape, photo, screen, rootPos, state, repo, live, turn, alive = peopleAlive)
                                }
                            }
                        }
                    } else Box(Modifier.fillMaxSize().graphicsLayer { rotationX = if (showBack) 180f else 0f }) {
                        FaceView(face, m, icon, small, hDp.value, wDp.value, shape, photo, screen, rootPos, state, repo, live, turn, alive = peopleAlive)
                    }
                }
            }
        }
        // A message that can be answered: a plain reply arrow in the bottom corner (medium and wide
        // tiles), clear of the icon and its unread count
        val reply = m.reply
        if (reply != null && !small && !editing && !flipped) {
            ReplyButton(m.textColor, replyOpen, tr("Reply to {0}", reply.title.ifBlank { m.label }), Modifier.align(Alignment.BottomEnd), onReply)
        }
        if (folderOpen) {
            // This folder is open under its row
            Box(Modifier.fillMaxSize().border(3.dp, m.textColor, shape))
        }
        if (selected) {
            val btn = min(36f, min(wDp.value, hDp.value) / 2.3f).dp
            // Small tiles have no room for the reply button: in edit mode it takes the free corner
            if (reply != null) {
                EditButton(Glyphs.reply, tr("Reply to {0}", reply.title.ifBlank { m.label }), btn, Modifier.align(Alignment.BottomStart).padding(3.dp)) {
                    state.editingId = null
                    onReply()
                }
            }
            EditButton(Glyphs.pencil, tr("Edit {0}", m.label), btn, Modifier.align(Alignment.TopStart).padding(3.dp)) {
                hapt(com.winlauncher.app.core.Feel.Click)
                state.editKey = m.tile.key
            }
            EditButton(Glyphs.close, tr("Unpin {0}", m.label), btn, Modifier.align(Alignment.TopEnd).padding(3.dp)) {
                hapt(com.winlauncher.app.core.Feel.Click)
                state.unpin(m.tile.id, m.label)
            }
            // Opens the size picker (every size at once, instead of stepping through them)
            EditButton(Glyphs.resize, tr("Change the size of {0}", m.label), btn, Modifier.align(Alignment.BottomEnd).padding(3.dp)) {
                hapt(com.winlauncher.app.core.Feel.Click)
                state.sizingId = if (state.sizingId == m.tile.id) null else m.tile.id
            }
        }
    }
}

/**
 * The photos tile: the picked pictures one after another, cross-fading, each slowly zooming in
 * (with [zoom], off by default: it redraws the tile on every frame). With [cycle] off it holds the
 * current picture and runs no timer.
 */
@Composable
private fun PhotoCycle(photos: List<ImageBitmap>, m: TileModel, shape: androidx.compose.ui.graphics.Shape, small: Boolean, cycle: Boolean, zoom: Boolean, seed: Long) {
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(photos.size) { if (index >= photos.size) index = 0 }
    LaunchedEffect(photos.size, cycle) {
        if (!cycle || photos.size < 2) return@LaunchedEffect
        delay(1500L + (seed % 5) * 700L)
        while (true) {
            delay(PHOTO_EVERY_MS)
            if (Idle.resting()) continue
            index = (index + 1) % photos.size
        }
    }
    val img = photos[index.coerceIn(0, photos.size - 1)]
    Box(Modifier.fillMaxSize().clip(shape).background(Color.Black)) {
        Crossfade(targetState = img, animationSpec = tween(900), label = "photo") { bmp ->
            val scale = remember(bmp) { Animatable(1f) }
            LaunchedEffect(bmp, zoom) { if (zoom) scale.animateTo(1.12f, tween(PHOTO_EVERY_MS.toInt(), easing = LinearEasing)) }
            Image(
                bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            )
        }
        if (!small) {
            NameShade()
            BasicText(
                m.label,
                style = textStyle(14, FontWeight.SemiBold, m.textColor).copy(shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 4f)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = 9.dp, bottom = 6.dp)
            )
        }
    }
}

/**
 * The wide photos tile as on Windows Phone 8.1: one big picture on the left and four small ones on the right.
 * While the tile is live and on screen, one square at a time turns over to the next picture, never the same
 * square twice running. Nothing runs while Start is resting or the tile is off screen ([cycle] false).
 */
@Composable
private fun PhotoMosaic(photos: List<ImageBitmap>, m: TileModel, shape: androidx.compose.ui.graphics.Shape, cycle: Boolean, seed: Long) {
    val shown = remember(photos.size) { androidx.compose.runtime.mutableStateListOf<Int>().apply { repeat(5) { add(it % photos.size) } } }
    var next by remember(photos.size) { mutableIntStateOf(5 % photos.size) }
    val flips = remember { List(5) { Animatable(0f) } }
    LaunchedEffect(photos.size, cycle) {
        if (!cycle || photos.size < 2) return@LaunchedEffect
        delay(1500L + (seed % 5) * 700L)
        var last = -1
        while (true) {
            delay(MOSAIC_EVERY_MS)
            if (Idle.resting()) continue
            var cell = kotlin.random.Random.nextInt(5)
            if (cell == last) cell = (cell + 1) % 5
            last = cell
            val f = flips[cell]
            f.animateTo(90f, tween(260, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            shown[cell] = next
            next = (next + 1) % photos.size
            f.snapTo(-90f)
            f.animateTo(0f, tween(340, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
        }
    }
    Box(Modifier.fillMaxSize().clip(shape).background(Color.Black)) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            MosaicCell(photos, shown[0], flips[0], Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (r in 0..1) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (c in 0..1) {
                            val k = 1 + r * 2 + c
                            MosaicCell(photos, shown[k], flips[k], Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }
        NameShade()
        BasicText(
            m.label,
            style = textStyle(14, FontWeight.SemiBold, m.textColor).copy(shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 4f)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = 9.dp, bottom = 6.dp)
        )
    }
}

/** A soft dark shade along the bottom, so a name over pictures can be read. */
@Composable
private fun NameShade() = Box(
    Modifier.fillMaxSize().background(
        androidx.compose.ui.graphics.Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))
    )
)

/** How often the wide photos tile turns one of its squares. */
private const val MOSAIC_EVERY_MS = 3200L

@Composable
private fun MosaicCell(photos: List<ImageBitmap>, at: Int, flip: Animatable<Float, *>, modifier: Modifier) {
    val density = LocalDensity.current.density
    Box(modifier.graphicsLayer { rotationX = flip.value; cameraDistance = 12f * density }) {
        Image(photos[at.coerceIn(0, photos.size - 1)], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** 0 = in place, 1 = swung away. Read inside graphicsLayer, so only the layer redraws. */
private fun turnstileProgress(state: LauncherState, delayMs: Float): Float {
    val t = state.turnstile.value
    // The swing plays on All apps this time: Start stays in place (its tiles' edges showed over the list)
    if (state.swingList) return 0f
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

/**
 * The reply button on a tile: just the arrow, no ring, in the bottom corner (a 44 dp touch area);
 * it turns into an up arrow while its reply box is open.
 */
@Composable
private fun ReplyButton(ink: Color, open: Boolean, label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(44.dp).plainClick(label, onClick), contentAlignment = Alignment.Center) {
        Glyph(if (open) Glyphs.up else Glyphs.reply, ink, 20.dp)
    }
}

/**
 * The reply box that swings down under a tile's row: who wrote, the message (three lines, then
 * "show all"), a box for the answer that grows to four lines, and send, dismiss and close.
 */
@Composable
private fun ReplyPanel(
    note: LatestNote,
    appLabel: String,
    rounded: Boolean,
    modifier: Modifier,
    onSend: (String) -> Boolean,
    onDismiss: () -> Unit,
    onClose: () -> Unit
) {
    val p = LocalPalette.current
    var draft by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    var long by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // The keyboard comes up with the box, so typing can start at once
    LaunchedEffect(Unit) {
        delay(150)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    LaunchedEffect(sent) { if (sent) { delay(1100); onClose() } }
    val from = note.title.ifBlank { appLabel }
    Column(
        modifier
            .background(if (p.dark) Color(0xFF1F1F1F) else Color(0xFFDDDDDD), shapeOf(rounded))
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BasicText(
            tr("REPLY TO {0} · {1}", from.uppercase(), appLabel.uppercase()),
            style = textStyle(12, FontWeight.SemiBold, p.muted).copy(letterSpacing = 1.sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val quote = note.full.ifBlank { note.text }
        if (quote.isNotBlank()) {
            val quoteStyle = textStyle(15, FontWeight.Light, p.fg.copy(alpha = 0.85f))
            if (showAll) {
                // A very long message scrolls inside the box
                BasicText("“$quote”", style = quoteStyle, modifier = Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()))
            } else {
                BasicText(
                    "“$quote”", style = quoteStyle, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { long = it.hasVisualOverflow }
                )
            }
            if (long) {
                BasicText(
                    if (showAll) tr("show less") else tr("show all"),
                    style = textStyle(13, FontWeight.SemiBold, p.accentText),
                    modifier = Modifier.plainClick { showAll = !showAll }.padding(vertical = 4.dp)
                )
            }
        }
        if (sent) {
            Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(Glyphs.check, p.accent, 20.dp)
                Spacer(Modifier.width(8.dp))
                BasicText(tr("sent"), style = textStyle(18, FontWeight.Light, p.accentText))
            }
        } else {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it; failed = false },
                textStyle = textStyle(16, color = Color(0xFF111111)),
                cursorBrush = SolidColor(p.accent),
                minLines = 1,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = tr("Reply to {0}", from) },
                decorationBox = { inner ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(Color.White)
                            .border(2.dp, if (focused) p.accent else Color.White)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        if (draft.isEmpty()) BasicText(tr("type a reply"), style = textStyle(16, color = Color(0xFF767676)))
                        inner()
                    }
                }
            )
            if (failed) BasicText(tr("Couldn't send: the message was answered or cleared somewhere else."), style = textStyle(13, color = p.muted))
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            RoundAction(Glyphs.send, tr("send"), tr("Send"), enabled = draft.isNotBlank() && !sent) {
                if (onSend(draft)) { sent = true; draft = "" } else failed = true
            }
            RoundAction(Glyphs.trash, tr("dismiss"), tr("Dismiss the notification"), onClick = onDismiss)
            RoundAction(Glyphs.up, tr("close"), tr("Close the reply box"), onClick = onClose)
        }
    }
}

/**
 * An open folder, swung down under its row: the name, edit, and the apps as small 1x1 tiles in
 * Start's own columns, then a + tile that opens the app picker. Edit (or holding an app) puts an
 * x on each tile to take that app out of the folder; rename opens the folder's edit page.
 */
@Composable
private fun FolderPanel(
    folderKey: String,
    name: String,
    apps: List<AppItem>,
    cols: Int,
    gapDp: androidx.compose.ui.unit.Dp,
    notchX: Float,
    notchH: Float,
    state: LauncherState,
    repo: AppRepository,
    modifier: Modifier,
    onOpenApp: (AppItem) -> Unit,
    onAdd: () -> Unit
) {
    val p = LocalPalette.current
    var editing by remember { mutableStateOf(false) }
    val panelBg = if (p.dark) Color(0xFF1F1F1F) else Color(0xFFDDDDDD)
    Column(
        modifier
            .drawBehind {
                if (notchH > 1f) {
                    val notch = Path().apply {
                        moveTo(notchX - notchH * 1.1f, 0f)
                        lineTo(notchX, -notchH)
                        lineTo(notchX + notchH * 1.1f, 0f)
                        close()
                    }
                    drawPath(notch, panelBg)
                }
            }
            .background(panelBg, shapeOf(state.rounded))
            // Taps between the tiles stay in the folder (a double-tap here must not lock the phone)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                name.lowercase(java.util.Locale.getDefault()),
                style = textStyle(22, FontWeight.Light, p.fg),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (editing) {
                BasicText(
                    tr("rename"), style = textStyle(14, FontWeight.SemiBold, p.fg),
                    modifier = Modifier.plainClick(tr("Rename or recolour the folder")) { editing = false; state.editKey = folderKey }.padding(horizontal = 10.dp, vertical = 10.dp)
                )
            }
            BasicText(
                if (editing) tr("done") else tr("edit"), style = textStyle(14, FontWeight.SemiBold, p.fg),
                modifier = Modifier.plainClick(if (editing) tr("Done editing") else tr("Edit the folder")) { editing = !editing }.padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 6.dp)
            )
            // Close the folder (tapping its tile again does the same)
            Box(
                Modifier.size(40.dp).plainClick(tr("Close the folder")) { editing = false; state.openFolder = null },
                contentAlignment = Alignment.Center
            ) { Glyph(Glyphs.close, p.fg, 18.dp) }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cell = (maxWidth - gapDp * (cols - 1)) / cols
            val rows = (apps.size + 1 + cols - 1) / cols
            val stepPx = with(LocalDensity.current) { (cell + gapDp).toPx() }
            // Edit mode: drag an app to a new place; the others make room while it moves, and the order is kept
            var dragKey by remember { mutableStateOf<String?>(null) }
            var dragFrom by remember { mutableIntStateOf(0) }
            var drag by remember { mutableStateOf(Offset.Zero) }
            LaunchedEffect(editing) { if (!editing) dragKey = null }
            fun targetIndex(): Int =
                (dragFrom + (drag.y / stepPx).roundToInt() * cols + (drag.x / stepPx).roundToInt()).coerceIn(0, (apps.size - 1).coerceAtLeast(0))
            val order = if (dragKey != null && dragFrom in apps.indices) apps.toMutableList().apply { add(targetIndex(), removeAt(dragFrom)) } else apps
            fun slot(i: Int) = IntOffset(((i % cols) * stepPx).roundToInt(), ((i / cols) * stepPx).roundToInt())
            Box(Modifier.fillMaxWidth().height(cell * rows + gapDp * (rows - 1))) {
                order.forEachIndexed { i, app ->
                    key(app.key) {
                        val dragging = app.key == dragKey
                        val moved by androidx.compose.animation.core.animateIntOffsetAsState(slot(i), label = "folderSlot")
                        FolderAppTile(
                            app, cell, editing, state, repo,
                            modifier = Modifier
                                .offset {
                                    if (dragging) slot(dragFrom) + IntOffset(drag.x.roundToInt(), drag.y.roundToInt()) else moved
                                }
                                .zIndex(if (dragging) 1f else 0f)
                                .graphicsLayer { val s = if (dragging) 1.08f else 1f; scaleX = s; scaleY = s },
                            onOpen = { onOpenApp(app) },
                            onHold = { editing = true },
                            onRemove = { state.takeOutOfFolder(folderKey, app.key) },
                            onDragStart = { dragFrom = apps.indexOfFirst { it.key == app.key }; drag = Offset.Zero; dragKey = app.key },
                            onDrag = { drag += it },
                            onDragEnd = {
                                if (dragKey != null && dragFrom in apps.indices) {
                                    val keys = apps.map { it.key }.toMutableList().apply { add(targetIndex(), removeAt(dragFrom)) }
                                    state.reorderFolder(folderKey, keys)
                                }
                                dragKey = null
                            }
                        )
                    }
                }
                Box(
                    Modifier
                        .offset { slot(apps.size) }
                        .size(cell)
                        .border(2.dp, p.muted, shapeOf(state.rounded))
                        .plainClick(tr("Add apps to {0}", name)) { editing = false; onAdd() },
                    contentAlignment = Alignment.Center
                ) {
                    Glyph(Glyphs.plus, p.fg, cell * 0.36f)
                }
            }
        }
        if (editing && apps.size > 1) {
            Spacer(Modifier.height(8.dp))
            Hint(tr("Drag an app to change its place in the folder."))
        }
        if (apps.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Hint(tr("Tap + to put apps in this folder."))
        }
    }
}

/** One app in an open folder: a 1x1 tile with its icon, in the app's own tile colour. */
@Composable
private fun FolderAppTile(
    app: AppItem,
    cell: androidx.compose.ui.unit.Dp,
    editing: Boolean,
    state: LauncherState,
    repo: AppRepository,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onHold: () -> Unit,
    onRemove: () -> Unit,
    onDragStart: () -> Unit = {},
    onDrag: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {}
) {
    val p = LocalPalette.current
    val custom = state.customs[app.key]
    val white = state.whiteIcons
    val pack = state.iconPack
    val icon by produceState<ImageBitmap?>(null, app.key, white, pack, custom?.icon) {
        value = repo.icon(app, white, 128, pack, custom?.icon)
    }
    val label = custom?.label?.takeIf { it.isNotBlank() } ?: app.label
    val openNow by rememberUpdatedState(onOpen)
    val holdNow by rememberUpdatedState(onHold)
    val editingNow by rememberUpdatedState(editing)
    val dragStartNow by rememberUpdatedState(onDragStart)
    val dragNow by rememberUpdatedState(onDrag)
    val dragEndNow by rememberUpdatedState(onDragEnd)
    Box(
        modifier
            .size(cell)
            // Edit mode: the app follows the finger to a new place
            .pointerInput(app.key, editing) {
                if (!editing) return@pointerInput
                detectDragGestures(
                    onDragStart = { dragStartNow() },
                    onDragEnd = { dragEndNow() },
                    onDragCancel = { dragEndNow() },
                    onDrag = { change, amount -> change.consume(); dragNow(amount) }
                )
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(custom?.tileColor?.let { Color(it) } ?: p.accent, shapeOf(state.rounded))
                .semantics {
                    contentDescription = label
                    role = Role.Button
                    onClick { if (!editingNow) openNow(); true }
                    onLongClick { holdNow(); true }
                }
                // In edit mode no long press: holding still before dragging must not swallow the drag
                .pointerInput(app.key, editing) {
                    if (editing) detectTapGestures { }
                    else detectTapGestures(onTap = { openNow() }, onLongPress = { holdNow() })
                },
            contentAlignment = Alignment.Center
        ) {
            icon?.let { SquareIcon(it, custom?.fillsTile == true, cell * 0.5f * (custom?.iconScale ?: 1f), state.rounded) }
        }
        if (editing) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = (-6).dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(p.fg)
                    .plainClick(tr("Take {0} out of the folder", label), onRemove),
                contentAlignment = Alignment.Center
            ) {
                Glyph(Glyphs.close, p.bg, 13.dp)
            }
        }
    }
}

/** A round app-bar style button with a word under it, small enough to keep the reply box short. */
@Composable
internal fun RoundAction(icon: ImageVector, label: String, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier
            .width(60.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .plainClick(description) { if (enabled) onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(36.dp).border(2.dp, p.fg, CircleShape), contentAlignment = Alignment.Center) {
            Glyph(icon, p.fg, 16.dp)
        }
        Spacer(Modifier.height(3.dp))
        BasicText(label, style = textStyle(11, color = p.fg))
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
    rootPos: State<Offset>,
    state: LauncherState,
    repo: AppRepository,
    live: LiveInfo,
    turn: Boolean = false,
    /** The tile is live, on screen and Start is showing: the people tile may turn its faces. */
    alive: Boolean = false
) {
    val p = LocalPalette.current
    // White icons: a camera or files app without a one-colour icon gets the launcher's own
    val plain = m.app?.takeIf { m.glyph == null && m.iconSpec == null && state.whiteIcons && state.iconPack.isBlank() && parseShortcut(m.tile.key) == null }
        ?.let { repo.plainIcons[it.key] }
    @Suppress("NAME_SHADOWING")
    val m = if (plain == null) m else m.copy(glyph = if (plain == "camera") Glyphs.camera else Glyphs.folder)
    // Sizes that must fit the tile do not grow with the phone's font size
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val ink = m.textColor
    // Photo and Wallpaper looks: how much of the accent colour lies over the picture (Settings)
    val tint = state.tileTint / 100f
    val picture = state.background == com.winlauncher.app.data.Background.Wallpaper
    // A coloured tile over a picture keeps at least some of its colour, so it can still be told apart
    val tintColour = m.tileColor ?: p.accent
    val ownTint = if (m.tileColor != null) maxOf(tint, 0.35f) else tint
    val bgModifier = if (face is Face.Widget) {
        // A widget brings its own background (a tile colour picked for it still shows behind)
        if (m.tileColor != null) Modifier.background(m.tileColor) else Modifier
    } else if (m.tileColor != null && !(state.seeThroughColours && (picture || photo != null))) {
        // A tile with its own colour stays solid over a picture, as on Windows Phone 8.1 (Settings can change that)
        Modifier.background(m.tileColor)
    } else if (state.background == com.winlauncher.app.data.Background.Wallpaper) {
        // The wallpaper shows through; a light shade keeps white text readable
        Modifier.background(Color.Black.copy(alpha = 0.16f * (1f - tint))).background(tintColour.copy(alpha = ownTint))
    } else if (photo != null && screen.width > 0) {
        Modifier.drawBehind {
            // One picture across all of Start: each tile shows its own slice of it
            // Moving picture: a little taller than the screen, sliding up slower than the tiles as Start scrolls
            val tall = if (state.parallax) 1.18f else 1f
            val s = max(screen.width / photo.width.toFloat(), screen.height * tall / photo.height.toFloat())
            val dw = (photo.width * s).roundToInt()
            val dh = (photo.height * s).roundToInt()
            val origin = rootPos.value
            val top = if (state.parallax) -(dh - screen.height) * state.startScroll else (screen.height - dh) / 2f
            drawImage(
                photo,
                dstOffset = IntOffset(((screen.width - dw) / 2f - origin.x).roundToInt(), (top - origin.y).roundToInt()),
                dstSize = IntSize(dw, dh)
            )
            drawRect(Color.Black.copy(alpha = 0.18f * (1f - tint)))
            if (ownTint > 0f) drawRect(tintColour.copy(alpha = ownTint))
        }
    } else Modifier.background(p.accent)

    Box(Modifier.fillMaxSize().clip(shape).then(bgModifier)) {
        when (face) {
            is Face.Iconic -> if (m.pictureFill && icon != null) PictureFace(face, icon, small, ink, reply = m.reply != null) else {
                val hasPreview = !small && face.from != null
                val wide = wDp > hDp * 1.5f
                // A small tile with a count makes room for the number beside the icon, as on Windows Phone
                val iconDp = ((if (small) wDp * (if (face.count > 0) 0.36f else 0.46f) else min(wDp, hDp) * (if (hasPreview) 0.26f else 0.32f)) * m.iconScale)
                    .coerceAtMost(min(wDp, hDp) * 0.86f)
                    // With a message preview the icon keeps clear of the text (big icon sizes made them overlap)
                    .let { d -> if (!hasPreview) d else d.coerceAtMost(if (wide) hDp * 0.45f else hDp * 0.84f - 68f).coerceAtLeast(16f) }
                val iconAlign = when {
                    hasPreview && wide -> Alignment.CenterStart
                    hasPreview -> Alignment.TopCenter
                    else -> Alignment.Center
                }
                val iconPad = when {
                    hasPreview && wide -> Modifier.padding(start = 18.dp, bottom = 12.dp)
                    hasPreview -> Modifier.padding(top = (hDp * 0.16f).dp)
                    else -> Modifier
                }
                if (hasPreview) {
                    // Newest message: beside the icon on a wide tile, one line above the name on a medium one
                    Column(
                        if (wide) Modifier.align(Alignment.CenterStart).padding(start = (iconDp * 2.2f + 28f).dp, end = 10.dp, bottom = 12.dp)
                        else Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = if (m.reply != null) 40.dp else 9.dp, bottom = 26.dp)
                    ) {
                        BasicText(
                            face.from.orEmpty(),
                            style = textStyle(if (wide) 15 else 12, FontWeight.SemiBold, ink),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (!face.text.isNullOrBlank()) BasicText(
                            face.text,
                            style = textStyle(if (wide) 14 else 12, color = ink.copy(alpha = 0.85f)),
                            maxLines = if (wide) 2 else 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(Modifier.align(iconAlign).then(iconPad), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        m.iconSpec != null && icon != null -> Image(icon, contentDescription = null, modifier = Modifier.size(iconDp.dp))
                        m.glyph != null -> Glyph(m.glyph, ink, iconDp.dp)
                        icon != null -> Image(icon, contentDescription = null, modifier = Modifier.size(iconDp.dp))
                    }
                    if (face.count > 0) {
                        // On a small tile the number is about two thirds of the icon's height, right beside it
                        Spacer(Modifier.width(if (small) 3.dp else 6.dp))
                        BasicText(
                            if (face.count > 99) "99+" else face.count.toString(),
                            style = textStyle((iconDp * (if (small) 0.58f else 0.62f)).roundToInt().coerceAtLeast(11), if (small) FontWeight.Normal else FontWeight.Light, ink),
                            maxLines = 1, softWrap = false
                        )
                    }
                }
            }
            is Face.Folder -> FolderFace(face, m.tile.size, small, ink, m.tileColor ?: p.accent, state, repo)
            is Face.People -> PeopleFace(face, m.tile.size, ink, m.tileColor ?: p.accent, state, repo, alive)
            is Face.Contact -> PersonSquare(face.person, ink, state, repo, initialsSp = if (small) 18 else 34)
            Face.Brand -> if (small) {
                if (wDp >= hDp * 1.6f) Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val iconDp = (hDp * 0.42f).coerceIn(16f, 36f)
                    when {
                        m.iconSpec != null && icon != null -> Image(icon, contentDescription = null, modifier = Modifier.size(iconDp.dp))
                        m.glyph != null -> Glyph(m.glyph, ink, iconDp.dp)
                        icon != null -> Image(icon, contentDescription = null, modifier = Modifier.size(iconDp.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        m.label, style = textStyle(min(hDp * 0.3f, 24f).roundToInt(), FontWeight.Light, ink),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                } else {
                    val initials = m.label.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
                    BasicText(
                        initials.ifBlank { "?" }, style = textStyle(min(wDp * 0.4f, 34f).roundToInt(), FontWeight.Light, ink),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            } else {
                val wide = wDp > hDp * 1.5f
                val iconDp = (min(wDp, hDp) * 0.22f).coerceIn(20f, 40f)
                Box(Modifier.align(Alignment.TopStart).padding(10.dp)) {
                    when {
                        m.iconSpec != null && icon != null -> Image(icon, contentDescription = null, modifier = Modifier.size(iconDp.dp))
                        m.glyph != null -> Glyph(m.glyph, ink, iconDp.dp)
                        icon != null -> Image(icon, contentDescription = null, modifier = Modifier.size(iconDp.dp))
                    }
                }
                val sp = when { hDp > 150f -> 30; wide -> 24; else -> 20 }
                BasicText(
                    m.label,
                    style = textStyle(sp, FontWeight.Light, ink).copy(lineHeight = (sp * 1.12f).sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = 9.dp, bottom = 8.dp)
                )
            }
            is Face.Widget -> WidgetFace(face.id, wDp, hDp, ink, editing = state.editingId != null) { state.editingId = m.tile.id }
            is Face.Music -> {
                // Album art behind the song (Win Settings > music), darkened for the text and rings
                val art = face.art
                if (state.tileArt && art != null) {
                    Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
                }
                MusicFace(face, m, ink, m.tile.size, wDp, hDp, state.editingId == null, live)
            }
            is Face.Text -> if (small) CompactText(face, m.glyph, wDp, hDp, ink, icon) else if (face.hero) HeroText(face, wDp, hDp, ink, fontScale) else {
                val fit = fitText(face, wDp, hDp)
                Column(
                    Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    face.big?.let {
                        BasicText(
                            it,
                            style = tileBig(fit.big, ink),
                            maxLines = 1
                        )
                    }
                    face.lines.forEachIndexed { i, line ->
                        BasicText(
                            line.text,
                            style = tileLine(fit.line, line.bold, ink),
                            maxLines = fit.maxLines[i],
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        // A music tile uses the bottom for its controls; a widget has no name line
        if (!small && face !is Face.Music && face !is Face.Widget && face !is Face.Brand && !(face is Face.Text && face.hero)) {
            val overFaces = face is Face.People && face.people.isNotEmpty()
            if (overFaces) NameShade()
            BasicText(
                m.label,
                style = fitLine(m.label, textStyle(14, if (overFaces) FontWeight.SemiBold else SemiLight, ink), wDp - if (m.reply != null) 50f else 19f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = if (m.reply != null) 40.dp else 9.dp, bottom = 6.dp)
            )
        }
    }
}

private fun tileBig(size: Float, ink: Color) = textStyle(20, FontWeight.Light, ink).copy(fontSize = size.sp, lineHeight = (size * 1.08f).sp)

private fun tileLine(size: Float, bold: Boolean, ink: Color) =
    textStyle(14, if (bold) FontWeight.SemiBold else FontWeight.Normal, ink).copy(fontSize = (if (bold) size + 1f else size).sp)

/** [style] made smaller, down to 60%, until [text] fits on one line of [widthDp]. */
@Composable
private fun fitLine(text: String, style: androidx.compose.ui.text.TextStyle, widthDp: Float): androidx.compose.ui.text.TextStyle {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    return remember(text, style, widthDp, density) {
        val room = widthDp * density.density
        var k = 1f
        while (k > 0.6f && measurer.measure(text, style.copy(fontSize = style.fontSize * k), softWrap = false, maxLines = 1).size.width > room) k -= 0.05f
        if (k == 1f) style else style.copy(fontSize = style.fontSize * k)
    }
}

/** Text sizes (sp) that fit a tile, and how many lines each text may take. */
private class TextFit(val big: Float, val line: Float, val maxLines: List<Int>)

/**
 * Sizes a tile's text by measuring it: short lines shrink until they fit the width, then the big value and after it the
 * lines until all of it ends above the tile's name. Longer texts (notes, messages) get as many whole lines as are left.
 */
@Composable
private fun fitText(face: Face.Text, wDp: Float, hDp: Float): TextFit {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    return remember(face, wDp, hDp, density) {
        val px = density.density
        val ink = Color.White
        fun size(text: String, style: androidx.compose.ui.text.TextStyle) = measurer.measure(text, style, softWrap = false, maxLines = 1).size
        val width = (wDp - 21f) * px
        // Above: 8 dp. Below: the name, its 6 dp and a little air
        val room = (hDp - 16f) * px - size("Ag", textStyle(14, SemiLight, ink)).height
        val gap = 2f * px
        val bigBase = min(hDp * 0.32f, 60f) / density.fontScale
        val lineBase = if (hDp > 150f) 17f else 14f
        val single = face.lines.filter { it.maxLines == 1 }
        var big = 1f
        var line = 1f
        fun height(): Float {
            val value = if (face.big == null) 0f else bigBase * big * 1.08f * density.fontScale * px + gap
            return value + face.lines.sumOf { size("Ag", tileLine(lineBase * line, it.bold, ink)).height + gap.toDouble() }.toFloat() - gap
        }
        while (line > 0.7f && single.any { size(it.text, tileLine(lineBase * line, it.bold, ink)).width > width }) line -= 0.05f
        if (face.big != null) while (big > 0.5f && size(face.big, tileBig(bigBase * big, ink)).width > width) big -= 0.05f
        while (big > 0.7f && face.big != null && height() > room) big -= 0.05f
        while (line > 0.6f && height() > room) line -= 0.05f
        var free = room - height()
        val counts = face.lines.map { l ->
            val each = size("Ag", tileLine(lineBase * line, l.bold, ink)).height.toFloat()
            val more = (free / each).toInt().coerceIn(0, l.maxLines - 1)
            free -= more * each
            1 + more
        }
        TextFit(bigBase * big, lineBase * line, counts)
    }
}

/** The clock: the time as big as the tile allows, the day and date along the bottom (one line on a wide tile). */
@Composable
private fun HeroText(face: Face.Text, wDp: Float, hDp: Float, ink: Color, fontScale: Float) {
    val wide = wDp > hDp * 1.5f
    val lines = if (wide) listOf(face.lines.joinToString(", ") { it.text }) else face.lines.map { it.text }
    // The longest line decides: the day and the date keep the same size
    val lineStyle = textStyle(if (hDp > 150f) 18 else 15, color = ink)
        .let { base -> lines.map { fitLine(it, base, wDp - 21f) }.minBy { it.fontSize.value } }
    // What the lines leave free, less the room a line of text needs around its digits
    val room = hDp - 10f - lines.size * lineStyle.fontSize.value * 1.35f * fontScale
    val max = ((room / 1.2f).coerceIn(20f, 150f) / fontScale).coerceAtLeast(10f)
    Box(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 7.dp)) {
        BasicText(
            face.big.orEmpty(),
            style = textStyle(max.roundToInt(), FontWeight.Light, ink), maxLines = 1,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = max.sp, stepSize = 1.sp),
            modifier = Modifier.align(Alignment.TopStart).fillMaxWidth()
        )
        Column(Modifier.align(Alignment.BottomStart)) {
            lines.forEach { BasicText(it, style = lineStyle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/**
 * A tile with a gallery picture of the user's own: the picture covers the tile, with the unread count in the top
 * corner and the newest message (if any) over the darkened picture. The name line is drawn by [FaceView].
 */
@Composable
private fun PictureFace(face: Face.Iconic, picture: ImageBitmap, small: Boolean, ink: Color, reply: Boolean) {
    Box(Modifier.fillMaxSize()) {
        Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        val message = !small && face.from != null
        if (message) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        // A shade only along the bottom keeps the name readable on a bright picture
        else if (!small) Box(
            Modifier.fillMaxSize().background(
                androidx.compose.ui.graphics.Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))
            )
        )
        if (message) Column(Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = if (reply) 40.dp else 9.dp, bottom = 26.dp)) {
            BasicText(face.from.orEmpty(), style = textStyle(13, FontWeight.SemiBold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!face.text.isNullOrBlank()) BasicText(
                face.text, style = textStyle(12, color = ink.copy(alpha = 0.9f)), maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (face.count > 0) BasicText(
            if (face.count > 99) "99+" else face.count.toString(),
            style = textStyle(if (small) 12 else 15, FontWeight.SemiBold, Color.White),
            modifier = Modifier.align(Alignment.TopEnd).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = if (small) 5.dp else 7.dp, vertical = 1.dp)
        )
    }
}

/**
 * A music tile while a song plays or is paused: no album art, just the tile colour, the song and the
 * Windows Phone round buttons, laid out by tile size. Small: one play/pause ring. Medium: three rings
 * under the song. Wide: rings bottom right, app name bottom left. Large: bigger song, big rings.
 * Ring and text sizes follow the tile's real size, so six-per-row tiles fit too.
 */
@Composable
private fun MusicFace(face: Face.Music, m: TileModel, ink: Color, size: TileSize, wDp: Float, hDp: Float, controls: Boolean, live: LiveInfo) {
    val playIcon = if (face.playing) Glyphs.pauseSolid else Glyphs.playSolid
    val playLabel = if (face.playing) tr("Pause") else tr("Play")
    val playPause = { if (face.last) live.resumeLast() else live.playPause() }
    @Composable
    fun Rings(ring: Float, gap: Float, modifier: Modifier) {
        if (face.last) { MediaRing(playIcon, playLabel, ink, ring, controls, modifier, onClick = playPause); return }
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap.dp), verticalAlignment = Alignment.CenterVertically) {
            MediaRing(Glyphs.prevSolid, tr("Previous"), ink, ring, controls) { live.skip(next = false) }
            MediaRing(playIcon, playLabel, ink, ring, controls, onClick = playPause)
            MediaRing(Glyphs.nextSolid, tr("Next"), ink, ring, controls) { live.skip(next = true) }
        }
    }
    @Composable
    fun Song(titleSp: Int, titleWeight: FontWeight, titleLines: Int, artistSp: Int, artistWeight: FontWeight, modifier: Modifier) {
        Column(modifier) {
            BasicText(face.title, style = textStyle(titleSp, titleWeight, ink), maxLines = titleLines, overflow = TextOverflow.Ellipsis)
            if (face.artist.isNotBlank()) {
                BasicText(face.artist, style = textStyle(artistSp, artistWeight, ink.copy(alpha = 0.9f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        when (size.look) {
            TileSize.Small -> {
                val ring = (min(wDp, hDp) * 0.5f).coerceIn(28f, 44f)
                MediaRing(playIcon, playLabel, ink, ring, controls, Modifier.align(Alignment.Center), onClick = playPause)
            }
            TileSize.Medium -> {
                val ring = ((wDp - 36f) / 3.6f).coerceIn(24f, 38f)
                val roomy = wDp >= 150f
                Song(if (roomy) 15 else 13, FontWeight.SemiBold, 2, if (roomy) 13 else 11, FontWeight.Normal,
                    Modifier.padding(start = 10.dp, end = 10.dp, top = 9.dp))
                Rings(ring, ring * 0.22f, Modifier.align(Alignment.BottomCenter).padding(bottom = (hDp * 0.07f).coerceAtLeast(6f).dp))
            }
            TileSize.Wide -> {
                val ring = (hDp * 0.23f).coerceIn(28f, 44f)
                val roomy = hDp >= 150f
                Song(if (roomy) 18 else 15, FontWeight.SemiBold, 2, if (roomy) 14 else 12, FontWeight.Normal,
                    Modifier.padding(start = 14.dp, end = 14.dp, top = 11.dp))
                BasicText(m.label, style = textStyle(13, SemiLight, ink), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 9.dp, bottom = 6.dp).fillMaxWidth(0.45f))
                Rings(ring, ring * 0.25f, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 10.dp))
            }
            TileSize.Large -> {
                val ring = (wDp * 0.15f).coerceIn(40f, 60f)
                val roomy = wDp >= 300f
                Song(if (roomy) 26 else 21, FontWeight.Light, 3, if (roomy) 17 else 14, FontWeight.SemiBold,
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp))
                Rings(ring, ring * 0.4f, Modifier.align(Alignment.BottomCenter).padding(bottom = (hDp * 0.17f).dp))
                BasicText(m.label, style = textStyle(14, SemiLight, ink), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 8.dp))
            }
            else -> Unit
        }
    }
}

/** A Windows Phone media button: a ring with a solid shape inside. Drawn but not pressable in edit mode. */
@Composable
private fun MediaRing(icon: ImageVector, label: String, ink: Color, ringDp: Float, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(ringDp.dp)
            .clip(CircleShape)
            .border((if (ringDp >= 48f) 2.5f else 2f).dp, ink, CircleShape)
            .then(if (enabled) Modifier.plainClick(label, onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Glyph(icon, ink, (ringDp * 0.4f).dp)
    }
}

/** Grid size of a folder or people tile by tile size: columns to rows. */
private fun mosaicGrid(size: TileSize): Pair<Int, Int> = when (size.look) {
    // As on Windows Phone 8.1: nine faces on a medium tile, the same size of face on wide and large ones
    TileSize.Medium -> 3 to 3
    TileSize.Wide -> 6 to 3
    TileSize.Large -> 6 to 6
    else -> 2 to 2
}

@Composable
private fun FolderFace(face: Face.Folder, size: TileSize, small: Boolean, ink: Color, fill: Color, state: LauncherState, repo: AppRepository) {
    // One app per block of the tile: 2x2 shows four, 2x3 six, 4x2 eight, 3x3 nine, 4x4 sixteen.
    // A 1x1 folder keeps its four small ones; a one-row bar shows two per block, a one-wide tile one per row.
    val (cols, rows) = when {
        small -> 2 to 2
        size.h == 1 -> size.w * 2 to 1
        size.w == 1 -> 1 to size.h
        else -> size.w to size.h
    }
    // Windows Phone 8.1 live folder: the folder a darker shade, each app a small solid tile on it (no outlines)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f))) {
        Column(
            Modifier.fillMaxSize().padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = if (small) 6.dp else 24.dp)
        ) {
            for (r in 0 until rows) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (c in 0 until cols) {
                        val app = face.apps.getOrNull(r * cols + c)
                        BoxWithConstraints(Modifier.weight(1f).fillMaxSize().padding(2.dp), contentAlignment = Alignment.Center) {
                            if (app != null) {
                                // A mini tile in the app's own tile colour, else the folder's colour (as in the open folder)
                                val side = min(maxWidth.value, maxHeight.value).dp
                                val own = state.customs[app.key]?.tileColor?.let { Color(it) }
                                Box(
                                    Modifier.fillMaxSize().background(own ?: fill, shapeOf(state.rounded, 3)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    MiniAppIcon(app, state, repo, side * 0.6f)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (face.count > 0 && !small) {
            BasicText(
                if (face.count > 99) "99+" else face.count.toString(),
                style = textStyle(13, FontWeight.SemiBold, ink),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 6.dp)
            )
        }
    }
}

@Composable
private fun MiniAppIcon(app: AppItem, state: LauncherState, repo: AppRepository, size: androidx.compose.ui.unit.Dp) {
    val white = state.whiteIcons
    val pack = state.iconPack
    val spec = state.customs[app.key]?.icon
    val bmp by produceState<ImageBitmap?>(null, app.key, white, pack, spec) { value = repo.icon(app, white, 96, pack, spec) }
    bmp?.let { SquareIcon(it, state.customs[app.key]?.fillsTile == true, size, state.rounded, radius = 3) }
}

@Composable
private fun PeopleFace(face: Face.People, size: TileSize, ink: Color, fill: Color, state: LauncherState, repo: AppRepository, alive: Boolean) {
    if (face.people.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(10.dp)) {
            Glyph(Glyphs.people, ink, 30.dp)
            Spacer(Modifier.height(6.dp))
            BasicText(tr("Tap to add people"), style = textStyle(12, color = ink), maxLines = 2)
        }
        return
    }
    val (cols, rows) = mosaicGrid(size)
    val n = cols * rows
    val people = face.people
    // Who is on each square. Fewer people than squares: they repeat, as on the old people tile
    val shown = remember(people, n) { androidx.compose.runtime.mutableStateListOf(*Array(n) { it % people.size }) }
    val turns = remember(n) { List(n) { Animatable(0f) } }
    // Now and then one person takes a 2x2 block of squares (its top-left square; -1 = none)
    var bigAt by remember(n) { mutableIntStateOf(-1) }
    var bigWho by remember { mutableIntStateOf(0) }
    val bigTurn = remember { Animatable(90f) }
    fun underBig(sq: Int): Boolean {
        if (bigAt < 0) return false
        val r = sq / cols - bigAt / cols
        val c = sq % cols - bigAt % cols
        return r in 0..1 && c in 0..1
    }
    // As on Windows Phone 8.1: every few seconds a face turns over to someone not on the tile (two at once on
    // the bigger tiles), and every so often one person turns in big over four squares, then away again.
    // Only while the tile is live and on screen and Start is showing; it rests with the rest of Start.
    LaunchedEffect(alive, people.size, n, state.animations) {
        if (!alive || !state.animations || people.size < 2) return@LaunchedEffect
        delay(1000L + kotlin.random.Random.nextLong(1500L))
        var step = 0
        while (true) {
            delay(PEOPLE_EVERY_MS)
            if (Idle.resting()) continue
            step++
            when {
                bigAt >= 0 && step % 3 == 0 -> {
                    bigTurn.animateTo(90f, tween(280, easing = LinearEasing))
                    bigAt = -1
                }
                bigAt < 0 && step % 5 == 0 && cols >= 2 && rows >= 2 -> {
                    val onTile = shown.toSet()
                    bigWho = people.indices.filter { it !in onTile }.ifEmpty { people.indices.toList() }.random()
                    bigAt = kotlin.random.Random.nextInt(rows - 1) * cols + kotlin.random.Random.nextInt(cols - 1)
                    bigTurn.snapTo(-90f)
                    bigTurn.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
                }
                else -> {
                    val free = (0 until n).filter { !underBig(it) }
                    free.shuffled().take(if (n >= 18) 2 else 1).forEachIndexed { k, sq ->
                        launch {
                            delay(k * 300L)
                            turns[sq].animateTo(90f, tween(260, easing = LinearEasing))
                            val onTile = shown.toSet()
                            val pool = people.indices.filter { it !in onTile }.ifEmpty { people.indices.filter { it != shown[sq] } }
                            if (pool.isNotEmpty()) shown[sq] = pool.random()
                            turns[sq].snapTo(-90f)
                            turns[sq].animateTo(0f, tween(340, easing = FastOutSlowInEasing))
                        }
                    }
                }
            }
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = 2.dp
        val cw = (maxWidth - gap * (cols - 1)) / cols
        val ch = (maxHeight - gap * (rows - 1)) / rows
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (r in 0 until rows) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until cols) {
                        val sq = r * cols + c
                        val person = people[shown.getOrElse(sq) { sq }.coerceIn(0, people.size - 1)]
                        Box(Modifier.weight(1f).fillMaxSize().graphicsLayer {
                            rotationX = turns[sq].value
                            cameraDistance = 12f * density
                        }) {
                            // No photo: a plain lighter or darker shade of the tile colour, as on Windows Phone 8.1
                            PersonSquare(person, ink, state, repo, initialsSp = 18, shade = accentShade(fill, person.lookup), initials = n <= 4)
                        }
                    }
                }
            }
        }
        if (bigAt >= 0) {
            val bc = bigAt % cols
            val br = bigAt / cols
            Box(
                Modifier
                    .offset(x = (cw + gap) * bc, y = (ch + gap) * br)
                    .size(cw * 2 + gap, ch * 2 + gap)
                    .graphicsLayer { rotationX = bigTurn.value; cameraDistance = 12f * density }
                    .background(fill)
            ) {
                val who = people[bigWho.coerceIn(0, people.size - 1)]
                PersonSquare(who, ink, state, repo, initialsSp = 24, shade = accentShade(fill, who.lookup))
            }
        }
    }
}

/**
 * One of four shades of [base] for someone with no photo, always the same for the same person: the colour
 * itself, two lighter ones and a darker one, so a tile of faces reads as a mosaic, as on Windows Phone 8.1.
 */
internal fun accentShade(base: Color, key: String): Color = when (Math.floorMod(key.hashCode(), 4)) {
    0 -> base
    1 -> androidx.compose.ui.graphics.lerp(base, Color.White, 0.18f)
    2 -> androidx.compose.ui.graphics.lerp(base, Color.White, 0.36f)
    else -> androidx.compose.ui.graphics.lerp(base, Color.Black, 0.14f)
}

/** How often the people tile turns a face (or shows someone big). */
private const val PEOPLE_EVERY_MS = 2600L

/**
 * A text tile (battery, steps, notes, weather...) one block wide or high: the value, sized to fit.
 * 1x1: the value and a word under it. A bar (2x1 and wider): the glyph, then the value and a line.
 * Tall (1x2 and taller): the glyph above the value.
 */
@Composable
private fun CompactText(face: Face.Text, glyph: androidx.compose.ui.graphics.vector.ImageVector?, wDp: Float, hDp: Float, ink: Color, icon: ImageBitmap? = null) {
    val big = face.big
    val line = face.lines.firstOrNull()?.text
    @Composable
    fun Value(text: String, maxSp: Float) = BasicText(
        text, style = textStyle(maxSp.roundToInt(), FontWeight.Light, ink), maxLines = 1,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = maxSp.sp, stepSize = 1.sp)
    )
    @Composable
    fun Small(text: String, sp: Int, width: Float) = BasicText(text, style = fitLine(text, textStyle(sp, color = ink), width), maxLines = 1, overflow = TextOverflow.Ellipsis)
    when {
        // A bar: glyph on the left, value and a line beside it
        wDp >= hDp * 1.6f -> Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (glyph != null) {
                Glyph(glyph, ink, (hDp * 0.36f).dp)
                Spacer(Modifier.width(10.dp))
            } else if (icon != null) {
                Image(icon, contentDescription = null, modifier = Modifier.size((hDp * 0.42f).coerceIn(16f, 36f).dp))
                Spacer(Modifier.width(10.dp))
            }
            // The width beside the glyph or icon
            val beside = wDp - 21f - (if (glyph != null) hDp * 0.36f + 10f else if (icon != null) (hDp * 0.42f).coerceIn(16f, 36f) + 10f else 0f)
            Column(Modifier.weight(1f)) {
                if (big != null) Value(big, min(hDp * 0.38f, 30f))
                if (line != null) {
                    // No value (a message): the sender in bold and the message under it
                    if (big == null) BasicText(line, style = textStyle(if (hDp > 70f) 13 else 11, FontWeight.SemiBold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    else Small(line, if (hDp > 70f) 12 else 10, beside)
                }
                if (big == null) face.lines.getOrNull(1)?.text?.takeIf { it.isNotBlank() }?.let { Small(it, if (hDp > 70f) 12 else 10, beside) }
            }
        }
        // Tall: glyph on top, value under it
        hDp >= wDp * 1.6f -> Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (glyph != null) Glyph(glyph, ink, (wDp * 0.4f).dp)
            Spacer(Modifier.height(8.dp))
            if (big != null) Value(big, min(wDp * 0.3f, 28f))
            if (line != null) Small(line, 10, wDp - 17f)
        }
        // 1x1: the value, and a word under it when there is room
        else -> Column(Modifier.fillMaxSize().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (big != null) {
                Value(big, min(wDp * 0.3f, 30f))
                if (line != null && wDp > 64f) Small(line, 9, wDp - 13f)
            } else {
                if (glyph != null) Glyph(glyph, ink, (wDp * 0.36f).dp)
                if (line != null && wDp > 64f) { Spacer(Modifier.height(4.dp)); Small(line, 9, wDp - 13f) }
            }
        }
    }
}

/**
 * A widget tile: the widget's own view. It keeps its own taps; holding it starts edit mode like any
 * tile, and in edit mode a cover over it lets the tile be dragged and resized instead.
 */
@Composable
private fun WidgetFace(id: Int, wDp: Float, hDp: Float, ink: Color, editing: Boolean, onLongPress: () -> Unit) {
    val make = LocalWidgetHost.current
    val view = remember(id) { make?.invoke(id) }
    if (view == null) {
        Column(Modifier.fillMaxSize().padding(10.dp)) {
            Glyph(Glyphs.toggles, ink, 26.dp)
            Spacer(Modifier.height(6.dp))
            BasicText(tr("This widget is no longer available. Hold to unpin."), style = textStyle(12, color = ink), maxLines = 3)
        }
        return
    }
    val longPressNow by rememberUpdatedState(onLongPress)
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(id) {
                // Watches before the widget does, so a hold still opens edit mode
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val slop = viewConfiguration.touchSlop
                    val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val c = e.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed || (c.position - down.position).getDistance() > slop) break
                        }
                        false
                    } ?: true
                    if (held) {
                        longPressNow()
                        // The rest of this touch belongs to edit mode, not to the widget
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            e.changes.forEach { it.consume() }
                            if (e.changes.none { it.pressed }) break
                        }
                    }
                }
            }
    ) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { (view.parent as? android.view.ViewGroup)?.removeView(view); view },
            modifier = Modifier.fillMaxSize(),
            update = { v ->
                @Suppress("DEPRECATION")
                (v as? android.appwidget.AppWidgetHostView)?.updateAppWidgetSize(null, wDp.toInt(), hDp.toInt(), wDp.toInt(), hDp.toInt())
            }
        )
        // Edit mode: the widget gets no touches, so the tile can be moved
        if (editing) Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
    }
}

/** A contact's photo, or their initials when there is no photo (or no contacts access). */
@Composable
fun PersonSquare(
    person: Person,
    ink: Color,
    state: LauncherState,
    repo: AppRepository,
    initialsSp: Int = 18,
    /** Someone with no photo: this shade of the tile colour (the people tile, as on Windows Phone 8.1). */
    shade: Color? = null,
    initials: Boolean = true
) {
    val photo by produceState<ImageBitmap?>(null, person.lookup, state.resumeSignal) { value = repo.contactPhoto(person.lookup) }
    Box(Modifier.fillMaxSize().background(shade ?: Color.Black.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        val ph = photo
        if (ph != null) {
            Image(ph, contentDescription = person.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else if (initials) {
            val initials = person.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
            BasicText(initials.ifBlank { "?" }, style = textStyle(initialsSp, FontWeight.Light, ink))
        }
    }
}

@Composable
private fun rememberMinuteClock(resumeSignal: Int, active: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Ticks on the minute while Start is on screen; catches up at once when it comes back
    LaunchedEffect(resumeSignal, active) {
        now = System.currentTimeMillis()
        if (!active) return@LaunchedEffect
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
        0 -> tr("Today")
        1 -> tr("Tomorrow")
        else -> fmt("EEEE", ms)
    }
}

private fun gb(bytes: Long): String {
    val g = bytes / 1_000_000_000.0
    return if (g >= 10) "${g.roundToInt()} GB" else "%.1f GB".format(g)
}

private fun weatherGlyph(code: Int?): ImageVector = when (code ?: -1) {
    0, 1 -> Glyphs.sun
    in 51..67, in 80..82, in 95..99 -> Glyphs.rain
    else -> Glyphs.cloud
}

/**
 * A tile with nothing new to show still turns over (Win Settings > live tiles, or the tile's own menu): an
 * app or contact tile to its name. Not a tile the user made still, a small one, or one that already has a back face.
 */
private fun withIdleBack(m: TileModel, on: Boolean): TileModel {
    if (!on || m.still || m.back != null) return m
    val f = m.front
    val sz = m.tile.size
    val bar = sz.h == 1 && sz.w >= 2
    val idle = f is Face.Contact || (f is Face.Iconic && f.from == null && (sz.look != TileSize.Small || bar))
    return if (idle) m.copy(back = Face.Brand) else m
}

/** Applies the user's name, icon and colours for this tile. */
private fun withCustom(m: TileModel, c: AppCustom?): TileModel {
    if (c == null) return m
    // Live tile off: no flip, and no message preview (the unread count stays)
    val liveOff = c.live == false
    // Unread count turned off for this tile
    val noBadge = c.badge == false
    val front = when (val f = m.front) {
        is Face.Iconic -> if (noBadge) f.copy(count = 0) else f
        is Face.Folder -> if (noBadge) f.copy(count = 0) else f
        else -> f
    }
    return m.copy(
        label = c.label?.takeIf { it.isNotBlank() } ?: m.label,
        iconSpec = c.icon,
        pictureFill = c.fillsTile,
        tileColor = c.tileColor?.let { Color(it) },
        textColor = c.labelColor?.let { Color(it) } ?: Color.White,
        iconScale = c.iconScale ?: 1f,
        still = liveOff,
        anim = c.anim,
        back = if (liveOff) null else m.back,
        reply = if (liveOff) null else m.reply,
        // A still folder or people tile shows its plain icon instead of the little pictures
        front = when {
            !liveOff -> front
            front is Face.Iconic -> Face.Iconic(front.count)
            front is Face.Folder -> Face.Iconic(front.count)
            front is Face.People -> Face.Iconic(0)
            front is Face.Music -> Face.Iconic(0)
            else -> front
        }
    )
}

private fun buildModel(
    t: Tile,
    byKey: Map<String, AppItem>,
    repo: AppRepository,
    live: LiveInfo,
    weather: WeatherRepository,
    counts: Map<String, Int>,
    latest: Map<String, LatestNote>,
    now: Long,
    is24: Boolean,
    liveOn: Boolean,
    folders: Map<String, List<String>>,
    people: List<Person>,
    stepGoal: Int,
    off: Set<InnerApp>,
    notes: List<QuickNote>,
    dataLimitMb: Int = 0
): TileModel? {
    if (isFolderKey(t.key)) {
        val inside = folders[t.key].orEmpty().mapNotNull { byKey[it] }
        // An empty folder (its apps taken out or uninstalled) stays on Start as a plain folder tile, so it
        // can be seen, filled again from its + or unpinned. It used to be hidden, yet still listed under
        // "add to folder" in the app list.
        if (inside.isEmpty()) return TileModel(t, null, tr("Folder"), Face.Iconic(0), null, Glyphs.folder)
        val count = if (liveOn) inside.filter { it.isMainUser }.sumOf { counts[it.packageName] ?: 0 } else 0
        return TileModel(t, null, tr("Folder"), Face.Folder(inside, count), null, Glyphs.folder)
    }
    val timePattern = if (is24) "H:mm" else "h:mm"
    val alarm = live.nextAlarmMs
    val alarmFace = alarm?.let { Face.Text(fmt(timePattern, it), listOf(Line(tr("Next alarm"), true), Line(dayLabel(it, now)))) }
    when (t.key) {
        CLOCK_TILE -> return TileModel(
            t, null, tr("Clock"),
            front = Face.Text(fmt(timePattern, now), listOf(Line(fmt("EEEE", now)), Line(fmt("d MMMM", now))), hero = true),
            back = if (liveOn) alarmFace else null,
            glyph = Glyphs.clock
        )
        BATTERY_TILE -> {
            val b = live.battery
            return TileModel(
                t, null, tr("Battery"),
                front = Face.Text(b?.let { "${it.level}%" } ?: "", listOf(Line(if (b?.charging == true) tr("charging") else tr("battery")))),
                // Static: no back face, so it never flips
                back = null,
                glyph = if (b?.charging == true) Glyphs.bolt else Glyphs.battery
            )
        }
        WEATHER_TILE -> {
            val w = weather.weather
            val f = weather.fahrenheit
            val front = if (w == null) {
                Face.Text(null, listOf(Line(tr("Weather"), true), Line(if (weather.hasPlace) tr("Loading...") else tr("Pick a place in Win Settings"))))
            } else {
                val today = listOf(
                    Line(w.place.ifBlank { tr("Weather") }, true),
                    Line("${WeatherParser.describe(w.code)}, ${WeatherParser.temp(w.maxC, f)} / ${WeatherParser.temp(w.minC, f)}")
                )
                // A large tile has room for the next days; smaller ones keep to today
                val days = if (t.size.look == TileSize.Large) w.days.map { d ->
                    Line("${d.day}  ${WeatherParser.temp(d.maxC, f)} / ${WeatherParser.temp(d.minC, f)}  ${WeatherParser.describe(d.code)}")
                } else emptyList()
                Face.Text(WeatherParser.temp(w.tempC, f), today + days)
            }
            // Static: no back face, so it never flips
            return TileModel(t, null, tr("Weather"), front, null, weatherGlyph(w?.code))
        }
        STEPS_TILE -> {
            val steps = live.stepsToday
            val front = if (steps == null) {
                Face.Text(null, listOf(Line(tr("Steps"), true), Line(if (live.hasStepPermission()) tr("No step counter") else tr("Tap to allow"))))
            } else {
                Face.Text("%,d".format(steps), listOf(Line(tr("steps today"))))
            }
            val back = steps?.takeIf { liveOn }?.let {
                Face.Text(null, listOf(Line(tr("Goal {0}", "%,d".format(stepGoal)), true), Line(tr("{0}% done", it * 100 / stepGoal.coerceAtLeast(1)))))
            }
            return TileModel(t, null, tr("Steps"), front, back, Glyphs.steps)
        }
        PEOPLE_TILE -> return TileModel(t, null, tr("People"), Face.People(people), null, Glyphs.people)
        SETTINGS_TILE -> return TileModel(t, null, tr("Win Settings"), Face.Iconic(0), null, Glyphs.gear)
        PHOTOS_TILE -> return TileModel(
            t, null, tr("Photos"),
            front = Face.Text(null, listOf(Line(tr("Photos"), true), Line(tr("Tap to pick a few pictures"), maxLines = 2))),
            back = null,
            glyph = Glyphs.photo
        )
        MUSIC_TILE -> {
            val playing = live.nowPlaying?.takeIf { liveOn }
            val front: Face = playing?.let { Face.Music(it.title, it.artist, it.playing, it.art) }
                ?: live.lastSong?.takeIf { liveOn }?.let { Face.Music(it.title, it.artist, false, it.art, last = true) }
                ?: Face.Iconic(0)
            return TileModel(t, null, tr("Music"), front, null, Glyphs.music)
        }
        // Turned off in Win Settings: the tile stays saved but is not drawn
        ME_TILE -> {
            if (InnerApp.Notifications in off) return null
            fun appName(pkg: String) = byKey.values.firstOrNull { it.packageName == pkg && it.isMainUser }?.label ?: ""
            val newest = if (liveOn) latest.entries.sortedByDescending { it.value.postedAt } else emptyList()
            val top = newest.firstOrNull()
            val front = Face.Iconic(counts.values.sum(), top?.let { it.value.title.ifBlank { appName(it.key) } }, top?.value?.text)
            val back = newest.take(4).takeIf { it.size > 1 }?.let { list ->
                Face.Text(null, list.map { (pkg, n) -> Line(listOf(appName(pkg), n.title).filter { it.isNotBlank() }.joinToString(": ")) })
            }
            return TileModel(t, null, tr("Notifications"), front, back, Glyphs.bell)
        }
        QUICK_TILE -> {
            if (InnerApp.Quick in off) return null
            return TileModel(t, null, tr("Quick settings"), Face.Iconic(0), null, Glyphs.toggles)
        }
        CALC_TILE -> return TileModel(t, null, tr("Calculator"), Face.Iconic(0), null, Glyphs.calculator)
        com.winlauncher.app.data.GAMES_TILE -> return TileModel(t, null, tr("Games"), Face.Iconic(0), null, Glyphs.gamepad)
        NOTES_TILE -> {
            if (InnerApp.Notes in off) return null
            val n = notes.firstOrNull()
            val front: Face = if (n == null) Face.Iconic(0) else {
                val first = n.text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim()
                val rest = n.text.trim().removePrefix(first).trim()
                Face.Text(null, listOf(Line(first, true), Line(rest, maxLines = if (t.size.look == TileSize.Large) 12 else 4)).filter { it.text.isNotBlank() })
            }
            return TileModel(t, null, tr("Notes"), front, null, Glyphs.note)
        }
        STORAGE_TILE -> {
            val st = live.storage
            val front = Face.Text(st?.let { gb(it.freeBytes) } ?: "", listOf(Line(tr("free"))))
            val back = st?.takeIf { liveOn }?.let {
                Face.Text(null, listOf(Line(tr("Storage"), true), Line(tr("{0} used", gb(it.totalBytes - it.freeBytes))), Line(tr("of {0}", gb(it.totalBytes)))))
            }
            return TileModel(t, null, tr("Storage"), front, back, Glyphs.storage)
        }
        com.winlauncher.app.data.DATA_TILE -> {
            val d = live.dataUsage
                ?: return TileModel(t, null, tr("Data Sense"), Face.Text(null, listOf(Line(tr("Data Sense"), true), Line(tr("Tap to allow usage access"), maxLines = 2))), null, Glyphs.signal)
            val limit = dataLimitMb * 1_000_000L
            val note = when {
                limit <= 0L -> tr("this month")
                d.mobile >= limit -> tr("over your limit")
                d.mobile * 10 >= limit * 9 -> tr("near your limit")
                else -> tr("of {0}", com.winlauncher.app.core.DataUsage.text(limit))
            }
            val front = Face.Text(com.winlauncher.app.core.DataUsage.text(d.mobile), listOf(Line(note, bold = limit > 0L && d.mobile * 10 >= limit * 9)))
            val back = Face.Text(null, listOf(
                Line(tr("Data Sense"), true),
                Line(tr("{0} today", com.winlauncher.app.core.DataUsage.text(d.mobileToday))),
                Line(tr("{0} on wi-fi", com.winlauncher.app.core.DataUsage.text(d.wifi))),
                Line(tr("{0} days left", d.daysLeft))
            )).takeIf { liveOn }
            return TileModel(t, null, tr("Data Sense"), front, back, Glyphs.signal)
        }
    }
    // A widget: drawn by its own app, never live
    com.winlauncher.app.data.parseWidget(t.key)?.let { id ->
        return TileModel(t, null, tr("Widget"), Face.Widget(id), null, null)
    }
    // One person: their photo fills the tile, their name at the bottom
    com.winlauncher.app.data.parseContact(t.key)?.let { person ->
        return TileModel(t, null, person.name, Face.Contact(person), null, Glyphs.people)
    }
    // An app shortcut: the app's tile look, with the shortcut's name and icon; never live
    parseShortcut(t.key)?.let { sc ->
        val owner = byKey[sc.appKey] ?: return null
        return TileModel(t, owner, sc.label, Face.Iconic(0), null, null)
    }
    val app = byKey[t.key] ?: return null
    val pkg = app.packageName
    val count = if (app.isMainUser && liveOn) counts[pkg] ?: 0 else 0
    val note = if (app.isMainUser && liveOn) latest[pkg] else null
    val playing = live.nowPlaying?.takeIf { liveOn && it.packageName == pkg }
    val isCalendar = pkg == repo.calendarPackage
    val front: Face = when {
        playing != null -> Face.Music(playing.title, playing.artist, playing.playing, playing.art)
        isCalendar && liveOn -> Face.Text(fmt("d", now), listOf(Line(fmt("EEEE", now))))
        note != null -> Face.Iconic(count, note.title.ifBlank { app.label }, note.text)
        else -> Face.Iconic(count)
    }
    val event = live.nextEvent
    val eventFace = event?.let { e ->
        val whenText = if (e.allDay) dayLabel(e.startMs, now) else "${dayLabel(e.startMs, now)}, ${fmt(timePattern, e.startMs)}"
        Face.Text(null, listOf(Line(e.title, true), Line(whenText), Line(e.location)).filter { it.text.isNotBlank() })
    }
    val back: Face? = when {
        !liveOn -> null
        isCalendar && eventFace != null -> eventFace
        playing != null -> null
        note != null -> Face.Text(null, listOf(Line(note.title.ifBlank { app.label }, true), Line(note.text, maxLines = 4)).filter { it.text.isNotBlank() })
        pkg == repo.clockPackage && alarmFace != null -> alarmFace
        isCalendar -> Face.Iconic(count)
        else -> null
    }
    // A message the app takes an answer to: the tile gets a reply button
    val reply = note?.takeIf { it.canReply && it.key.isNotEmpty() && front is Face.Iconic }
    return TileModel(t, app, app.label, front, back, null, reply = reply)
}

/** A haptic tap on Start (Win Settings > haptics > Start). */
private fun hapt(feel: com.winlauncher.app.core.Feel) = com.winlauncher.app.core.Haptics.play(feel, com.winlauncher.app.core.HapticArea.Start)

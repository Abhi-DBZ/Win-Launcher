package com.winlauncher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.winlauncher.app.core.tr

/** How far Home has turned the launcher's own pages away (0..1), read while drawing only. */
val LocalHomeExit = androidx.compose.runtime.staticCompositionLocalOf<() -> Float> { { 0f } }

/** A round button on a page's app bar. */
data class BarAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

// Turnstile timing, as on Windows Phone 8.1: each row turns on its own, the next one a moment later
private const val ROW_IN_MS = 234f
private const val STAGGER_IN_MS = 19.8f
private const val ROW_OUT_MS = 122f
private const val STAGGER_OUT_MS = 10.8f
private const val LAST_ROW = 9f
private const val PAGE_IN_MS = 414
/** How long a page takes to turn away (back, Home, or another page opening over it). */
const val PAGE_OUT_MS = 220
/** A page turning back in after the one over it closes: a little quicker than a fresh open. */
private const val BACK_IN_MS = 331
private val RowInEasing = androidx.compose.animation.core.CubicBezierEasing(0.1f, 0.9f, 0.2f, 1f)

/**
 * How a page's rows turn: in from the left edge one after another as the page opens, and away the other
 * way (top rows first) on back, on Home, or when another page opens over it.
 */
@androidx.compose.runtime.Stable
private class PageMotion(
    val swing: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    private val homeExit: () -> Float,
    private val camera: Float
) {
    /** The page is turning away (back, or covered by another page). */
    var closing by mutableStateOf(false)
    /** Turning away because another page opens over it; it turns back in when that page closes. */
    var covering by mutableStateOf(false)
    /** Back from under another page: its background stays solid while the rows turn in (no flash of Start). */
    var solid by mutableStateOf(false)

    private fun outOf(elapsed: Float, row: Float): Float =
        FastOutLinearInEasing.transform(((elapsed - row * STAGGER_OUT_MS) / ROW_OUT_MS).coerceIn(0f, 1f))

    /** Turns one row ([row] 0 = the app name, 1 = the pivot headers, then the page's rows) and shifts it by [shiftX]. */
    fun apply(g: GraphicsLayerScope, row: Float, shiftX: Float = 0f) {
        val s = swing.value
        var turn = 0f
        var alpha = 1f
        if (!closing) {
            if (s < 1f) {
                val local = ((s * PAGE_IN_MS - row * STAGGER_IN_MS) / ROW_IN_MS).coerceIn(0f, 1f)
                turn = 75f * (1f - RowInEasing.transform(local))
                alpha = local
            }
        } else {
            val e = outOf((1f - s) * PAGE_OUT_MS, row)
            turn = -75f * e
            alpha = 1f - e
        }
        val h = homeExit()
        if (h > 0f) {
            val e = outOf(h * PAGE_OUT_MS, row)
            turn = minOf(turn, -75f * e)
            alpha = minOf(alpha, 1f - e)
        }
        g.translationX = shiftX
        if (turn != 0f || alpha != 1f) {
            g.transformOrigin = TransformOrigin(0f, 0.5f)
            g.rotationY = turn
            g.cameraDistance = camera
            g.alpha = alpha
        } else {
            g.rotationY = 0f
            g.alpha = 1f
        }
    }

    /** The page's own background: quickly there as it opens, gone at the very end of leaving. */
    fun bgAlpha(): Float {
        val s = swing.value
        val h = homeExit()
        val fadeOut = { elapsed: Float -> 1f - ((elapsed - (PAGE_OUT_MS - 100f)) / 100f).coerceIn(0f, 1f) }
        var a = when {
            !closing -> if (solid) 1f else (s * PAGE_IN_MS / 110f).coerceIn(0f, 1f)
            covering -> 1f
            else -> fadeOut((1f - s) * PAGE_OUT_MS)
        }
        if (h > 0f) a = minOf(a, fadeOut(h * PAGE_OUT_MS))
        return a
    }
}

/**
 * The title of the item just tapped, flying off toward the top left as the next page opens over this
 * one (and back into place when that page closes), as Windows Phone's titles do.
 */
@androidx.compose.runtime.Stable
class TitleFly {
    var key by mutableStateOf<Any?>(null)
    var text = ""
    var style: androidx.compose.ui.text.TextStyle? = null
    var from = Offset.Zero
    var tick by mutableStateOf(0)
    val t = Animatable(0f)

    fun start(who: Any, title: String, titleStyle: androidx.compose.ui.text.TextStyle, at: Offset) {
        key = who; text = title; style = titleStyle; from = at; tick++
    }
}

/** Given by pages that other pages open over (Win Settings' list): items there fly their title when tapped. */
val LocalTitleFly = androidx.compose.runtime.compositionLocalOf<TitleFly?> { null }

/**
 * A full page in the Windows Phone style: the small upper-case app name, big light pivot
 * headers that follow the finger sideways (the current one bright, the others dimmed), and an app bar of
 * round buttons along the bottom. With one pivot it is a plain page with a big title.
 *
 * [turnstile]: the rows turn in from the left edge one after another as it opens, and turn away on back.
 * [covered]: another page is open over this one (it turns away, and back in when that page closes);
 * null for pages nothing opens over. [enterDelayMs]: wait for the page underneath to turn away first.
 */
@Composable
fun MetroPage(
    app: String,
    pivots: List<String>,
    onBack: () -> Unit,
    actions: List<BarAction> = emptyList(),
    turnstile: Boolean = false,
    startPivot: Int = 0,
    /** Pages fill the screen and lay themselves out (no scrolling, no side margin), as a calculator does. */
    fill: Boolean = false,
    /** Like [fill], for some pages only (the music player's now playing page). */
    fillPage: ((Int) -> Boolean)? = null,
    covered: Boolean? = null,
    enterDelayMs: Int = 0,
    /** false: no big section name under the title (a conversation, a "to:" page). */
    headers: Boolean = true,
    /** A picture behind the title and headers (the photos hub); it gets where the pages are, to move slower than them. */
    backdrop: (@Composable (pos: () -> Float) -> Unit)? = null,
    content: @Composable ColumnScope.(page: Int) -> Unit
) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = startPivot.coerceIn(0, (pivots.size - 1).coerceAtLeast(0))) { pivots.size }
    // One click as the page turns over to its next section: at the halfway point, while it is still moving. (Waiting
    // for it to come to rest felt late; where it is heading can change twice in one swipe and clicked twice.)
    LaunchedEffect(pager) {
        var last = pager.currentPage
        var at = 0L
        androidx.compose.runtime.snapshotFlow { pager.currentPage }.collect { now ->
            if (now == last) return@collect
            last = now
            // A finger wavering at the halfway point is still one swipe
            val t = android.os.SystemClock.uptimeMillis()
            if (t - at > 180L) com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, com.winlauncher.app.core.HapticArea.Pages, scale = 0.85f)
            at = t
        }
    }
    val density = LocalDensity.current
    val homeExit = LocalHomeExit.current
    val motion = remember { PageMotion(Animatable(if (turnstile) 0f else 1f), homeExit, 14f * density.density) }
    val swing = motion.swing
    LaunchedEffect(Unit) {
        if (turnstile) {
            if (enterDelayMs > 0) kotlinx.coroutines.delay(enterDelayMs.toLong())
            swing.animateTo(1f, tween(PAGE_IN_MS, easing = LinearEasing))
        }
    }
    val fly = remember { if (covered != null) TitleFly() else null }
    val coveredNow by androidx.compose.runtime.rememberUpdatedState(covered == true)
    // Another page opened over this one: turn away (the tapped title flies); it closed: turn back in
    LaunchedEffect(covered) {
        if (covered == null || !turnstile) return@LaunchedEffect
        if (covered) {
            motion.covering = true
            motion.closing = true
            swing.animateTo(0f, tween(PAGE_OUT_MS, easing = LinearEasing))
        } else if (motion.covering) {
            motion.solid = true
            motion.closing = false
            motion.covering = false
            swing.snapTo(0f)
            fly?.let { f -> if (f.key != null) launch { f.t.animateTo(0f, tween(274, easing = LinearOutSlowInEasing)); f.key = null } }
            swing.animateTo(1f, tween(BACK_IN_MS, easing = LinearEasing))
        }
    }
    fly?.let { f ->
        LaunchedEffect(f.tick) {
            if (f.tick == 0) return@LaunchedEffect
            f.t.snapTo(0f)
            f.t.animateTo(1f, tween(288, easing = FastOutLinearInEasing))
            // Nothing opened over the page (the item opened another app): the title comes back
            kotlinx.coroutines.delay(225)
            if (!coveredNow) { f.t.animateTo(0f, tween(216, easing = LinearOutSlowInEasing)); f.key = null }
        }
    }
    // Back turns the rows away first, then closes the page
    val close: () -> Unit = {
        if (!motion.closing) {
            motion.closing = true
            if (turnstile) scope.launch {
                swing.stop()
                swing.animateTo(0f, tween((PAGE_OUT_MS * swing.value).toInt().coerceAtLeast(1), easing = LinearEasing))
                onBack()
            } else onBack()
        } else if (motion.covering) onBack()
    }
    BackHandler(onBack = close)
    var rootAt by remember { mutableStateOf(Offset.Zero) }
    val taps = remember { OutsideTaps() }

    androidx.compose.runtime.CompositionLocalProvider(LocalOutsideTaps provides taps) {
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootAt = it.positionInWindow() }
            // Every touch on the page is seen first (and left alone), so an open drop-down can fold up
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial
                    )
                    taps.fire(rootAt + down.position)
                }
            }
    ) {
    if (backdrop != null) {
        Box(Modifier.fillMaxSize().drawBehind { drawRect(p.bg, alpha = motion.bgAlpha()) })
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = motion.bgAlpha() }) {
            backdrop { pager.currentPage + pager.currentPageOffsetFraction }
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .drawBehind { if (backdrop == null) drawRect(p.bg, alpha = motion.bgAlpha()) }
            // Taps on empty parts of the page must not reach Start underneath
            .pointerInput(Unit) { detectTapGestures { } }
            // The keyboard pushes the page up instead of covering it: the page gets shorter, and a list keeps
            // the box being typed in on screen
            .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Row(
            Modifier.graphicsLayer { motion.apply(this, 0f) }.padding(start = 6.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(40.dp).plainClick(tr("Back"), close), contentAlignment = Alignment.Center) {
                Glyph(Glyphs.back, p.fg, 20.dp)
            }
            BasicText(app.uppercase(), style = textStyle(13, FontWeight.SemiBold, p.fg).copy(letterSpacing = 1.sp))
        }
        if (headers) PivotHeaders(pivots, pager, motion) { i -> scope.launch { pager.animateScrollToPage(i) } }
        else Spacer(Modifier.height(6.dp))
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 0) { page ->
            // How far this page is from where the pager rests, in pages (+ = to the right)
            val offset = { page - (pager.currentPage + pager.currentPageOffsetFraction) }
            if (fill || fillPage?.invoke(page) == true) {
                Column(Modifier.fillMaxSize().graphicsLayer { motion.apply(this, 2f) }) {
                    content(page)
                    if (actions.isEmpty()) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            } else {
                val scroll = rememberScrollState()
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(horizontal = 20.dp)
                ) {
                    val columnScope = this
                    androidx.compose.runtime.CompositionLocalProvider(LocalTitleFly provides fly) {
                        FeatherColumn(18.dp, motion, { scroll.value }, offset) { columnScope.content(page) }
                    }
                    Spacer(Modifier.height(if (actions.isEmpty()) 24.dp else 8.dp))
                    if (actions.isEmpty()) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
        if (actions.isNotEmpty()) Box(Modifier.graphicsLayer { motion.apply(this, 3f) }) { MetroAppBar(actions) }
    }
    // The tapped title in flight, over the page
    fly?.let { f ->
        if (f.key != null) {
            val style = f.style
            if (style != null) {
                BasicText(
                    f.text,
                    style = style,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .offset { IntOffset((f.from.x - rootAt.x).roundToInt(), (f.from.y - rootAt.y).roundToInt()) }
                        .graphicsLayer {
                            val t = f.t.value
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            translationX = -28.dp.toPx() * t
                            translationY = -(f.from.y - rootAt.y) * 0.45f * t
                            scaleX = 1f + 0.35f * t
                            scaleY = 1f + 0.35f * t
                            rotationY = -35f * t
                            cameraDistance = 14f * density.density
                            alpha = 1f - t * t
                        }
                )
            }
        }
    }
    }
    }
}

/**
 * The pivot headers: the current one bright and the others after it dimmed, moving with the finger
 * as the pages are swiped, so the next header slides into the place of the current one.
 */
@Composable
private fun PivotHeaders(pivots: List<String>, pager: androidx.compose.foundation.pager.PagerState, motion: PageMotion, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    val n = pivots.size
    val gapPx = with(LocalDensity.current) { 22.dp.roundToPx() }
    val widths = remember { androidx.compose.runtime.mutableStateMapOf<Int, Int>() }
    fun pos() = pager.currentPage + pager.currentPageOffsetFraction
    fun wrap(i: Int) = if (n == 0) 0 else ((i % n) + n) % n
    val base by remember(n) { androidx.compose.runtime.derivedStateOf { floor(pos()).toInt().coerceIn(0, (n - 1).coerceAtLeast(0)) } }
    // The header before the current one waits off to the left, so a swipe back can bring it in
    val order = if (n <= 1) (0 until n).toList() else listOf(wrap(base - 1)) + (0 until n).map { wrap(base + it) }
    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { motion.apply(this, 1f) }
            .clipToBounds()
            .padding(start = 18.dp, top = 2.dp, bottom = 10.dp)
    ) {
        Row(
            Modifier
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .offset {
                    if (n <= 1) IntOffset.Zero else {
                        val b = base
                        val f = pos() - b
                        val x = -((widths[wrap(b - 1)] ?: 0) + gapPx) - f * ((widths[b] ?: 0) + gapPx)
                        IntOffset(x.roundToInt(), 0)
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            order.forEachIndexed { slot, i ->
                // Where this header stands among the pages, to dim it by its distance from the one in view
                val place = if (n <= 1) slot.toFloat() else (base - 1 + slot).toFloat()
                BasicText(
                    pivots[i],
                    style = textStyle(52, FontWeight.Light, p.fg),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .onSizeChanged { widths[i] = it.width }
                        .graphicsLayer { alpha = 1f - 0.65f * abs(place - pos()).coerceAtMost(1f) }
                        .plainClick(pivots[i]) { onPick(i) }
                )
            }
        }
    }
}

/**
 * A page's rows, one under the other: each turns in and out on its own (the lower, the later), and while
 * pages are swiped the lower rows trail a little behind, as on Windows Phone.
 */
@Composable
private fun FeatherColumn(spacing: androidx.compose.ui.unit.Dp, motion: PageMotion, scroll: () -> Int, pageOffset: () -> Float, content: @Composable () -> Unit) {
    val rowUnit = with(LocalDensity.current) { 64.dp.toPx() }
    androidx.compose.ui.layout.Layout(content) { measurables, constraints ->
        val placeables = measurables.map { it.measure(androidx.compose.ui.unit.Constraints(maxWidth = constraints.maxWidth)) }
        val gap = spacing.roundToPx()
        val height = placeables.sumOf { it.height } + gap * (placeables.size - 1).coerceAtLeast(0)
        val width = constraints.maxWidth
        layout(width, height) {
            var y = 0
            placeables.forEach { pl ->
                val top = y
                pl.placeWithLayer(0, top) {
                    val row = ((top - scroll()) / rowUnit).coerceIn(0f, LAST_ROW - 2f)
                    motion.apply(this, 2f + row, pageOffset() * width * 0.06f * row)
                }
                y += pl.height + gap
            }
        }
    }
}

/**
 * The app bar, as on Windows Phone 8.1: a slim strip of small round buttons. Their names stay hidden
 * until the "···" at the right is tapped, so the bar takes little of the page.
 */
@Composable
fun MetroAppBar(actions: List<BarAction>) {
    val p = LocalPalette.current
    val area = LocalHapticArea.current
    var named by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(if (p.dark) Color(0xFF1F1F1F) else Color(0xFFDDDDDD))) {
        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = if (named) 4.dp else 6.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                actions.forEach { a ->
                    Column(
                        Modifier.width(68.dp).plainClick(a.label) { named = false; com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, area); a.onClick() },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.size(36.dp).border(1.5.dp, p.fg, CircleShape), contentAlignment = Alignment.Center) {
                            Glyph(a.icon, p.fg, 17.dp)
                        }
                        if (named) {
                            Spacer(Modifier.height(2.dp))
                            BasicText(a.label, style = textStyle(11, color = p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(end = 6.dp).size(width = 44.dp, height = 30.dp)
                    .plainClick(if (named) tr("Hide button names") else tr("Show button names")) { named = !named },
                contentAlignment = Alignment.Center
            ) {
                BasicText("···", style = textStyle(18, FontWeight.Bold, p.fg))
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

/** A settings list item, as on Windows Phone: a large light title and a grey line under it. */
@Composable
fun MetroItem(title: String, sub: String, dot: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    // On a page others open over, the title flies off as the next page comes (see TitleFly)
    val fly = LocalTitleFly.current
    val me = remember { Any() }
    val where = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val titleStyle = textStyle(24, FontWeight.Light, p.fg)
    Column(
        Modifier.fillMaxWidth().plainClick(title) {
            val at = where[0]?.takeIf { it.isAttached }?.positionInWindow()
            if (fly != null && at != null) fly.start(me, title, titleStyle, at)
            onClick()
        }.padding(vertical = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                title, style = titleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .onGloballyPositioned { where[0] = it }
                    .graphicsLayer { alpha = if (fly != null && fly.key === me) 0f else 1f }
            )
            if (dot) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(8.dp).background(p.accent, CircleShape))
            }
        }
        BasicText(sub, style = textStyle(14, color = p.accentText), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A small label in capitals above a group. */
@Composable
fun GroupLabel(text: String) {
    val p = LocalPalette.current
    BasicText(text.uppercase(), style = textStyle(13, FontWeight.SemiBold, p.muted).copy(letterSpacing = 1.sp))
}

/** Squares in the accent colour, two to a row, each with a big value and a small label. */
@Composable
fun StatSquares(items: List<Pair<String, String>>, rounded: Boolean) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, value) ->
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(2f)
                            .background(p.accent, shapeOf(rounded))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        BasicText(value, style = textStyle(26, FontWeight.Light, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(label, style = textStyle(13, SemiLight, Color.White), modifier = Modifier.align(Alignment.BottomStart))
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private const val DOT_TRAVEL_MS = 2300f
private const val DOT_GAP_MS = 160f
private const val DOTS_CYCLE_MS = 3600f

/**
 * Loading dots in the Windows Phone way: five small accent squares rush in from the left, drift
 * slowly through the middle together, then rush out to the right, again and again. Only the
 * canvas redraws each frame; nothing around it recomposes.
 */
@Composable
fun MetroDots(modifier: Modifier = Modifier, color: Color = LocalPalette.current.accent) {
    val transition = rememberInfiniteTransition(label = "dots")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = DOTS_CYCLE_MS,
        animationSpec = infiniteRepeatable(tween(DOTS_CYCLE_MS.toInt(), easing = LinearEasing)),
        label = "dots"
    )
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val side = 4.dp.toPx()
        val gap = 10.dp.toPx()
        for (i in 0 until 5) {
            val u = (t - i * DOT_GAP_MS) / DOT_TRAVEL_MS
            if (u <= 0f || u >= 1f) continue
            // Fast at the edges, slow in the middle: a cubic blended with a little straight line
            val c = u - 0.5f
            val f = 0.5f + 2.6f * c * c * c + 0.35f * c
            // Starts just off the left edge and ends just off the right one
            val x = f * (size.width + 4 * gap) - 2 * gap
            drawRect(color, topLeft = Offset(x - side / 2, (size.height - side) / 2), size = Size(side, side))
        }
    }
}

/** Dots with a line under them, for a page that is still loading. */
@Composable
fun MetroLoading(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MetroDots()
        Hint(text)
    }
}

/** A thin bar showing [fraction] filled in the accent colour. */
@Composable
fun MetroBar(fraction: Float, height: androidx.compose.ui.unit.Dp = 8.dp, color: Color = LocalPalette.current.accent) {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().height(height).background(p.fg.copy(alpha = 0.12f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color))
    }
}

/** A plain text button with an outline, the Windows Phone way. */
/** A flat Windows Phone slider: accent fill on a grey track, a thin bar for the thumb. [steps] > 0 snaps. */
@Composable
fun MetroSlider(value: Float, steps: Int = 0, modifier: Modifier = Modifier, onChange: (Float) -> Unit) {
    val p = LocalPalette.current
    val now = androidx.compose.runtime.rememberUpdatedState(onChange)
    fun snap(f: Float): Float {
        val c = f.coerceIn(0f, 1f)
        return if (steps > 0) kotlin.math.round(c * steps) / steps else c
    }
    // Sideways drags only, so the page still scrolls up and down over the slider
    var widthPx by remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var x by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val dragState = androidx.compose.foundation.gestures.rememberDraggableState { d ->
        x += d
        now.value(snap(x / widthPx))
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1).toFloat() }
            .pointerInput(steps) {
                detectTapGestures { o -> now.value(snap(o.x / size.width)) }
            }
            .draggable(
                state = dragState,
                orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                onDragStarted = { o -> x = o.x; now.value(snap(x / widthPx)) }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        val f = value.coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(12.dp).background(if (p.dark) Color(0xFF3A3A3A) else Color(0xFFCCCCCC)))
        Box(Modifier.fillMaxWidth(f).height(12.dp).background(p.accent))
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val thumb = 10.dp
            Box(
                Modifier
                    .padding(start = (maxWidth - thumb) * f)
                    .width(thumb)
                    .height(26.dp)
                    .background(p.fg)
            )
        }
    }
}

@Composable
fun MetroButton(text: String, rounded: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val area = LocalHapticArea.current
    Box(
        modifier
            .height(46.dp)
            .border(2.dp, p.fg, shapeOf(rounded))
            .plainClick(text) { com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, area); onClick() }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(text, style = textStyle(16, color = p.fg))
    }
}

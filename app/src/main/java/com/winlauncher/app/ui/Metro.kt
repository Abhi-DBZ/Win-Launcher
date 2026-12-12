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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/** A round button on a page's app bar. */
data class BarAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * A full page in the Windows Phone style: the small upper-case app name, big light pivot
 * headers that swipe sideways (the current one bright, the next ones dimmed), and an app bar of
 * round buttons along the bottom. With one pivot it is a plain page with a big title.
 *
 * [turnstile]: the page swings in from the left edge as it opens, and swings away again on back.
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
    content: @Composable ColumnScope.(page: Int) -> Unit
) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = startPivot.coerceIn(0, (pivots.size - 1).coerceAtLeast(0))) { pivots.size }
    val swing = remember { Animatable(if (turnstile) 0f else 1f) }
    LaunchedEffect(Unit) { if (turnstile) swing.animateTo(1f, tween(300, easing = LinearOutSlowInEasing)) }
    var closing by remember { mutableStateOf(false) }
    // Back swings the page away first, then closes it
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            if (turnstile) scope.launch {
                swing.stop()
                swing.animateTo(0f, tween(200, easing = FastOutLinearInEasing))
                onBack()
            } else onBack()
        }
    }
    BackHandler(onBack = close)
    val density = LocalDensity.current

    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val t = swing.value
                if (t < 1f) {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    // In: from the left edge, turned away. Out: turning away the other way, like a page flipping off
                    rotationY = if (closing) -70f * (1f - t) else 70f * (1f - t)
                    cameraDistance = 14f * density.density
                    alpha = t
                }
            }
            .background(p.bg)
            // Taps on empty parts of the page must not reach Start underneath
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Row(Modifier.padding(start = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).plainClick("Back", close), contentAlignment = Alignment.Center) {
                Glyph(Glyphs.back, p.fg, 20.dp)
            }
            BasicText(app.uppercase(), style = textStyle(13, FontWeight.SemiBold, p.fg).copy(letterSpacing = 1.sp))
        }
        // Pivot headers: the current one first and bright, the rest following it, dimmed
        val current = pager.currentPage
        Row(
            Modifier
                .fillMaxWidth()
                .clipToBounds()
                .horizontalScroll(rememberScrollState(), enabled = false)
                .padding(start = 18.dp, top = 2.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            val order = if (pivots.isEmpty()) emptyList() else (pivots.indices.map { (current + it) % pivots.size })
            order.forEach { i ->
                BasicText(
                    pivots[i],
                    style = textStyle(52, FontWeight.Light, if (i == current) p.fg else p.fg.copy(alpha = 0.35f)),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.plainClick(pivots[i]) { scope.launch { pager.animateScrollToPage(i) } }
                )
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 0) { page ->
            if (fill || fillPage?.invoke(page) == true) {
                Column(Modifier.fillMaxSize()) {
                    content(page)
                    if (actions.isEmpty()) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    content(page)
                    Spacer(Modifier.height(if (actions.isEmpty()) 24.dp else 8.dp))
                    if (actions.isEmpty()) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
        if (actions.isNotEmpty()) MetroAppBar(actions)
    }
}

/**
 * The app bar, as on Windows Phone 8.1: a slim strip of small round buttons. Their names stay hidden
 * until the "···" at the right is tapped, so the bar takes little of the page.
 */
@Composable
fun MetroAppBar(actions: List<BarAction>) {
    val p = LocalPalette.current
    var named by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(if (p.dark) Color(0xFF1F1F1F) else Color(0xFFDDDDDD))) {
        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = if (named) 4.dp else 6.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                actions.forEach { a ->
                    Column(
                        Modifier.width(68.dp).plainClick(a.label) { named = false; a.onClick() },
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
                    .plainClick(if (named) "Hide button names" else "Show button names") { named = !named },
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
    Column(Modifier.fillMaxWidth().plainClick(title, onClick).padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(title, style = textStyle(24, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    Box(
        modifier
            .height(46.dp)
            .border(2.dp, p.fg, shapeOf(rounded))
            .plainClick(text, onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(text, style = textStyle(16, color = p.fg))
    }
}

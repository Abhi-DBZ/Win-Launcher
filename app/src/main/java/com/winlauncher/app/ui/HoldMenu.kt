package com.winlauncher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One option of the bottom sheet: an icon in a thin ring, its name and a grey line saying what it does.
 * [line] draws a thin line above it.
 */
class MenuEntry(
    val icon: ImageVector,
    val label: String,
    val sub: String? = null,
    val line: Boolean = false,
    val action: () -> Unit
)

/** The grey of the long-press menus: no accent colour, a step away from the page behind. */
internal val Palette.menu: Color get() = if (dark) Color(0xFF242424) else Color(0xFFE6E6E6)

private val MenuEase = CubicBezierEasing(0.15f, 0.75f, 0.25f, 1f)

internal fun menuEnter(animate: Boolean): EnterTransition =
    if (animate) expandVertically(tween(260, easing = MenuEase), expandFrom = Alignment.Top) + fadeIn(tween(140)) else EnterTransition.None

internal fun menuExit(animate: Boolean): ExitTransition =
    if (animate) shrinkVertically(tween(170, easing = FastOutLinearInEasing), shrinkTowards = Alignment.Top) + fadeOut(tween(130)) else ExitTransition.None

/** Options arrive one after another, each sliding in from the right a little after the one before. */
@Composable
private fun Modifier.menuArrive(index: Int, animate: Boolean): Modifier {
    if (!animate) return this
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(40L + index * 32L)
        t.animateTo(1f, tween(240, easing = MenuEase))
    }
    return graphicsLayer {
        alpha = t.value
        translationX = (1f - t.value) * 36.dp.toPx()
    }
}

/** An icon in a thin ring, the same as the buttons at the bottom of the launcher's pages. */
@Composable
private fun RingIcon(icon: ImageVector, size: Dp) {
    val p = LocalPalette.current
    Box(Modifier.size(size).border(1.5.dp, p.fg, CircleShape), contentAlignment = Alignment.Center) {
        Glyph(icon, p.fg, size * 0.5f)
    }
}

/**
 * A menu that slides up from the bottom of the screen over a dimmed page. [title] is a small grey label, so it is
 * not taken for an option. A tap outside or Back puts it away; a choice runs once it has slid off.
 */
@Composable
internal fun BottomMenu(title: String, items: List<MenuEntry>, animate: Boolean, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(if (animate) 0f else 1f) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (animate) shown.animateTo(1f, tween(320, easing = MenuEase)) }
    fun leave(then: () -> Unit) {
        if (leaving) return
        leaving = true
        if (!animate) { then(); return }
        scope.launch {
            shown.animateTo(0f, tween(170, easing = FastOutLinearInEasing))
            then()
        }
    }
    BackHandler { leave(onDismiss) }
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.55f * shown.value) }
            .pointerInput(Unit) { detectTapGestures { leave(onDismiss) } }
    ) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer { translationY = size.height * (1f - shown.value) }
                .background(p.menu)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp)
        ) {
            BasicText(
                title,
                style = textStyle(13, FontWeight.SemiBold, p.muted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.menuArrive(0, animate)
            )
            Spacer(Modifier.height(8.dp))
            items.forEachIndexed { i, e ->
                if (e.line) Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(p.fg.copy(alpha = 0.18f)))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .menuArrive(i + 1, animate)
                        .plainClick(e.label) { leave(e.action) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RingIcon(e.icon, 42.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        BasicText(e.label, style = textStyle(18, color = p.fg), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (e.sub != null) BasicText(e.sub, style = textStyle(14, color = p.muted), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/**
 * Everything around a held row sinks back while its menu is open, as on Windows Phone: it fades and shrinks a
 * little, so the held row and its options stand out.
 */
@Composable
internal fun Modifier.heldBack(back: Boolean, animate: Boolean): Modifier {
    val k by animateFloatAsState(if (back) 1f else 0f, tween(if (animate) 240 else 0, easing = MenuEase), label = "heldBack")
    return graphicsLayer {
        if (k <= 0f) return@graphicsLayer
        alpha = 1f - 0.65f * k
        scaleX = 1f - 0.05f * k
        scaleY = 1f - 0.05f * k
    }
}

/** The grey box that unfolds under a held row with its options. */
@Composable
internal fun HoldBox(rounded: Boolean, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 10.dp)
            .background(LocalPalette.current.menu, shapeOf(rounded))
            .padding(horizontal = 18.dp, vertical = 6.dp)
    ) { content() }
}

/** One option under a held row: plain text, arriving a little after the one above it ([index]). */
@Composable
internal fun OptionLine(text: String, index: Int, animate: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    BasicText(
        text,
        style = textStyle(17, color = p.fg),
        modifier = Modifier.fillMaxWidth().menuArrive(index, animate).plainClick(onClick = onClick).padding(vertical = 10.dp)
    )
}

/** Something that folds open inside a held row's menu, with the menu's own motion. */
@Composable
internal fun MenuFold(open: Boolean, animate: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(open, enter = menuEnter(animate), exit = menuExit(animate)) { content() }
}

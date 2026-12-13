package com.winlauncher.app.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * The ends of a list: pulling on past the top or bottom drags the page along (harder the further it
 * goes), and on letting go it springs back with a small bounce. A fling that runs into the end
 * carries on a little and bounces back too. Placed outside the list's own scrolling, it takes what
 * the list cannot use, so the phone's stretch never shows.
 */
@Stable
class EdgeBounce(private val scope: CoroutineScope, private val maxPx: Float) : NestedScrollConnection {
    /** How far the page is pulled: + down (at the top), - up (at the bottom). */
    var offset by mutableFloatStateOf(0f)
        private set
    private var job: Job? = null

    private fun settle(velocity: Float) {
        job?.cancel()
        job = scope.launch {
            animate(offset, 0f, velocity, spring(dampingRatio = 0.55f, stiffness = 380f)) { v, _ -> offset = v.coerceIn(-maxPx, maxPx) }
        }
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (offset == 0f || available.y == 0f || source != NestedScrollSource.UserInput) return Offset.Zero
        job?.cancel()
        // Pulling further: the list is at its end, so it is handled after the list (below)
        if (sign(available.y) == sign(offset)) return Offset.Zero
        // Going back: the pull is undone first, then the list scrolls
        val next = if (abs(available.y) >= abs(offset)) 0f else offset + available.y
        val used = next - offset
        offset = next
        return Offset(0f, used)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || abs(available.y) < 0.5f) return Offset.Zero
        job?.cancel()
        val give = (1f - abs(offset) / maxPx).coerceIn(0f, 1f)
        offset = (offset + available.y * 0.5f * give).coerceIn(-maxPx, maxPx)
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (offset == 0f) return Velocity.Zero
        // Let go while pulled: back it springs, and the list itself does not fling
        settle((available.y * 0.3f).coerceIn(-2500f, 2500f))
        return available
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (abs(available.y) < 60f) return Velocity.Zero
        // A fling that ran into the end: the page runs on a little, then bounces back
        settle((available.y * 0.35f).coerceIn(-2500f, 2500f))
        return available
    }
}

@Composable
fun rememberEdgeBounce(): EdgeBounce {
    val scope = rememberCoroutineScope()
    val max = with(LocalDensity.current) { 140.dp.toPx() }
    return remember(scope, max) { EdgeBounce(scope, max) }
}

/** Catches the list's leftover scrolling and moves the page by the pull. Put it before the list's own scrolling. */
fun Modifier.edgeBounce(bounce: EdgeBounce, on: Boolean = true): Modifier =
    if (!on) this else this.nestedScroll(bounce).graphicsLayer { translationY = bounce.offset }

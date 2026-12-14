package com.winlauncher.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** How strongly the picture shows through: kept low so the pages stay dark and the text easy to read. */
private const val BACKDROP_ALPHA = 0.45f
/** One way of the slow zoom behind the music player. */
private const val DRIFT_MS = 22000

/**
 * A picture dimmed behind a launcher page's title and headers (photos, games, people, a contact card,
 * music). It is wider than the screen and moves slower than the pages when they are swiped, and it fades
 * towards the page background further down (75% of it at most, so the picture still shows under the lists).
 *
 * [soft] blurs it (Android 12 and later), for small pictures such as an app icon that would look blocky
 * blown up. [drift] zooms it slowly in and out while true (music playing); it stops where it is when false.
 * [bright] is the photos hub's lighter look (the photo is the point there); the other pages stay darker.
 */
@Composable
internal fun PageBackdrop(
    image: ImageBitmap?,
    animate: Boolean,
    pos: () -> Float,
    soft: Boolean = false,
    drift: Boolean = false,
    bright: Boolean = false
) {
    val p = LocalPalette.current
    val zoom = remember { Animatable(0f) }
    LaunchedEffect(drift && animate) {
        if (!(drift && animate)) return@LaunchedEffect
        var up = zoom.value < 1f
        while (true) {
            val target = if (up) 1f else 0f
            zoom.animateTo(target, tween((abs(target - zoom.value) * DRIFT_MS).toInt().coerceAtLeast(16), easing = LinearEasing))
            up = !up
        }
    }
    val shift = with(LocalDensity.current) { 70.dp.toPx() }
    val sway = with(LocalDensity.current) { 14.dp.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val extra = 160.dp
        val extraPx = with(LocalDensity.current) { extra.toPx() }
        val width = maxWidth + extra
        // A new picture (the next song, another contact) cross-fades in; the first one fades in from nothing
        Crossfade(targetState = image, animationSpec = tween(if (animate) 700 else 0), label = "backdrop") { img ->
            if (img != null) {
                Image(
                    img, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .requiredWidth(width)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val z = zoom.value
                            translationX = extraPx / 2f - pos() * shift + z * sway
                            scaleX = 1f + 0.08f * z
                            scaleY = scaleX
                            alpha = when {
                                bright -> 0.38f
                                soft -> BACKDROP_ALPHA + 0.08f
                                else -> BACKDROP_ALPHA
                            }
                        }
                        .then(if (soft) Modifier.blur(24.dp, BlurredEdgeTreatment.Rectangle) else Modifier)
                )
            }
        }
        val fade = if (bright) Brush.verticalGradient(0f to p.bg.copy(alpha = 0.15f), 0.5f to p.bg)
        // Never fully covered: at most 75% of the page colour over the picture, so it still shows under the lists
        else Brush.verticalGradient(0f to p.bg.copy(alpha = 0.25f), 0.55f to p.bg.copy(alpha = 0.75f))
        Box(Modifier.fillMaxSize().background(fade))
    }
}

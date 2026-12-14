package com.winlauncher.app.ui

import android.content.Intent
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.winlauncher.app.core.MediaItem
import kotlinx.coroutines.delay

/**
 * The photos hub's own video player: the video full screen on black, playing at once. A tap shows or hides
 * the controls (play/pause in the middle, a bar to drag along the video, the time); back closes it. It
 * pauses when the launcher leaves the screen and lets the video go when closed.
 */
@Composable
fun VideoPlayer(item: MediaItem, actions: LauncherActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    var view by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(true) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var duration by remember { mutableIntStateOf(item.durationMs.toInt().coerceAtLeast(0)) }
    var position by remember { mutableIntStateOf(0) }
    // While the finger drags the bar: where it is, 0..1 (null when not dragging)
    var dragAt by remember { mutableStateOf<Float?>(null) }
    var controls by remember { mutableStateOf(true) }
    var touch by remember { mutableIntStateOf(0) }
    val fade = remember { Animatable(1f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    BackHandler { onClose() }
    // Pauses when the launcher leaves the screen (home, another app, screen off)
    DisposableEffect(lifecycle) {
        val watch = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) { view?.pause(); playing = false }
        }
        lifecycle.addObserver(watch)
        onDispose { lifecycle.removeObserver(watch) }
    }
    DisposableEffect(Unit) { onDispose { view?.stopPlayback() } }
    // Where the video is, while it plays and the bar shows
    LaunchedEffect(view, playing, controls, ready) {
        val v = view ?: return@LaunchedEffect
        while (ready && controls) {
            if (dragAt == null) position = runCatching { v.currentPosition }.getOrDefault(position)
            delay(250)
        }
    }
    // The controls hide by themselves a few seconds after the last touch while it plays
    LaunchedEffect(controls, playing, touch) {
        if (controls && playing) { delay(3000); controls = false }
    }
    LaunchedEffect(controls) { fade.animateTo(if (controls) 1f else 0f, tween(200)) }

    fun toggle() {
        val v = view ?: return
        if (v.isPlaying) { v.pause(); playing = false } else { v.start(); playing = true }
        touch++
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) { detectTapGestures(onTap = { controls = !controls; touch++ }, onDoubleTap = { toggle() }) }
    ) {
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    val v = VideoView(ctx)
                    v.setOnPreparedListener { mp ->
                        duration = mp.duration.coerceAtLeast(0)
                        ready = true
                        mp.start()
                    }
                    v.setOnCompletionListener { playing = false; controls = true; position = duration }
                    v.setOnErrorListener { _, _, _ -> failed = true; true }
                    v.setVideoURI(item.uri)
                    addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
                    view = v
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (failed) {
            Column(Modifier.align(Alignment.Center).padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText("This video can't be played here.", style = textStyle(18, color = Color.White))
                Spacer(Modifier.height(16.dp))
                CompositionLocalProvider(LocalPalette provides p.copy(bg = Color.Black, fg = Color.White, dark = true)) {
                    MetroButton("open in another app", false) { openElsewhere(actions, item); onClose() }
                }
            }
        } else {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
                // Play / pause in the middle
                Box(
                    Modifier.align(Alignment.Center).size(76.dp).background(Color.Black.copy(alpha = 0.4f), CircleShape)
                        .plainClick(if (playing) "Pause" else "Play") { if (controls) toggle() else { controls = true; touch++ } },
                    contentAlignment = Alignment.Center
                ) { Glyph(if (playing) Glyphs.pauseSolid else Glyphs.playSolid, Color.White, 34.dp) }

                // Back at the top left
                Column(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                    Row(Modifier.padding(start = 8.dp, top = 6.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).plainClick("Close") { onClose() }, contentAlignment = Alignment.Center) {
                            Glyph(Glyphs.back, Color.White, 24.dp)
                        }
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.size(44.dp).plainClick("Open in another app") { openElsewhere(actions, item); onClose() }, contentAlignment = Alignment.Center) {
                            Glyph(Glyphs.open, Color.White, 22.dp)
                        }
                    }
                }

                // The bar and the time at the bottom
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.35f))) {
                    val shownAt = dragAt ?: if (duration > 0) position.toFloat() / duration else 0f
                    SeekBar(
                        at = shownAt.coerceIn(0f, 1f),
                        accent = p.accent,
                        onDrag = { f -> dragAt = f; touch++ },
                        onDone = { f ->
                            val ms = (f * duration).toInt()
                            view?.seekTo(ms)
                            position = ms
                            dragAt = null
                            touch++
                        }
                    )
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        BasicText(clockText(((dragAt ?: -1f).takeIf { it >= 0f }?.let { it * duration }?.toLong()) ?: position.toLong()), style = textStyle(13, color = Color.White))
                        Spacer(Modifier.weight(1f))
                        BasicText(clockText(duration.toLong()), style = textStyle(13, color = Color(0xFFCCCCCC)))
                    }
                    Spacer(Modifier.height(10.dp))
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }
}

/** A thin bar to tap or drag along the video: the played part in the accent colour, a dot where it is. */
@Composable
private fun SeekBar(at: Float, accent: Color, onDrag: (Float) -> Unit, onDone: (Float) -> Unit) {
    var width by remember { mutableFloatStateOf(1f) }
    var last by remember { mutableFloatStateOf(at) }
    val density = LocalDensity.current
    fun fraction(x: Float) = (x / width).coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .padding(horizontal = 20.dp)
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) { detectTapGestures { o -> onDone(fraction(o.x)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> last = fraction(o.x); onDrag(last) },
                    onHorizontalDrag = { c, _ -> last = fraction(c.position.x); onDrag(last); c.consume() },
                    onDragEnd = { onDone(last) },
                    onDragCancel = { onDone(last) }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.3f)))
        Box(Modifier.fillMaxWidth(at).height(3.dp).background(accent))
        val dot = with(density) { (at * width).toDp() } - 7.dp
        Box(Modifier.offset(x = dot).size(14.dp).background(Color.White, CircleShape))
    }
}

private fun openElsewhere(actions: LauncherActions, item: MediaItem) {
    actions.startIntent(Intent(Intent.ACTION_VIEW).setDataAndType(item.uri, item.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

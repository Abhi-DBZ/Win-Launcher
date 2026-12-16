package com.winlauncher.app.ui

import android.content.Intent
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import com.winlauncher.app.core.tr

/**
 * The photos hub's own video player, as on Windows Phone 8.1: the video full screen on black, the title at the
 * top, and at the bottom the time played and left over a thin accent bar, with round buttons (back 10 s,
 * play/pause, forward 10 s, another app). It opens on the very frame the viewer was showing ([poster]) and
 * swaps to the video once its first frame is drawn, so there is no black flash. A tap shows or hides the
 * controls, a double tap pauses, back closes. It pauses when the launcher leaves the screen.
 */
@Composable
fun VideoPlayer(item: MediaItem, poster: ImageBitmap?, actions: LauncherActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    val dark = p.copy(bg = Color.Black, fg = Color.White, muted = Color(0xFFA6A6A6), dark = true)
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
    val fade = remember { Animatable(0f) }
    // The still frame over the video until the video draws its first frame
    val cover = remember { Animatable(1f) }
    var drawn by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    BackHandler { onClose() }
    DisposableEffect(lifecycle) {
        val watch = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) { view?.pause(); playing = false; controls = true }
        }
        lifecycle.addObserver(watch)
        onDispose { lifecycle.removeObserver(watch) }
    }
    DisposableEffect(Unit) { onDispose { view?.stopPlayback() } }
    LaunchedEffect(drawn) { if (drawn) cover.animateTo(0f, tween(160)) }
    LaunchedEffect(view, playing, controls, ready) {
        val v = view ?: return@LaunchedEffect
        while (ready && controls) {
            if (dragAt == null) position = runCatching { v.currentPosition }.getOrDefault(position)
            delay(250)
        }
    }
    LaunchedEffect(controls, playing, touch) {
        if (controls && playing) { delay(3000); controls = false }
    }
    LaunchedEffect(controls) { fade.animateTo(if (controls) 1f else 0f, tween(220)) }

    fun toggle() {
        val v = view ?: return
        if (v.isPlaying) { v.pause(); playing = false } else { v.start(); playing = true }
        controls = true
        touch++
    }
    fun skip(ms: Int) {
        val v = view ?: return
        if (!ready) return
        val to = (runCatching { v.currentPosition }.getOrDefault(position) + ms).coerceIn(0, duration.coerceAtLeast(0))
        v.seekTo(to)
        position = to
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
                    setBackgroundColor(android.graphics.Color.BLACK)
                    val v = VideoView(ctx)
                    v.setOnPreparedListener { mp ->
                        duration = mp.duration.coerceAtLeast(0)
                        ready = true
                        mp.setOnInfoListener { _, what, _ ->
                            if (what == android.media.MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) drawn = true
                            false
                        }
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
        // The frame the viewer showed, exactly where it was, until the video takes over
        if (poster != null && cover.value > 0f) {
            Image(
                poster, contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().background(Color.Black).graphicsLayer { alpha = cover.value }
            )
        }

        CompositionLocalProvider(LocalPalette provides dark) {
            if (failed) {
                Column(Modifier.align(Alignment.Center).padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    BasicText(tr("This video can't be played here."), style = textStyle(20, FontWeight.Light, Color.White))
                    Spacer(Modifier.height(16.dp))
                    MetroButton(tr("open in another app"), false) { openElsewhere(actions, item); onClose() }
                }
            } else if (fade.value > 0f) {
                // (Hidden controls are not there at all, so a tap on their place only brings them back)
                // The title at the top, as on the launcher's pages
                Column(Modifier.fillMaxWidth().graphicsLayer { alpha = fade.value }) {
                    Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                    Row(Modifier.padding(start = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).plainClick(tr("Back")) { if (controls) onClose() else { controls = true; touch++ } }, contentAlignment = Alignment.Center) {
                            Glyph(Glyphs.back, Color.White, 20.dp)
                        }
                        BasicText(
                            item.album.ifBlank { tr("video") }.uppercase(),
                            style = textStyle(13, FontWeight.SemiBold, Color.White).copy(letterSpacing = 1.sp)
                        )
                    }
                }
                // The time, the bar and the round buttons at the bottom
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer {
                        alpha = fade.value
                        translationY = (1f - fade.value) * 24.dp.toPx()
                    }
                ) {
                    val shownAt = (dragAt ?: if (duration > 0) position.toFloat() / duration else 0f).coerceIn(0f, 1f)
                    val nowMs = (shownAt * duration).toLong()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        BasicText(clockText(nowMs), style = textStyle(15, FontWeight.Light, Color.White))
                        Spacer(Modifier.weight(1f))
                        BasicText("-" + clockText((duration - nowMs).coerceAtLeast(0)), style = textStyle(15, FontWeight.Light, Color(0xFFCCCCCC)))
                    }
                    SeekBar(
                        at = shownAt,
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
                    MetroAppBar(listOf(
                        BarAction(Glyphs.prev, tr("back 10 s")) { skip(-10_000) },
                        BarAction(if (playing) Glyphs.pause else Glyphs.play, if (playing) tr("pause") else tr("play")) { toggle() },
                        BarAction(Glyphs.next, tr("forward 10 s")) { skip(10_000) },
                        BarAction(Glyphs.open, tr("open in")) { openElsewhere(actions, item); onClose() }
                    ))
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
    // Which tenth of the video the finger is over, for a tick each time it moves to another
    var tenth by remember { mutableIntStateOf(-1) }
    fun feel(f: Float) {
        val t = (f * 10f).toInt().coerceIn(0, 10)
        if (tenth >= 0 && t != tenth) com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Tick, com.winlauncher.app.core.HapticArea.Photos)
        tenth = t
    }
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
                    onDragStart = { o -> last = fraction(o.x); tenth = -1; feel(last); onDrag(last) },
                    onHorizontalDrag = { c, _ -> last = fraction(c.position.x); feel(last); onDrag(last); c.consume() },
                    onDragEnd = { tenth = -1; onDone(last) },
                    onDragCancel = { tenth = -1; onDone(last) }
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

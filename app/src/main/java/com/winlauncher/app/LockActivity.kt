package com.winlauncher.app

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.LockScreen
import com.winlauncher.app.core.tr
import com.winlauncher.app.data.Prefs
import com.winlauncher.app.service.NotificationHub
import com.winlauncher.app.ui.Glyph
import com.winlauncher.app.ui.Glyphs
import com.winlauncher.app.ui.textStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * The Windows Phone 8.1 lock screen, shown in front of the phone's own (see [LockScreen]). The whole screen is a
 * curtain: it follows the finger up, flies away past a third of the screen (or on a quick flick) and drops back
 * with a small bounce otherwise; a tap makes it jump a little. Once it is gone the phone's own fingerprint, face
 * or PIN takes over. A fingerprint or face unlock while it shows lifts it away by itself.
 */
class LockActivity : ComponentActivity() {
    private lateinit var live: LiveInfo
    private val curtain = Animatable(0f)
    /** Bumped to make the curtain fly away (an unlock happened behind it) or come back down (a new lock). */
    private var liftSignal by mutableIntStateOf(0)
    private var resetSignal by mutableIntStateOf(0)
    private var dropSignal by mutableIntStateOf(0)
    /** The phone's own lock was on when this screen came up: only then does an unlock behind it lift it away. */
    private var keyguardShown = false

    private val presentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Unlocked behind the curtain (fingerprint, face, smart lock): it lifts away
            if (intent.action == Intent.ACTION_USER_PRESENT && keyguardShown) liftSignal++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLock()
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        live = LiveInfo(applicationContext)
        // Back does nothing here, as on a lock screen
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() {} })
        androidx.core.content.ContextCompat.registerReceiver(this, presentReceiver, IntentFilter(Intent.ACTION_USER_PRESENT), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        val prefs = Prefs(this)
        val picture = loadPicture(prefs)
        setContent {
            LockContent(
                live = live, picture = picture, accent = Color(prefs.accent),
                showMusic = prefs.lockMusic, showEvent = prefs.lockEvent, showCounts = prefs.lockCounts,
                curtain = curtain, liftSignal = liftSignal, resetSignal = resetSignal, dropSignal = dropSignal,
                onGone = ::afterLift
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The screen went off again: the curtain is down, ready
        resetSignal++
    }

    override fun onStart() {
        super.onStart()
        live.start()
    }

    override fun onResume() {
        super.onResume()
        keyguardShown = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
    }

    override fun onStop() {
        live.stop()
        super.onStop()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(presentReceiver) }
        super.onDestroy()
    }

    /** The curtain is up: the phone's own lock takes over, or, if already unlocked, the lock screen just goes. */
    private fun afterLift() {
        val km = getSystemService(KeyguardManager::class.java)
        if (km == null || !km.isKeyguardLocked) { done(); return }
        km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { done() }
            // Backed out of the PIN: the curtain comes back down
            override fun onDismissCancelled() { dropSignal++ }
            override fun onDismissError() { dropSignal++ }
        })
    }

    private fun done() {
        LockScreen.markUnlocked()
        finish()
        noTransition()
    }

    @Suppress("DEPRECATION")
    private fun showOverLock() {
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true)
        else window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
    }

    @Suppress("DEPRECATION")
    private fun noTransition() = overridePendingTransition(0, 0)

    /** The Start photo, a photo picked for the lock screen, or none (accent colour), sized to the screen. */
    private fun loadPicture(prefs: Prefs): ImageBitmap? {
        val file = when (prefs.lockPicture) {
            "own" -> LockScreen.ownPhoto(this).takeIf { it.exists() } ?: File(filesDir, "start_photo.jpg")
            "accent" -> return null
            else -> File(filesDir, "start_photo.jpg")
        }
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val target = maxOf(resources.displayMetrics.heightPixels, 1)
            var sample = 1
            while (bounds.outHeight / (sample * 2) >= target) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 })?.asImageBitmap()
        }.getOrNull()
    }
}

private val FlyEase = CubicBezierEasing(0.3f, 0.6f, 0.4f, 1f)
private val FallEase = CubicBezierEasing(0.5f, 0f, 0.75f, 0f)
private val SettleEase = CubicBezierEasing(0.25f, 0.6f, 0.5f, 1f)
private val JumpEase = CubicBezierEasing(0.2f, 0.8f, 0.3f, 1f)
private val DropEase = CubicBezierEasing(0.6f, 0f, 0.8f, 0.3f)
private val LandEase = CubicBezierEasing(0.2f, 0.7f, 0.4f, 1f)
private val HopEase = CubicBezierEasing(0.5f, 0f, 0.8f, 0.4f)

@Composable
private fun LockContent(
    live: LiveInfo,
    picture: ImageBitmap?,
    accent: Color,
    showMusic: Boolean,
    showEvent: Boolean,
    showCounts: Boolean,
    curtain: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    liftSignal: Int,
    resetSignal: Int,
    dropSignal: Int,
    onGone: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = constraints.maxHeight.toFloat()
        val bounce = with(density) { 14.dp.toPx() }
        var gone by remember { mutableStateOf(false) }

        fun flyAway(velocity: Float = 0f) {
            if (gone) return
            gone = true
            scope.launch {
                curtain.animateTo(-h, tween(260, easing = FlyEase), initialVelocity = velocity.coerceAtMost(0f))
                onGone()
            }
        }
        fun dropBack() {
            scope.launch {
                val from = curtain.value
                val up = minOf(-bounce, from * 0.12f)
                curtain.animateTo(0f, keyframes {
                    durationMillis = 520
                    from at 0 using FallEase
                    0f at 322 using SettleEase
                    up at 416 using FallEase
                })
            }
        }
        fun tapBounce() {
            scope.launch {
                curtain.snapTo(0f)
                curtain.animateTo(0f, keyframes {
                    durationMillis = 620
                    0f at 0 using JumpEase
                    -h * 0.14f at 205 using DropEase
                    0f at 446 using LandEase
                    -bounce * 0.7f at 533 using HopEase
                })
            }
        }

        LaunchedEffect(liftSignal) { if (liftSignal > 0) flyAway() }
        // A new lock (the screen went off again): the curtain is simply down
        LaunchedEffect(resetSignal) {
            if (resetSignal == 0) return@LaunchedEffect
            gone = false
            curtain.snapTo(0f)
        }
        // Backed out of the phone's PIN: the curtain falls back with its bounce
        LaunchedEffect(dropSignal) {
            if (dropSignal == 0) return@LaunchedEffect
            gone = false
            curtain.snapTo(-h)
            dropBack()
        }

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = curtain.value }
                .background(Color.Black)
                .semantics { contentDescription = tr("Lock screen. Swipe up to unlock.") }
                .pointerInput(h) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (gone) return@awaitEachGesture
                        scope.launch { curtain.stop() }
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var travelled = 0f
                        var dragging = false
                        var tapTaken = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!change.pressed) { tapTaken = change.isConsumed; break }
                            val dy = change.positionChange().y
                            travelled += dy
                            if (!dragging && abs(travelled) > slop) dragging = true
                            if (dragging) {
                                change.consume()
                                val next = (curtain.value + dy).coerceIn(-h, 0f)
                                scope.launch { curtain.snapTo(next) }
                            }
                        }
                        val speed = tracker.calculateVelocity().y
                        when {
                            !dragging -> if (!tapTaken) tapBounce()
                            -curtain.value > h / 3f || speed < -1500f -> flyAway(speed)
                            else -> dropBack()
                        }
                    }
                }
        ) {
            if (picture != null) {
                Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.fillMaxSize().background(accent))
            }
            // Darker at the bottom, where the time and date sit
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 0.8f to Color(0x88000000), 1f to Color(0xAA000000))))
            LockFace(live, showMusic, showEvent, showCounts)
        }
    }
}

@Composable
private fun LockFace(live: LiveInfo, showMusic: Boolean, showEvent: Boolean, showCounts: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000L - now % 60_000L + 50L)
        }
    }
    val locale = Locale.getDefault()
    val time = SimpleDateFormat(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", locale).format(Date(now))
    val weekday = SimpleDateFormat("EEEE", locale).format(Date(now))
    val day = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "MMMMd"), locale).format(Date(now))

    Box(Modifier.fillMaxSize()) {
        // The song playing slides down from the top
        val song = live.nowPlaying
        AnimatedVisibility(
            visible = showMusic && song != null,
            enter = slideInVertically(tween(320)) { -it },
            exit = slideOutVertically(tween(220)) { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            if (song != null) MusicStrip(live, song.title, song.artist, song.art, song.playing)
        }

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 22.dp, end = 22.dp, bottom = 46.dp)
        ) {
            BasicText(time, style = textStyle(92, FontWeight.ExtraLight, Color.White))
            BasicText(weekday, style = textStyle(21, FontWeight.Light, Color.White))
            BasicText(day, style = textStyle(21, FontWeight.Light, Color.White))
            val event = live.nextEvent
            if (showEvent && event != null && event.startMs - now < 24 * 3600_000L && (event.endMs > now || event.allDay)) {
                Spacer(Modifier.height(14.dp))
                BasicText(event.title, style = textStyle(15, FontWeight.SemiBold, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(eventWhen(context, event.startMs, event.endMs, event.allDay, event.location, now), style = textStyle(15, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (showCounts) Counts()
        }
    }
}

/** "12:00 - 14:00, Boathouse", with "tomorrow" in front when it is not today. */
private fun eventWhen(context: Context, start: Long, end: Long, allDay: Boolean, location: String, now: Long): String {
    val fmt = SimpleDateFormat(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm a", Locale.getDefault())
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val on = Calendar.getInstance().apply { timeInMillis = start }
    val sameDay = today.get(Calendar.YEAR) == on.get(Calendar.YEAR) && today.get(Calendar.DAY_OF_YEAR) == on.get(Calendar.DAY_OF_YEAR)
    val whenText = if (allDay) tr("all day") else if (end > start) "${fmt.format(Date(start))} - ${fmt.format(Date(end))}" else fmt.format(Date(start))
    val text = if (sameDay || start <= now) whenText else tr("tomorrow") + " " + whenText
    return if (location.isBlank()) text else "$text, $location"
}

/** Quick status, as on Windows Phone: the apps with unread notifications, each with its count. */
@Composable
private fun Counts() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val counts by NotificationHub.counts.collectAsState()
    val top = counts.filter { it.value > 0 && it.key != context.packageName }.entries.sortedByDescending { it.value }.take(5)
    if (top.isEmpty()) return
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
        top.forEach { (pkg, n) ->
            val icon = remember(pkg) {
                runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(64, 64).asImageBitmap() }.getOrNull()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Image(icon, null, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                BasicText(if (n > 99) "99+" else n.toString(), style = textStyle(15, color = Color.White))
            }
        }
    }
}

@Composable
private fun MusicStrip(live: LiveInfo, title: String, artist: String, art: ImageBitmap?, playing: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0x99000000))
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).background(Color(0xFF333333))) {
            if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            BasicText(title, style = textStyle(14, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (artist.isNotBlank()) BasicText(artist, style = textStyle(12, color = Color(0xFFCCCCCC)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RingButton(Glyphs.prev, tr("Previous")) { live.skip(false) }
        Spacer(Modifier.width(10.dp))
        RingButton(if (playing) Glyphs.pause else Glyphs.play, if (playing) tr("Pause") else tr("Play")) { live.playPause() }
        Spacer(Modifier.width(10.dp))
        RingButton(Glyphs.next, tr("Next")) { live.skip(true) }
    }
}

@Composable
private fun RingButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .border(2.dp, Color.White, CircleShape)
            .semantics { contentDescription = description }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Glyph(icon, Color.White, 15.dp) }
}

package com.winlauncher.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.PhoneSignal
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.service.NotificationHub
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * The top of the screen as tall as Android's status bar, even while Win Launcher hides that bar for its own one.
 * Every page makes room with this instead of WindowInsets.statusBars, so nothing moves when the bar is switched.
 */
@OptIn(ExperimentalLayoutApi::class)
val WindowInsets.Companion.topBar: WindowInsets
    @Composable get() = WindowInsets.statusBarsIgnoringVisibility

/**
 * Win Launcher's own status bar, as on Windows Phone: signal, network type and wi-fi on the left; battery and
 * the time on the right. Unread messages and mail follow the wi-fi sign. Only on Win Launcher's own screens (Android hides its bar there while this is on);
 * other apps keep Android's bar. It reads the phone only while Win Launcher is on screen.
 */
@Composable
fun WinStatusBar(state: LauncherState, live: LiveInfo, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val signal = remember { PhoneSignal(context) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> signal.start()
                Lifecycle.Event.ON_PAUSE -> signal.stop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch); signal.stop() }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.visible) {
        while (state.visible) {
            now = System.currentTimeMillis()
            delay(60_000L - now % 60_000L + 50L)
        }
    }
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val time = remember(now, is24) {
        java.time.format.DateTimeFormatter.ofPattern(if (is24) "H:mm" else "h:mm", Locale.getDefault())
            .format(java.time.LocalTime.now())
    }
    val fg = p.fg
    val dim = fg.copy(alpha = 0.3f)
    val small = textStyle(12, FontWeight.SemiBold, fg)
    Box(modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.topBar)) {
        Row(Modifier.align(Alignment.CenterStart).padding(start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (signal.plane) Glyph(Glyphs.plane, fg, 14.dp)
            else {
                SignalBars(signal.bars, fg, dim)
                if (signal.type.isNotEmpty() && signal.bars >= 0) {
                    Spacer(Modifier.width(5.dp))
                    BasicText(signal.type, style = small)
                }
            }
            if (signal.wifi >= 0) {
                Spacer(Modifier.width(8.dp))
                Glyph(Glyphs.wifi, fg, 15.dp)
            }
            Unread(fg)
        }
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            live.battery?.let { b ->
                if (b.charging) {
                    Glyph(Glyphs.bolt, fg, 12.dp)
                    Spacer(Modifier.width(2.dp))
                }
                BatteryIcon(b.level, fg)
                Spacer(Modifier.width(5.dp))
                BasicText("${b.level}", style = small)
                Spacer(Modifier.width(10.dp))
            }
            BasicText(time, style = textStyle(13, color = fg))
        }
    }
}

/** Unread messages and mails, each a small icon with its count; nothing without notification access. */
@Composable
private fun Unread(fg: Color) {
    val context = LocalContext.current
    val counts by NotificationHub.counts.collectAsState()
    val latest by NotificationHub.latest.collectAsState()
    val (messages, mails) = remember(counts, latest) {
        val sms = runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        val unread = counts.filter { it.value > 0 }
        val mail = unread.filterKeys(::isMailApp)
        // A message is what can be answered from its notification (WhatsApp, Telegram...), or an SMS
        val chat = unread.filterKeys { it !in mail && (it == sms || latest[it]?.canReply == true) }
        chat.values.sum() to mail.values.sum()
    }
    for ((icon, n) in listOf(Glyphs.message to messages, Glyphs.mail to mails)) {
        if (n <= 0) continue
        Spacer(Modifier.width(9.dp))
        Glyph(icon, fg, 14.dp)
        Spacer(Modifier.width(3.dp))
        BasicText(if (n > 99) "99+" else n.toString(), style = textStyle(12, FontWeight.SemiBold, fg), maxLines = 1)
    }
}

internal fun isMailApp(pkg: String): Boolean = pkg.lowercase().let { "mail" in it || it == "com.google.android.gm" || "outlook" in it }

/** Five bars rising left to right, as on Windows Phone; [level] 0..4 fills one to five, -1 (no service) none. */
@Composable
private fun SignalBars(level: Int, on: Color, off: Color) {
    Canvas(Modifier.size(width = 21.dp, height = 12.dp)) {
        val gap = size.width / 5f
        val bar = gap * 0.7f
        for (i in 0 until 5) {
            val h = size.height * (0.2f + 0.2f * i)
            drawRect(if (level >= 0 && i <= level) on else off, Offset(i * gap, size.height - h), Size(bar, h))
        }
    }
}

@Composable
private fun BatteryIcon(level: Int, color: Color) {
    Canvas(Modifier.size(width = 24.dp, height = 11.dp)) {
        val nub = size.width * 0.08f
        val body = size.width - nub - 1.dp.toPx()
        val line = 1.2.dp.toPx()
        drawRect(color, Offset(line / 2, line / 2), Size(body - line, size.height - line), style = Stroke(line))
        val inset = line + 1.dp.toPx()
        drawRect(color, Offset(inset, inset), Size((body - 2 * inset) * (level.coerceIn(0, 100) / 100f), size.height - 2 * inset))
        drawRect(color, Offset(body + 1.dp.toPx(), size.height * 0.3f), Size(nub, size.height * 0.4f))
    }
}

package com.winlauncher.app.ui

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.os.BatteryManager
import android.provider.CalendarContract
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.WeatherParser
import com.winlauncher.app.core.WeatherRepository
import com.winlauncher.app.core.NextEvent
import com.winlauncher.app.data.InnerApp
import com.winlauncher.app.data.LauncherState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.winlauncher.app.core.tr

/** Opens one of the launcher's own small apps. */
@Composable
fun InnerAppScreen(app: InnerApp, state: LauncherState, repo: com.winlauncher.app.core.AppRepository, live: LiveInfo, weather: WeatherRepository, actions: LauncherActions, onClose: () -> Unit) {
    when (app) {
        InnerApp.Weather -> WeatherApp(state, weather, actions, onClose)
        InnerApp.Battery -> BatteryApp(state, live, actions, onClose)
        InnerApp.Steps -> StepsApp(state, live, actions, onClose)
        InnerApp.Calendar -> CalendarApp(state, live, actions, onClose)
        InnerApp.Clock -> ClockApp(state, live, actions, onClose)
        InnerApp.Storage -> StorageApp(state, live, actions, onClose)
        InnerApp.Music -> MusicApp(state, live, actions, onClose)
        InnerApp.Notifications, InnerApp.Quick -> ActionCenter(state, repo, live, actions, onClose)
        InnerApp.Notes -> NotesApp(state, onClose)
        InnerApp.Calc -> CalculatorApp(state, onClose)
        InnerApp.Phone -> PhoneApp(state, repo, actions, onClose)
        InnerApp.Messages -> MessagingApp(state, repo, actions, onClose)
        InnerApp.Data -> DataSenseApp(state, live, actions, onClose)
    }
}

fun weatherIcon(code: Int?, isDay: Boolean = true): ImageVector = when (code ?: -1) {
    0, 1 -> if (isDay) Glyphs.sun else Glyphs.moon
    in 51..67, in 80..82, in 95..99 -> Glyphs.rain
    else -> Glyphs.cloud
}

private fun fmt(pattern: String, ms: Long) = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ms))

private fun isoTime(iso: String, is24: Boolean): String = runCatching {
    val t = java.time.LocalDateTime.parse(iso)
    t.format(java.time.format.DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h a", Locale.getDefault()))
}.getOrDefault("")

private fun duration(ms: Long): String {
    val min = (ms / 60_000L).coerceAtLeast(0)
    return when {
        min < 1 -> tr("a moment")
        min < 60 -> tr("{0} min", min)
        min % 60 == 0L -> "${min / 60} h"
        else -> tr("{0} h {1} min", min / 60, min % 60)
    }
}

private fun num(n: Int): String = NumberFormat.getIntegerInstance().format(n)

/** A big light number with a small word after it. */
@Composable
private fun BigValue(value: String, unit: String = "", size: Int = 96) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.Bottom) {
        BasicText(value, style = textStyle(size, FontWeight.Light, p.fg), maxLines = 1)
        if (unit.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            BasicText(unit, style = textStyle(22, FontWeight.Light, p.muted), modifier = Modifier.padding(bottom = (size / 6).dp))
        }
    }
}

@Composable
private fun PageLine(text: String, size: Int = 18, color: Color = LocalPalette.current.fg, weight: FontWeight = FontWeight.Normal) {
    BasicText(text, style = textStyle(size, weight, color))
}

// ---------------------------------------------------------------- weather

@Composable
private fun WeatherApp(state: LauncherState, weather: WeatherRepository, actions: LauncherActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val is24 = DateFormat.is24HourFormat(context)
    val w = weather.weather
    val f = weather.fahrenheit
    // An older cached forecast has no hours: fetch the full one once the page opens
    LaunchedEffect(Unit) { if (weather.hasPlace) weather.refresh(force = w == null || w.hours.isEmpty()) }
    fun t(c: Double) = WeatherParser.temp(c, f)
    fun openSettings() { state.settingsPage = "weather"; state.settingsOpen = true }

    MetroPage(
        app = tr("weather"),
        pivots = listOf(tr("now"), tr("hourly"), tr("daily")),
        onBack = onClose,
        turnstile = state.animations,
        actions = listOf(
            BarAction(Glyphs.refresh, tr("refresh")) { scope.launch { weather.refresh(force = true) } },
            BarAction(Glyphs.gear, tr("settings")) { openSettings() },
            BarAction(Glyphs.search, tr("web")) {
                val q = "weather " + (w?.place ?: weather.cityName).orEmpty()
                actions.startIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=" + android.net.Uri.encode(q.trim()))))
            }
        )
    ) { page ->
        // Refreshing a forecast already on screen: the dots run along the top
        if (weather.loading && w != null) MetroDots()
        when {
            !weather.hasPlace -> {
                Hint(tr("Choose a city, or allow your approximate location, to see the forecast here."))
                MetroButton(tr("choose a place"), state.rounded) { openSettings() }
            }
            w == null -> if (weather.loading) MetroLoading(tr("Getting the forecast...")) else Hint(tr("No forecast yet. Tap refresh."))
            page == 0 -> {
                BasicText(w.place.ifBlank { tr("weather") }.lowercase(), style = textStyle(30, FontWeight.Light, p.fg))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BigValue(t(w.tempC), size = 104)
                    Spacer(Modifier.width(18.dp))
                    Glyph(weatherIcon(w.code, w.isDay), p.fg, 64.dp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    PageLine(WeatherParser.describe(w.code), 22)
                    PageLine(tr("Feels like {0} · high {1} · low {2}", t(w.feelsC), t(w.maxC), t(w.minC)), 15, p.muted)
                    val age = System.currentTimeMillis() - weather.fetchedAt
                    if (weather.fetchedAt > 0) PageLine(if (weather.loading) tr("Updating...") else tr("Updated {0} ago", duration(age)), 13, p.muted)
                }
                val today = w.week.firstOrNull()
                val wind = when {
                    w.windKmh < 0 -> "-"
                    f -> "${(w.windKmh * 0.621371).roundToInt()} mph"
                    else -> "${w.windKmh.roundToInt()} km/h"
                }
                StatSquares(
                    buildList {
                        add(tr("Humidity") to if (w.humidity >= 0) "${w.humidity}%" else "-")
                        add(tr("Wind") to wind)
                        if (today != null) {
                            add(tr("Rain chance") to "${today.rain}%")
                            add(tr("UV index") to today.uv.roundToInt().toString())
                            add(tr("Sunrise") to isoTime(today.sunrise, true).ifBlank { "-" })
                            add(tr("Sunset") to isoTime(today.sunset, true).ifBlank { "-" })
                        }
                    },
                    state.rounded
                )
            }
            page == 1 -> {
                if (w.hours.isEmpty()) {
                    if (weather.loading) MetroLoading(tr("Getting the hourly forecast..."))
                    else Hint(tr("No hourly forecast yet. Tap refresh."))
                }
                w.hours.forEachIndexed { i, h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(if (i == 0) tr("now") else isoTime(h.time, is24), style = textStyle(20, FontWeight.Light, p.fg), modifier = Modifier.width(78.dp))
                        Glyph(weatherIcon(h.code, h.isDay), p.fg, 26.dp)
                        Spacer(Modifier.width(14.dp))
                        BasicText(t(h.tempC), style = textStyle(24, FontWeight.Light, p.fg), modifier = Modifier.width(60.dp))
                        BasicText(WeatherParser.describe(h.code), style = textStyle(15, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (h.rain >= 20) BasicText("${h.rain}%", style = textStyle(15, FontWeight.SemiBold, p.accentText))
                    }
                }
            }
            else -> {
                val days = w.week.ifEmpty { w.days }
                days.forEachIndexed { i, d ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(96.dp)) {
                            BasicText(if (i == 0 && w.week.isNotEmpty()) tr("today") else d.day.lowercase(), style = textStyle(24, FontWeight.Light, p.fg))
                            if (d.rain >= 20) BasicText(tr("rain {0}%", d.rain), style = textStyle(13, FontWeight.SemiBold, p.accentText))
                        }
                        Glyph(weatherIcon(d.code), p.fg, 28.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            BasicText("${t(d.maxC)} / ${t(d.minC)}", style = textStyle(22, FontWeight.Light, p.fg))
                            BasicText(WeatherParser.describe(d.code), style = textStyle(14, color = p.muted))
                        }
                    }
                }
                Hint(tr("Forecast from Open-Meteo."))
            }
        }
    }
}

// ---------------------------------------------------------------- battery

@Composable
private fun BatteryApp(state: LauncherState, live: LiveInfo, actions: LauncherActions, onClose: () -> Unit) {
    androidx.compose.runtime.DisposableEffect(Unit) {
        live.batteryDetail = true
        onDispose { live.batteryDetail = false }
    }
    val p = LocalPalette.current
    val context = LocalContext.current
    val is24 = DateFormat.is24HourFormat(context)
    val b = live.battery
    // The current flowing in or out, read every few seconds, only while this page is open
    var flow by remember { mutableStateOf(readBatteryFlow(context)) }
    LaunchedEffect(state.visible) {
        // Paused while the launcher is off screen (locked, or another app in front)
        while (state.visible) {
            flow = readBatteryFlow(context)
            kotlinx.coroutines.delay(3_000L)
        }
    }
    MetroPage(
        app = tr("battery"),
        pivots = listOf(tr("now"), tr("details"), tr("options")),
        onBack = onClose,
        turnstile = state.animations,
        // One button: the phone's own battery page in Settings (usage, saver and the rest are there)
        actions = listOf(
            BarAction(Glyphs.battery, tr("more info")) {
                // Same as Vega: on most phones this opens the main Battery page (usage lives there too)
                actions.startIntent(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) ||
                    actions.startIntent(Intent(Settings.ACTION_SETTINGS))
            }
        )
    ) { page ->
        if (b == null) {
            MetroLoading(tr("Reading the battery..."))
            return@MetroPage
        }
        if (page == 0) {
            BigValue("${b.level}", "%", 120)
            val plug = when (b.plugged) {
                BatteryManager.BATTERY_PLUGGED_AC -> tr("charger")
                BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> tr("wireless")
                else -> null
            }
            PageLine(
                when {
                    b.full -> tr("Fully charged")
                    b.charging -> tr("Charging") + (plug?.let { tr(" from {0}", it) } ?: "")
                    else -> tr("On battery")
                },
                22
            )
            MetroBar(b.level / 100f, 18.dp, if (!b.charging && b.level <= 15) Color(0xFFE51400) else p.accent)
            val left = remember(b.level, b.charging) { if (b.charging) live.chargeTimeLeftMs() else -1L }
            if (left > 0) {
                PageLine(tr("Full in {0}, at about {1}", duration(left), fmt(if (is24) "HH:mm" else "h:mm a", System.currentTimeMillis() + left)), 16, p.muted)
            } else if (!b.charging) {
                // Time left at the rate the phone is using power right now (a rough guide)
                val ma = flow.currentMa?.let { kotlin.math.abs(it) }
                val mah = flow.chargeMah
                if (ma != null && mah != null && ma >= 30) {
                    val ms = (mah.toDouble() / ma * 3_600_000.0).toLong()
                    PageLine(tr("About {0} left at this rate", duration(ms)), 16, p.muted)
                }
                if (b.level <= 20) PageLine(tr("Battery is low. Battery saver helps it last."), 16, p.muted)
            }
            flow.currentMa?.let { ma ->
                val a = kotlin.math.abs(ma)
                val watts = if (b.voltageMv > 0) String.format(Locale.getDefault(), " · %.1f W", a * b.voltageMv / 1_000_000f) else ""
                PageLine((if (b.charging) tr("Charging at ") else tr("Using ")) + num(a) + " mA" + watts, 16, p.muted)
            }
            StatSquares(
                buildList {
                    add(tr("Temperature") to String.format(Locale.getDefault(), "%.1f°C", b.tempC))
                    add(tr("Health") to healthName(b.health))
                    add(tr("Battery saver") to if (flow.saver) tr("On") else tr("Off"))
                    flow.chargeMah?.let { add(tr("Charge left") to "≈ ${num(it)} mAh") }
                },
                state.rounded
            )
        } else if (page == 2) {
            ActionRow(tr("Battery usage"), tr("Which apps have used the most battery since the last charge.")) {
                actions.startIntent(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) || actions.startIntent(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
            }
            ActionRow(tr("Battery saver"), if (flow.saver) tr("On. Tap to change when it turns on.") else tr("Off. Turn it on, or set it to turn on by itself.")) {
                actions.startIntent(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) || actions.startIntent(Intent(Settings.ACTION_SETTINGS))
            }
            ActionRow(tr("Apps allowed to run in the background"), tr("Battery optimisation for each app: the fewer that are unrestricted, the longer it lasts.")) {
                actions.startIntent(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            ActionRow(tr("Screen timeout and brightness"), tr("The screen uses the most power: a shorter timeout and lower brightness help most.")) {
                actions.startIntent(Intent(Settings.ACTION_DISPLAY_SETTINGS))
            }
            ActionRow(tr("Win Launcher's own battery use"), tr("Its page in Android's app settings.")) {
                actions.startIntent(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName)))
            }
            GroupLabel(tr("make it last"))
            Hint(
                tr("• A dark background (Win Settings > start+theme) saves power on OLED screens.\n") +
                    tr("• Live tiles rest by themselves when you have not touched the phone for a while.\n") +
                    tr("• Keep the phone out of the heat: above 35°C the battery wears faster.\n") +
                    tr("• Charging between about 20% and 80% is kindest to the battery.")
            )
        } else {
            val cap = remember(b.level) { live.capacityMah() }
            StatSquares(
                buildList {
                    add(tr("Temperature") to String.format(Locale.getDefault(), "%.1f°C", b.tempC))
                    add(tr("Health") to healthName(b.health))
                    if (b.voltageMv > 0) add(tr("Voltage") to String.format(Locale.getDefault(), "%.2f V", b.voltageMv / 1000f))
                    if (b.technology.isNotBlank()) add(tr("Type") to b.technology)
                    if (b.cycles >= 0) add(tr("Charge cycles") to num(b.cycles))
                    cap?.let { add(tr("Capacity") to "≈ ${num(it)} mAh") }
                    flow.chargeMah?.let { add(tr("Charge left") to "≈ ${num(it)} mAh") }
                    flow.currentMa?.let { add(if (b.charging) tr("Charging current") to "${num(kotlin.math.abs(it))} mA" else tr("Current draw") to "${num(kotlin.math.abs(it))} mA") }
                    add(tr("Power source") to when (b.plugged) {
                        BatteryManager.BATTERY_PLUGGED_AC -> tr("Charger")
                        BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                        BatteryManager.BATTERY_PLUGGED_WIRELESS -> tr("Wireless")
                        else -> tr("Battery")
                    })
                },
                state.rounded
            )
            Hint(tr("Capacity is worked out from the charge counter, so it is only a guide. Some phones do not report every value."))
        }
    }
}

/** The battery's current (mA, plus while charging on most phones), charge left (mAh) and battery saver. */
private class BatteryFlow(val currentMa: Int?, val chargeMah: Int?, val saver: Boolean)

private fun readBatteryFlow(context: android.content.Context): BatteryFlow {
    val bm = context.getSystemService(BatteryManager::class.java)
    // Phones disagree on units: most give microamps, some milliamps
    val raw = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }.getOrNull()
    val ma = when {
        raw == null || raw == Int.MIN_VALUE || raw == 0 -> null
        kotlin.math.abs(raw) > 20_000 -> raw / 1000
        else -> raw
    }
    val counter = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) }.getOrNull()
    val mah = when {
        counter == null || counter == Int.MIN_VALUE || counter <= 0 -> null
        counter > 100_000 -> counter / 1000
        else -> counter
    }
    val saver = context.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true
    return BatteryFlow(ma, mah, saver)
}

private fun healthName(h: Int) = when (h) {
    BatteryManager.BATTERY_HEALTH_GOOD -> tr("Good")
    BatteryManager.BATTERY_HEALTH_OVERHEAT -> tr("Hot")
    BatteryManager.BATTERY_HEALTH_DEAD -> tr("Worn out")
    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> tr("Over voltage")
    BatteryManager.BATTERY_HEALTH_COLD -> tr("Cold")
    else -> tr("Unknown")
}

// ---------------------------------------------------------------- steps

private val GOALS = listOf(5000, 8000, 10000, 12000, 15000)

@Composable
private fun StepsApp(state: LauncherState, live: LiveInfo, actions: LauncherActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    val goal = state.stepGoal
    MetroPage(
        app = tr("steps"),
        pivots = listOf(tr("today"), tr("history")),
        onBack = onClose,
        turnstile = state.animations,
        actions = listOf(
            BarAction(Glyphs.goal, tr("goal")) { state.stepGoal = GOALS[(GOALS.indexOf(goal) + 1) % GOALS.size] }
        )
    ) { page ->
        if (!live.hasStepPermission()) {
            Hint(tr("Win Launcher needs activity access to read the phone's step counter."))
            MetroButton(tr("allow"), state.rounded) { actions.requestPermission(Manifest.permission.ACTIVITY_RECOGNITION) }
            return@MetroPage
        }
        val steps = live.stepsToday
        if (page == 0) {
            if (steps == null) {
                Hint(tr("No step counter found on this phone, or it has not reported yet. Walk a little and come back."))
                return@MetroPage
            }
            BigValue(num(steps), tr("steps"), 96)
            MetroBar(steps.toFloat() / goal, 14.dp)
            PageLine(if (steps >= goal) tr("Goal reached. Well done.") else tr("{0} to go to {1}", num(goal - steps), num(goal)), 16, p.muted)
            StatSquares(
                listOf(
                    tr("Distance") to String.format(Locale.getDefault(), "%.1f km", steps * 0.00075f),
                    tr("Calories") to "${num((steps * 0.04f).roundToInt())} kcal",
                    tr("Goal") to num(goal),
                    tr("Done") to "${(steps * 100L / goal.coerceAtLeast(1)).toInt()}%"
                ),
                state.rounded
            )
            // Steps by hour today: which hours you walked most
            val hours = remember(live.hoursVersion, steps) { live.stepsByHour() }
            if (hours.any { it > 0 }) {
                val top = hours.indices.maxByOrNull { hours[it] } ?: 0
                GroupLabel(tr("today by hour"))
                val most = hours.max().coerceAtLeast(1).toFloat()
                Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                    hours.forEachIndexed { h, n ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight((n / most).coerceIn(if (n > 0) 0.04f else 0.01f, 1f))
                                .background(if (h == top) p.accent else p.accent.copy(alpha = if (n > 0) 0.5f else 0.15f))
                        )
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    listOf("12a", "6a", "12p", "6p").forEach { BasicText(it, style = textStyle(12, color = p.muted), modifier = Modifier.weight(1f)) }
                }
                PageLine(tr("Most steps {0} to {1}: {2}", hourLabel(top), hourLabel(top + 1), num(hours[top])), 16, p.muted)
            }
            Hint(tr("Tap goal below to change it. Distance and calories are estimates. Hours are filled in while Win Launcher is open; steps from while it was closed are shared over those hours."))
        } else {
            val days = remember(steps) { live.stepDays() }
            val today = LocalDate.now()
            val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
            val max = (week.maxOf { days[it.toString()] ?: 0 }).coerceAtLeast(goal).toFloat()
            GroupLabel(tr("last 7 days"))
            Row(Modifier.fillMaxWidth().height(170.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                week.forEach { d ->
                    val n = days[d.toString()] ?: 0
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                        BasicText(if (n >= 1000) "${n / 1000}k" else "$n", style = textStyle(11, color = p.muted), maxLines = 1)
                        Spacer(Modifier.height(3.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight((n / max).coerceIn(0.02f, 1f) * 0.8f)
                                .background(if (n >= goal) p.accent else p.accent.copy(alpha = 0.45f))
                        )
                        Spacer(Modifier.height(4.dp))
                        BasicText(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = textStyle(13, color = p.fg))
                    }
                }
            }
            val known = days.filterValues { it > 0 }
            if (known.isNotEmpty()) {
                PageLine(tr("Average {0} a day over {1} days", num(known.values.sum() / known.size), known.size), 16, p.muted)
            }
            days.entries.sortedByDescending { it.key }.forEach { (day, n) ->
                val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return@forEach
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        if (date == today) tr("today") else date.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())).lowercase(),
                        style = textStyle(20, FontWeight.Light, p.fg),
                        modifier = Modifier.weight(1f)
                    )
                    BasicText(num(n), style = textStyle(20, if (n >= goal) FontWeight.SemiBold else FontWeight.Light, if (n >= goal) p.accentText else p.fg))
                }
            }
            Hint(tr("Days fill in while Win Launcher is your home app."))
        }
    }
}

// ---------------------------------------------------------------- calendar

@Composable
private fun CalendarApp(state: LauncherState, live: LiveInfo, actions: LauncherActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val is24 = DateFormat.is24HourFormat(context)
    @Suppress("UNUSED_VARIABLE") val permissionTick = state.resumeSignal
    val allowed = live.hasCalendarPermission()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }
    var slideDir by remember { mutableIntStateOf(1) }
    // The next event's "in 25 min" stays current while the page is open
    val nowMs by produceState(System.currentTimeMillis()) {
        while (true) { kotlinx.coroutines.delay(30_000); value = System.currentTimeMillis() }
    }

    val agenda by produceState(emptyList<NextEvent>(), allowed, state.resumeSignal) {
        value = withContext(Dispatchers.IO) {
            val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
            live.events(from, from + 30L * 86_400_000L).filter { it.endMs > System.currentTimeMillis() || it.allDay }
        }
    }
    val firstDow: DayOfWeek = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    val gridStart = month.atDay(1).minusDays(((month.atDay(1).dayOfWeek.value - firstDow.value + 7) % 7).toLong())
    val monthEvents by produceState(emptyList<NextEvent>(), allowed, month, state.resumeSignal) {
        value = withContext(Dispatchers.IO) {
            val from = gridStart.atStartOfDay(zone).toInstant().toEpochMilli()
            live.events(from, from + 42L * 86_400_000L)
        }
    }

    fun dayOf(ms: Long): LocalDate = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    fun openEvent(e: NextEvent) {
        if (e.eventId <= 0) return
        actions.startIntent(
            Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.eventId))
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.startMs)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.endMs)
        )
    }
    fun dayName(d: LocalDate): String = when (d) {
        today -> tr("today")
        today.plusDays(1) -> tr("tomorrow")
        else -> d.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())).lowercase()
    }

    MetroPage(
        app = tr("calendar"),
        pivots = listOf(tr("agenda"), tr("month")),
        onBack = onClose,
        turnstile = state.animations,
        actions = listOf(
            BarAction(Glyphs.plus, tr("new")) { actions.startIntent(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)) },
            BarAction(Glyphs.open, tr("calendar app")) { actions.openCalendarApp() }
        )
    ) { page ->
        if (!allowed) {
            Hint(tr("Win Launcher needs calendar access to show your events here. They stay on your phone."))
            MetroButton(tr("allow"), state.rounded) { actions.requestPermission(Manifest.permission.READ_CALENDAR) }
            return@MetroPage
        }
        if (page == 0) {
            if (agenda.isEmpty()) Hint(tr("Nothing in the next 30 days."))
            // The next timed event on an accent tile, with how long until it starts (or ends)
            val next = agenda.firstOrNull { !it.allDay && it.endMs > nowMs }
            next?.let { e ->
                val day = dayOf(e.startMs).takeIf { it > today }?.let { dayName(it) }
                NextEventTile(e, day, nowMs, is24, state.rounded, state.animations) { openEvent(e) }
            }
            // It is not listed a second time under its day
            agenda.filter { it !== next }.groupBy { dayOf(it.startMs).let { d -> if (d < today) today else d } }.forEach { (day, events) ->
                // As on Windows Phone: the date big on the left, the day's events beside it
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.width(64.dp)) {
                        BasicText(day.dayOfMonth.toString(), style = textStyle(34, FontWeight.Light, p.fg))
                        BasicText(
                            when (day) {
                                today -> tr("today")
                                today.plusDays(1) -> tr("tomorrow")
                                else -> day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).lowercase()
                            },
                            style = textStyle(12, FontWeight.SemiBold, p.accentText), maxLines = 1
                        )
                        if (day.month != today.month || day.year != today.year) {
                            BasicText(day.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()).lowercase(), style = textStyle(12, color = p.muted))
                        }
                    }
                    Column(Modifier.weight(1f).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        events.forEach { e -> EventRow(e, is24) { openEvent(e) } }
                    }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    month.atDay(1).format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())).lowercase(),
                    style = textStyle(26, FontWeight.Light, p.fg),
                    modifier = Modifier.weight(1f)
                )
                Box(Modifier.size(44.dp).plainClick(tr("Previous month")) { slideDir = -1; month = month.minusMonths(1) }, contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.left, p.fg, 22.dp)
                }
                Box(Modifier.size(44.dp).plainClick(tr("Next month")) { slideDir = 1; month = month.plusMonths(1) }, contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.right, p.fg, 22.dp)
                }
            }
            val busy = remember(monthEvents) {
                monthEvents.flatMap { e ->
                    val a = dayOf(e.startMs)
                    val b = dayOf((e.endMs - 1).coerceAtLeast(e.startMs))
                    generateSequence(a) { it.plusDays(1) }.takeWhile { !it.isAfter(b) }.take(31).toList()
                }.toSet()
            }
            Row(Modifier.fillMaxWidth()) {
                (0 until 7).forEach { i ->
                    BasicText(
                        firstDow.plus(i.toLong()).getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        style = textStyle(13, FontWeight.SemiBold, p.muted),
                        modifier = Modifier.weight(1f).padding(start = 6.dp)
                    )
                }
            }
            androidx.compose.animation.AnimatedContent(
                targetState = month,
                transitionSpec = {
                    if (!state.animations) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                    else (androidx.compose.animation.slideInHorizontally(tween(320, easing = LinearOutSlowInEasing)) { it * slideDir / 3 } +
                        androidx.compose.animation.fadeIn(tween(260))) togetherWith
                        (androidx.compose.animation.slideOutHorizontally(tween(200)) { -it * slideDir / 3 } + androidx.compose.animation.fadeOut(tween(160)))
                },
                label = "month"
            ) { shown ->
            val start = shown.atDay(1).minusDays(((shown.atDay(1).dayOfWeek.value - firstDow.value + 7) % 7).toLong())
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 6).forEach { w ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (0 until 7).forEach { i ->
                            val d = start.plusDays((w * 7 + i).toLong())
                            val inMonth = d.month == shown.month
                            val has = d in busy
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .then(if (inMonth) Modifier.background(p.fg.copy(alpha = 0.06f), shapeOf(state.rounded)) else Modifier)
                                    .then(if (d == selected) Modifier.border(2.dp, p.fg, shapeOf(state.rounded)) else Modifier)
                                    .plainClick(d.toString()) { selected = d }
                                    .padding(start = 5.dp, top = 3.dp, bottom = 5.dp)
                            ) {
                                BasicText(
                                    d.dayOfMonth.toString(),
                                    style = textStyle(
                                        16,
                                        if (d == today) FontWeight.SemiBold else FontWeight.Light,
                                        when {
                                            !inMonth -> p.fg.copy(alpha = 0.3f)
                                            d == today -> p.accentText
                                            else -> p.fg
                                        }
                                    ),
                                    modifier = Modifier.align(Alignment.TopStart)
                                )
                                // A day with events gets a small accent dot, so the month stays calm
                                if (has) Box(
                                    Modifier.align(Alignment.BottomStart).size(6.dp)
                                        .background(if (inMonth) p.accent else p.accent.copy(alpha = 0.4f), shapeOf(state.rounded, 3))
                                )
                            }
                        }
                    }
                }
            }
            }
            BasicText(dayName(selected), style = textStyle(20, FontWeight.SemiBold, p.accentText))
            val dayEvents = monthEvents.filter { e ->
                val a = dayOf(e.startMs)
                val b = dayOf((e.endMs - 1).coerceAtLeast(e.startMs))
                !selected.isBefore(a) && !selected.isAfter(b)
            }
            if (dayEvents.isEmpty()) Hint(tr("Nothing on this day."))
            dayEvents.forEach { e -> EventRow(e, is24) { openEvent(e) } }
        }
    }
}

/** The next event on an accent tile: "next · in 25 min" (or "now · ends in 10 min"), with its [day] when not today; it flips in when the page opens. */
@Composable
private fun NextEventTile(e: NextEvent, day: String?, now: Long, is24: Boolean, rounded: Boolean, animate: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val flip = remember { androidx.compose.animation.core.Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { if (animate) { kotlinx.coroutines.delay(120); flip.animateTo(1f, tween(420, easing = LinearOutSlowInEasing)) } }
    fun span(ms: Long): String {
        val min = ((ms + 59_999) / 60_000).coerceAtLeast(1)
        return when {
            min < 60 -> tr("{0} min", min)
            min < 24 * 60 -> if (min % 60 == 0L) "${min / 60} h" else tr("{0} h {1} min", min / 60, min % 60)
            else -> tr("{0} days", (min + 1439) / 1440)
        }
    }
    val started = e.startMs <= now
    val pattern = if (is24) "HH:mm" else "h:mm a"
    val color = if (e.color != 0) Color(e.color) else p.accent
    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                rotationX = -90f * (1f - flip.value)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                alpha = flip.value
                cameraDistance = 12f * density
            }
            .background(color, shapeOf(rounded))
            .plainClick(e.title, onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        BasicText(
            (if (started) tr("NOW · ends in {0}", span(e.endMs - now)) else tr("NEXT · in {0}", span(e.startMs - now))),
            style = textStyle(12, FontWeight.SemiBold, Color.White.copy(alpha = 0.85f)).copy(letterSpacing = 1.sp)
        )
        BasicText(e.title, style = textStyle(24, FontWeight.Light, Color.White), maxLines = 2, overflow = TextOverflow.Ellipsis)
        BasicText(
            listOf(day.orEmpty(), "${fmt(pattern, e.startMs)} - ${fmt(pattern, e.endMs)}", e.location).filter { it.isNotBlank() }.joinToString(" · "),
            style = textStyle(14, color = Color.White.copy(alpha = 0.85f)), maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EventRow(e: NextEvent, is24: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val pattern = if (is24) "HH:mm" else "h:mm a"
    Row(Modifier.fillMaxWidth().plainClick(e.title, onClick)) {
        Box(Modifier.width(5.dp).height(46.dp).background(if (e.color != 0) Color(e.color) else p.accent))
        Spacer(Modifier.width(12.dp))
        Column {
            BasicText(e.title, style = textStyle(20, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val time = if (e.allDay) tr("All day") else "${fmt(pattern, e.startMs)} - ${fmt(pattern, e.endMs)}"
            BasicText(listOf(time, e.location).filter { it.isNotBlank() }.joinToString(" · "), style = textStyle(14, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun hourLabel(h: Int): String {
    val x = ((h % 24) + 24) % 24
    return when {
        x == 0 -> tr("12 am")
        x < 12 -> tr("{0} am", x)
        x == 12 -> tr("12 pm")
        else -> tr("{0} pm", x - 12)
    }
}

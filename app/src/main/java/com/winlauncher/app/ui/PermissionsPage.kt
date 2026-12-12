package com.winlauncher.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.TimerAlarm
import com.winlauncher.app.core.WeatherRepository
import com.winlauncher.app.data.LauncherState

/**
 * One thing Win Launcher can be allowed to do: what it is for, whether it is allowed now, and how
 * to ask. [runtime] is the Android permission asked with the usual pop-up (null for the ones that
 * are switched on in a Settings screen instead).
 */
data class Perm(
    val title: String,
    val why: String,
    val allowed: Boolean,
    val runtime: String? = null,
    val ask: () -> Unit
)

/** Everything the launcher may ask for, on this phone (some only exist on newer Android versions). */
fun permissionsOf(
    context: Context,
    state: LauncherState,
    repo: AppRepository,
    live: LiveInfo,
    weather: WeatherRepository,
    actions: LauncherActions
): List<Perm> {
    // Read so the list is worked out again after each answer
    @Suppress("UNUSED_VARIABLE") val tick = state.resumeSignal
    fun ask(p: String): () -> Unit = { actions.requestPermission(p) }
    return buildList {
        add(Perm("Home app", "Win Launcher opens when you press Home.", state.isDefaultHome) { actions.openHomeSettings() })
        add(Perm("Notification access", "Unread counts, the newest message, replies from a tile, the song playing, the notifications page.", state.notificationAccess) { actions.openNotificationAccess() })
        add(Perm("Location", "Weather for where you are (only if you pick \"use my location\").", weather.hasLocationPermission(), Manifest.permission.ACCESS_COARSE_LOCATION, ask(Manifest.permission.ACCESS_COARSE_LOCATION)))
        add(Perm("Calendar", "Your next event on the calendar tile and the agenda.", live.hasCalendarPermission(), Manifest.permission.READ_CALENDAR, ask(Manifest.permission.READ_CALENDAR)))
        if (Build.VERSION.SDK_INT >= 29) {
            add(Perm("Physical activity", "The steps tile reads the phone's step counter.", live.hasStepPermission(), Manifest.permission.ACTIVITY_RECOGNITION, ask(Manifest.permission.ACTIVITY_RECOGNITION)))
        }
        add(Perm("Contacts", "Photos of the people on the people tile.", repo.hasContactsPermission(), Manifest.permission.READ_CONTACTS, ask(Manifest.permission.READ_CONTACTS)))
        add(Perm("Phone calls", "A tap on call (contact tiles, the phone app) calls at once instead of only filling in the number.",
            context.checkSelfPermission(Manifest.permission.CALL_PHONE) == android.content.pm.PackageManager.PERMISSION_GRANTED,
            Manifest.permission.CALL_PHONE, ask(Manifest.permission.CALL_PHONE)))
        add(Perm("Call history", "Your recent calls in the phone app.", repo.hasCallLogPermission(), Manifest.permission.READ_CALL_LOG, ask(Manifest.permission.READ_CALL_LOG)))
        if (Build.VERSION.SDK_INT >= 33) {
            add(Perm("Notifications", "The \"time's up\" alert of the timer.", TimerAlarm.canNotify(context), Manifest.permission.POST_NOTIFICATIONS, ask(Manifest.permission.POST_NOTIFICATIONS)))
        }
        add(Perm("Install updates", "Installs new versions of Win Launcher, only after you tap install.", context.packageManager.canRequestPackageInstalls()) {
            actions.startIntent(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) ||
                actions.startIntent(appDetails(context))
        })
        add(Perm("Screen lock", "Double-tap empty space on Start to turn the screen off. It can do nothing else.", state.doubleTapLock) { actions.setLockEnabled(true) })
    }
}

/** Win Launcher's own page in Android's app settings. */
fun appDetails(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

/** Win Settings > permissions: every permission in one place, with allow all. */
@Composable
fun PermissionsPage(
    state: LauncherState,
    repo: AppRepository,
    live: LiveInfo,
    weather: WeatherRepository,
    actions: LauncherActions
) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val perms = permissionsOf(context, state, repo, live, weather, actions)
    val missing = perms.filter { !it.allowed }
    val missingPopups = missing.mapNotNull { it.runtime }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BasicText(
            if (missing.isEmpty()) "Everything is allowed." else "${perms.size - missing.size} of ${perms.size} allowed",
            style = textStyle(16, FontWeight.SemiBold, if (missing.isEmpty()) p.accentText else p.fg)
        )
        if (missingPopups.isNotEmpty()) {
            MetroButton("allow all", state.rounded) { actions.requestPermissions(missingPopups) }
            Hint("Asks for the ones that pop up, one after another. Home app, notification access, install updates and screen lock open their own screens: tap each below.")
        }
        perms.forEach { perm -> PermRow(perm) }
        Spacer(Modifier.height(4.dp))
        ActionRow("Win Launcher in Android settings", "If a pop-up no longer appears (after saying no twice), allow it here, under Permissions. You can also take any permission back there.") {
            actions.startIntent(appDetails(context))
        }
        Hint("Everything is optional: Win Launcher works without any of these, and nothing leaves your phone.")
    }
}

@Composable
private fun PermRow(perm: Perm) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .plainClick("${perm.title}, ${if (perm.allowed) "allowed" else "not allowed, tap to allow"}") { if (!perm.allowed) perm.ask() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(perm.title, style = textStyle(16, FontWeight.SemiBold, p.fg))
            Hint(perm.why)
        }
        Spacer(Modifier.width(12.dp))
        if (perm.allowed) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(Glyphs.check, p.accent, 16.dp)
                Spacer(Modifier.width(4.dp))
                BasicText("allowed", style = textStyle(14, FontWeight.SemiBold, p.accentText))
            }
        } else {
            BasicText("allow", style = textStyle(14, FontWeight.SemiBold, p.fg), modifier = Modifier.padding(start = 6.dp))
        }
    }
}

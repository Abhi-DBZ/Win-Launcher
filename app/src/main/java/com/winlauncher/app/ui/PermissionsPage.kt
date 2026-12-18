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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.SmsRepository
import com.winlauncher.app.core.TimerAlarm
import com.winlauncher.app.core.WeatherRepository
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.core.tr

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
        add(Perm(tr("Home app"), tr("Win Launcher opens when you press Home."), state.isDefaultHome) { actions.openHomeSettings() })
        add(Perm(tr("Notification access"), tr("Unread counts, the newest message, replies from a tile, the song playing, the notifications page."), state.notificationAccess) { actions.openNotificationAccess() })
        add(Perm(tr("Location"), tr("Weather for where you are (only if you pick \"use my location\")."), weather.hasLocationPermission(), Manifest.permission.ACCESS_COARSE_LOCATION, ask(Manifest.permission.ACCESS_COARSE_LOCATION)))
        add(Perm(tr("Calendar"), tr("Your next event on the calendar tile and the agenda."), live.hasCalendarPermission(), Manifest.permission.READ_CALENDAR, ask(Manifest.permission.READ_CALENDAR)))
        if (Build.VERSION.SDK_INT >= 29) {
            add(Perm(tr("Physical activity"), tr("The steps tile reads the phone's step counter."), live.hasStepPermission(), Manifest.permission.ACTIVITY_RECOGNITION, ask(Manifest.permission.ACTIVITY_RECOGNITION)))
        }
        add(Perm(tr("Contacts"), tr("Photos of the people on the people tile, names in the phone and messaging apps."), repo.hasContactsPermission(), Manifest.permission.READ_CONTACTS, ask(Manifest.permission.READ_CONTACTS)))
        add(Perm(tr("Phone calls"), tr("A tap on call (contact tiles, the phone app) calls at once instead of only filling in the number."),
            context.checkSelfPermission(Manifest.permission.CALL_PHONE) == android.content.pm.PackageManager.PERMISSION_GRANTED,
            Manifest.permission.CALL_PHONE, ask(Manifest.permission.CALL_PHONE)))
        add(Perm(tr("Call history"), tr("Your recent calls in the phone app."), repo.hasCallLogPermission(), Manifest.permission.READ_CALL_LOG, ask(Manifest.permission.READ_CALL_LOG)))
        // SMS is "restricted": the launcher first allows it for itself (see SmsRepository.allowRestricted)
        val sms = SmsRepository(context.applicationContext)
        fun askSms(p: String): () -> Unit = { sms.allowRestricted(); actions.requestPermission(p) }
        add(Perm(tr("Read SMS"), tr("Your conversations in the messaging app. Your messages app stays the default."), sms.canRead(), Manifest.permission.READ_SMS, askSms(Manifest.permission.READ_SMS)))
        add(Perm(tr("Send SMS"), tr("Replies from the messaging app."), sms.canSend(), Manifest.permission.SEND_SMS, askSms(Manifest.permission.SEND_SMS)))
        if (simSlots(context) > 1) {
            add(Perm(tr("Phone state"), tr("Choosing SIM 1 or SIM 2 when you send a message, and the network type (4G, 5G) in the status bar."), sms.canSeeSims(), Manifest.permission.READ_PHONE_STATE, ask(Manifest.permission.READ_PHONE_STATE)))
        }
        if (Build.VERSION.SDK_INT >= 33) {
            add(Perm(tr("Notifications"), tr("The \"time's up\" alert of the timer."), TimerAlarm.canNotify(context), Manifest.permission.POST_NOTIFICATIONS, ask(Manifest.permission.POST_NOTIFICATIONS)))
        }
        val media = com.winlauncher.app.core.MediaLibrary(context.applicationContext)
        add(Perm(tr("Photos and videos"), tr("The built-in photos app: your collection, albums and favorites."), media.canReadAll(),
            media.permissions().first()) { actions.requestPermissions(media.permissions()) })
        add(Perm(tr("Usage access"), tr("Splits the storage page into apps, photos and videos, audio, other files and system, and counts the data for the Data Sense tile."),
            com.winlauncher.app.core.StorageBreakdown.hasAccess(context)) {
            com.winlauncher.app.core.StorageBreakdown.accessIntents(context).firstOrNull { actions.startIntent(it) }
        })
        add(Perm(tr("Display over other apps"), tr("The Win Launcher lock screen: lets it come up in front of the phone's own lock screen when the screen goes off."),
            com.winlauncher.app.core.LockScreen.allowed(context)) { actions.startIntent(com.winlauncher.app.core.LockScreen.permissionIntent(context)) })
        // Granted with the app (no pop-up): listed so every permission the launcher uses is here
        add(Perm(tr("Vibration"), tr("Haptics: the short taps you feel on Start. Strength in Win Settings > haptics."), true) { })
        add(Perm(tr("Install updates"), tr("Installs new versions of Win Launcher, only after you tap install."), context.packageManager.canRequestPackageInstalls()) {
            actions.startIntent(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) ||
                actions.startIntent(appDetails(context))
        })
        // Double-tap-to-lock: the one permission its chosen way needs (Win Settings > gestures+animations)
        val lockWhy = when (state.lockMethod) {
            com.winlauncher.app.data.LockMethod.Screen -> tr("Change system settings") to tr("Double-tap to lock, the \"screen off\" way: sets the screen timeout to its shortest for a moment, then puts yours back.")
            com.winlauncher.app.data.LockMethod.Access -> tr("Accessibility: screen lock") to tr("Double-tap to lock, the \"accessibility\" way: it only presses Android's lock action and reads nothing on screen.")
            com.winlauncher.app.data.LockMethod.Admin -> tr("Screen lock (device admin)") to tr("Double-tap to lock, the \"device admin\" way: it can only turn the screen off.")
        }
        add(Perm(lockWhy.first, lockWhy.second, state.doubleTapLock && com.winlauncher.app.service.ScreenLock.ready(context, state.lockMethod)) { actions.setLockEnabled(true) })
    }
}

/** How many SIM slots the phone has (no permission needed). */
fun simSlots(context: Context): Int = runCatching {
    val tm = context.getSystemService(android.telephony.TelephonyManager::class.java)
    if (Build.VERSION.SDK_INT >= 30) tm.activeModemCount else tm.phoneCount
}.getOrDefault(1)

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
    // Photos and videos are two pop-ups on Android 13+: both go with the photos row
    val mediaPerms = remember { com.winlauncher.app.core.MediaLibrary(context.applicationContext).permissions() }
    val missingPopups = missing.flatMap { m -> if (m.runtime == mediaPerms.first()) mediaPerms else listOfNotNull(m.runtime) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BasicText(
            if (missing.isEmpty()) tr("Everything is allowed.") else tr("{0} of {1} allowed", perms.size - missing.size, perms.size),
            style = textStyle(16, FontWeight.SemiBold, if (missing.isEmpty()) p.accentText else p.fg)
        )
        if (missingPopups.isNotEmpty()) {
            MetroButton(tr("allow all"), state.rounded) {
                if (Manifest.permission.READ_SMS in missingPopups || Manifest.permission.SEND_SMS in missingPopups) {
                    SmsRepository(context.applicationContext).allowRestricted()
                }
                actions.requestPermissions(missingPopups)
            }
            Hint(tr("Asks for the ones that pop up, one after another. Home app, notification access, usage access, install updates and screen lock open their own screens: tap each below."))
        }
        perms.forEach { perm -> PermRow(perm) }
        Spacer(Modifier.height(4.dp))
        ActionRow(tr("Win Launcher in Android settings"), tr("If a pop-up no longer appears (after saying no twice), allow it here, under Permissions. You can also take any permission back there.")) {
            actions.startIntent(appDetails(context))
        }
        Hint(tr("Everything is optional: Win Launcher works without any of these, and nothing leaves your phone."))
    }
}

@Composable
private fun PermRow(perm: Perm) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .plainClick("${perm.title}, ${if (perm.allowed) tr("allowed") else tr("not allowed, tap to allow")}") { if (!perm.allowed) perm.ask() }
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
                BasicText(tr("allowed"), style = textStyle(14, FontWeight.SemiBold, p.accentText))
            }
        } else {
            BasicText(tr("allow"), style = textStyle(14, FontWeight.SemiBold, p.fg), modifier = Modifier.padding(start = 6.dp))
        }
    }
}

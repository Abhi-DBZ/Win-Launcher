package com.winlauncher.app.core

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.winlauncher.app.LockActivity
import com.winlauncher.app.data.Prefs
import java.io.File

/**
 * Win Launcher's own lock screen, Windows Phone 8.1 style. Android does not let an app replace the phone's lock
 * screen, so this one comes up in front of it: when the screen turns off, [LockActivity] starts (shown over the
 * phone's lock screen), ready for when the screen comes back on. Swiping it up hands over to the phone's own
 * fingerprint / face / PIN. Starting a screen from the background needs "display over other apps".
 */
object LockScreen {
    private var installed = false

    /** Set when the lock screen was swiped away: Start's tiles then swing in, as on Windows Phone. */
    @Volatile private var unlockedAt = 0L

    /** The song whose strip was closed with its X ("package|title"): it stays away until another song plays. */
    @Volatile var dismissedSong: String? = null

    fun markUnlocked() { unlockedAt = SystemClock.elapsedRealtime() }

    /** True once, just after an unlock (within 4 s). */
    fun consumeUnlocked(): Boolean {
        val fresh = unlockedAt != 0L && SystemClock.elapsedRealtime() - unlockedAt < 4000
        unlockedAt = 0L
        return fresh
    }

    /** "Display over other apps": what lets the lock screen start while another app (or none) is on screen. */
    fun allowed(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun permissionIntent(context: Context) =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

    /** The picture picked for the lock screen itself (Win Settings > lock screen > pick a photo). */
    fun ownPhoto(context: Context) = File(context.filesDir, "lock_photo.jpg")

    /** Watches for the screen going off for as long as the app runs (the launcher, as Home, normally always does). */
    fun install(app: Application) {
        if (installed) return
        installed = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) show(context)
            }
        }
        runCatching {
            ContextCompat.registerReceiver(app, receiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    private fun show(context: Context) {
        if (!Prefs(context).lockScreen || !allowed(context)) return
        // Not during a call: the call screen stays in charge
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio?.mode == AudioManager.MODE_IN_CALL || audio?.mode == AudioManager.MODE_IN_COMMUNICATION || audio?.mode == AudioManager.MODE_RINGTONE) return
        unlockedAt = 0L
        runCatching {
            context.startActivity(
                Intent(context, LockActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            )
        }
    }
}

package com.winlauncher.app.core

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.winlauncher.app.service.NotificationHub
import com.winlauncher.app.service.WinNotificationListener

data class BatteryInfo(val level: Int, val charging: Boolean, val tempC: Float)
data class NowPlaying(val packageName: String, val title: String, val artist: String)

/** Battery, next alarm and the song playing, for the live tiles. Read only while Start is open. */
class LiveInfo(private val context: Context) {
    var battery by mutableStateOf<BatteryInfo?>(null)
        private set
    var nextAlarmMs by mutableStateOf<Long?>(null)
        private set
    var nowPlaying by mutableStateOf<NowPlaying?>(null)
        private set

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            intent?.let { readBattery(it) }
        }
    }
    private var registered = false

    fun start() {
        if (!registered) {
            // ACTION_BATTERY_CHANGED is sticky: registering hands back the current state at once
            ContextCompat.registerReceiver(
                context, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED
            )?.let { readBattery(it) }
            registered = true
        }
        refresh()
    }

    fun stop() {
        if (registered) {
            runCatching { context.unregisterReceiver(batteryReceiver) }
            registered = false
        }
    }

    fun refresh() {
        nextAlarmMs = runCatching {
            context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
        }.getOrNull()
        refreshMedia()
    }

    fun refreshMedia() {
        if (!NotificationHub.isGranted(context)) { nowPlaying = null; return }
        val sessions = runCatching {
            context.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(context, WinNotificationListener::class.java))
        }.getOrNull().orEmpty()
        val playing = sessions.firstOrNull {
            val s = it.playbackState?.state
            s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING
        }
        val meta = playing?.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = (meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty()
        nowPlaying = if (playing != null && title.isNotBlank()) NowPlaying(playing.packageName, title, artist) else null
    }

    private fun readBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        if (level < 0) return
        battery = BatteryInfo(
            level = level * 100 / scale,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            tempC = temp
        )
    }
}

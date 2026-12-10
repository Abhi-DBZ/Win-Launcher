package com.winlauncher.app.core

import android.Manifest
import android.app.AlarmManager
import android.content.ContentUris
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.CalendarContract
import java.time.LocalDate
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
data class StorageInfo(val freeBytes: Long, val totalBytes: Long)
data class NextEvent(val title: String, val startMs: Long, val allDay: Boolean, val location: String)

const val STEP_GOAL = 8000

/**
 * Battery, next alarm, song playing, storage, steps and the next calendar event, for the live tiles.
 * Read only while the launcher is open.
 */
class LiveInfo(private val context: Context) : SensorEventListener {
    var battery by mutableStateOf<BatteryInfo?>(null)
        private set
    var nextAlarmMs by mutableStateOf<Long?>(null)
        private set
    var nowPlaying by mutableStateOf<NowPlaying?>(null)
        private set
    var storage by mutableStateOf<StorageInfo?>(null)
        private set
    /** Steps today, or null when the phone has no step counter or permission is missing. */
    var stepsToday by mutableStateOf<Int?>(null)
        private set
    var nextEvent by mutableStateOf<NextEvent?>(null)
        private set

    private val stepPrefs = context.getSharedPreferences("win_steps", Context.MODE_PRIVATE)
    private var stepDay = stepPrefs.getString("day", "") ?: ""
    private var stepBase = stepPrefs.getLong("base", 0L)
    private var stepLast = stepPrefs.getLong("last", -1L)
    private var sensorOn = false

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
        stopSteps()
    }

    fun refresh() {
        nextAlarmMs = runCatching {
            context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
        }.getOrNull()
        refreshMedia()
        storage = runCatching {
            val st = StatFs(Environment.getDataDirectory().path)
            StorageInfo(st.availableBytes, st.totalBytes)
        }.getOrNull()
        nextEvent = readNextEvent()
        startSteps()
    }

    fun hasCalendarPermission() = granted(Manifest.permission.READ_CALENDAR)

    fun hasStepPermission() = Build.VERSION.SDK_INT < 29 || granted(Manifest.permission.ACTIVITY_RECOGNITION)

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    /** The next event in the coming week that has not ended yet. */
    private fun readNextEvent(): NextEvent? {
        if (!hasCalendarPermission()) return null
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now)
            ContentUris.appendId(it, now + 7L * 24 * 3600_000L)
        }.build()
        val cols = arrayOf(
            CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION
        )
        return runCatching {
            context.contentResolver.query(uri, cols, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    val end = c.getLong(2)
                    if (end < now) continue
                    val title = c.getString(0)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    return@use NextEvent(title, c.getLong(1), c.getInt(3) == 1, c.getString(4)?.trim().orEmpty())
                }
                null
            }
        }.getOrNull()
    }

    private fun startSteps() {
        if (sensorOn || !hasStepPermission()) return
        val sm = context.getSystemService(SensorManager::class.java) ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        // Batched: the sensor hub reports every 10 s at most instead of waking the phone for each step
        sensorOn = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 10_000_000)
    }

    private fun stopSteps() {
        if (!sensorOn) return
        context.getSystemService(SensorManager::class.java)?.unregisterListener(this)
        sensorOn = false
        // Saved here, not on every step (writing prefs per sensor event makes a launcher lag)
        stepPrefs.edit().putString("day", stepDay).putLong("base", stepBase).putLong("last", stepLast).apply()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val counter = event.values.firstOrNull()?.toLong() ?: return
        val today = LocalDate.now().toString()
        if (stepDay != today) {
            // New day: count from the last reading of the day before
            stepBase = if (stepLast in 0..counter) stepLast else counter
            stepDay = today
        } else if (stepLast >= 0 && counter < stepLast) {
            // The counter went back: the phone restarted. Keep today's steps so far.
            stepBase -= stepLast
        }
        stepLast = counter
        stepsToday = (counter - stepBase).coerceAtLeast(0L).toInt()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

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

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
import android.media.session.MediaController
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import android.media.session.PlaybackState
import android.os.BatteryManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.winlauncher.app.service.NotificationHub
import com.winlauncher.app.service.WinNotificationListener

data class BatteryInfo(
    val level: Int,
    val charging: Boolean,
    val tempC: Float,
    val full: Boolean = false,
    val voltageMv: Int = 0,
    val health: Int = 0,
    val technology: String = "",
    /** BatteryManager.BATTERY_PLUGGED_*, 0 on battery. */
    val plugged: Int = 0,
    /** Charge cycles (Android 14+), -1 when unknown. */
    val cycles: Int = -1
)
data class NowPlaying(
    val packageName: String,
    val title: String,
    val artist: String,
    val playing: Boolean = true,
    val art: androidx.compose.ui.graphics.ImageBitmap? = null
)
data class StorageInfo(val freeBytes: Long, val totalBytes: Long)
/** One song in the player's queue. */
data class QueueEntry(val id: Long, val title: String, val subtitle: String)
data class NextEvent(
    val title: String,
    val startMs: Long,
    val allDay: Boolean,
    val location: String,
    val endMs: Long = startMs,
    /** The calendar's colour (ARGB), 0 when unknown. */
    val color: Int = 0,
    val eventId: Long = 0L
)

const val STEP_GOAL = 8000

/**
 * Battery, next alarm, song playing, storage, steps and the next calendar event, for the live tiles.
 * Read only while the launcher is open.
 */
class LiveInfo(private val context: Context) : SensorEventListener {
    /** For pages that need a context outside composition. */
    val appContext: Context get() = context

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
    /** Steps on earlier days, "2026-12-09" -> count; the last 60 days. */
    private val stepHistory: MutableMap<String, Int> = parseHistory(stepPrefs.getString("history", null))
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
        watchSessions(true)
        refresh()
        loadLastSongAsync()
    }

    fun stop() {
        watchSessions(false)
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
        refreshData()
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
            context.contentResolver.query(uri, cols, VISIBLE_ONLY, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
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
        // The lock screen counts with its own LiveInfo: pick up what it (or an earlier run) saved
        reloadSteps()
        val sm = context.getSystemService(SensorManager::class.java) ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        // Batched: the sensor hub reports every 30 s at most instead of waking the phone for each step
        sensorOn = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 30_000_000)
    }

    private fun reloadSteps() {
        stepDay = stepPrefs.getString("day", "") ?: ""
        stepBase = stepPrefs.getLong("base", 0L)
        stepLast = stepPrefs.getLong("last", -1L)
        stepHistory.clear()
        stepHistory.putAll(parseHistory(stepPrefs.getString("history", null)))
        hourDay = stepPrefs.getString("hour_day", "") ?: ""
        hourSteps = stepPrefs.getString("hours", null)?.split(',')?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == 24 }?.toIntArray() ?: IntArray(24)
        hourLastSteps = stepPrefs.getInt("hour_last_steps", -1)
        hourLastMs = stepPrefs.getLong("hour_last_ms", 0L)
    }

    private fun stopSteps() {
        if (!sensorOn) return
        context.getSystemService(SensorManager::class.java)?.unregisterListener(this)
        sensorOn = false
        // Saved here, not on every step (writing prefs per sensor event makes a launcher lag)
        stepPrefs.edit().putString("day", stepDay).putLong("base", stepBase).putLong("last", stepLast)
            .putString("history", historyJson(stepHistory))
            .putString("hour_day", hourDay).putString("hours", hourSteps.joinToString(","))
            .putInt("hour_last_steps", hourLastSteps).putLong("hour_last_ms", hourLastMs).apply()
    }

    /** Steps per day for the steps app: earlier days plus today. */
    fun stepDays(): Map<String, Int> {
        val today = LocalDate.now().toString()
        return stepHistory + (today to (stepsToday ?: if (stepDay == today && stepLast >= 0) (stepLast - stepBase).toInt().coerceAtLeast(0) else 0))
    }

    /** Events from now for [days] days (ended ones left out), soonest first. */
    fun events(fromMs: Long, toMs: Long): List<NextEvent> {
        if (!hasCalendarPermission()) return emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, fromMs)
            ContentUris.appendId(it, toMs)
        }.build()
        val cols = arrayOf(
            CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.EVENT_ID
        )
        return runCatching {
            context.contentResolver.query(uri, cols, VISIBLE_ONLY, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                val out = ArrayList<NextEvent>()
                // The same event in two calendars (a holiday in Google's and the phone maker's): shown once
                val seen = HashSet<String>()
                while (c.moveToNext()) {
                    val title = c.getString(0)?.trim().orEmpty().ifEmpty { tr("(no title)") }
                    val allDay = c.getInt(3) == 1
                    var begin = c.getLong(1)
                    var end = c.getLong(2)
                    if (allDay) {
                        // All-day events are stored in UTC midnight: move them to local midnight
                        val tz = java.util.TimeZone.getDefault()
                        begin -= tz.getOffset(begin); end -= tz.getOffset(end)
                    }
                    if (!seen.add("${title.lowercase()}|$begin|$allDay")) continue
                    out += NextEvent(title, begin, allDay, c.getString(4)?.trim().orEmpty(), end, c.getInt(5), c.getLong(6))
                }
                out
            }
        }.getOrNull().orEmpty()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val counter = event.values.firstOrNull()?.toLong() ?: return
        val today = LocalDate.now().toString()
        if (stepDay != today) {
            // New day: the day before goes into the history, then count from its last reading
            if (stepDay.isNotEmpty() && stepLast >= 0) {
                stepHistory[stepDay] = (stepLast - stepBase).toInt().coerceAtLeast(0)
                stepHistory.keys.sorted().dropLast(60).forEach { stepHistory.remove(it) }
            }
            stepBase = if (stepLast in 0..counter) stepLast else counter
            stepDay = today
        } else if (stepLast >= 0 && counter < stepLast) {
            // The counter went back: the phone restarted. Keep today's steps so far.
            stepBase -= stepLast
        }
        stepLast = counter
        val today2 = (counter - stepBase).coerceAtLeast(0L).toInt()
        trackHours(today2, today)
        stepsToday = today2
    }

    // Today's steps by hour. The counter only gives a running total, so the steps of each reading go
    // to the current hour while the launcher is open, and are shared over the hours in between when
    // it was away (the counter is only read while Win Launcher is on screen, to save battery).
    private var hourDay = stepPrefs.getString("hour_day", "") ?: ""
    private var hourSteps: IntArray = stepPrefs.getString("hours", null)?.split(',')?.mapNotNull { it.toIntOrNull() }
        ?.takeIf { it.size == 24 }?.toIntArray() ?: IntArray(24)
    private var hourLastSteps = stepPrefs.getInt("hour_last_steps", -1)
    private var hourLastMs = stepPrefs.getLong("hour_last_ms", 0L)
    /** Bumped when [stepsByHour] changes, for the steps app's chart. */
    var hoursVersion by mutableStateOf(0)
        private set

    private fun trackHours(steps: Int, day: String) {
        val now = System.currentTimeMillis()
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis
        if (hourDay != day) {
            // A new day: what was walked so far happened since midnight (on the first run: from now on)
            val fromMidnight = hourDay.isNotEmpty()
            hourDay = day
            hourSteps = IntArray(24)
            hourLastSteps = if (fromMidnight) 0 else steps
            hourLastMs = if (fromMidnight) dayStart else now
        }
        val delta = steps - hourLastSteps
        if (hourLastSteps < 0 || delta < 0) { hourLastSteps = steps; hourLastMs = now; return }
        if (delta > 0) {
            val from = maxOf(hourLastMs, dayStart).coerceAtMost(now)
            val nowHour = ((now - dayStart) / 3_600_000L).toInt().coerceIn(0, 23)
            if (now - from < 90_000L) hourSteps[nowHour] += delta
            else {
                val span = (now - from).toDouble()
                var given = 0
                val firstHour = ((from - dayStart) / 3_600_000L).toInt().coerceIn(0, 23)
                for (h in firstHour..nowHour) {
                    val hStart = dayStart + h * 3_600_000L
                    val overlap = minOf(now, hStart + 3_600_000L) - maxOf(from, hStart)
                    if (overlap <= 0) continue
                    val part = if (h == nowHour) delta - given else (delta * (overlap / span)).toInt()
                    hourSteps[h] += part
                    given += part
                }
            }
            hoursVersion++
        }
        hourLastSteps = steps
        hourLastMs = now
    }

    /** Today's steps per hour, 24 values from midnight. */
    fun stepsByHour(): IntArray = if (hourDay == LocalDate.now().toString()) hourSteps.copyOf() else IntArray(24)

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private var controller: MediaController? = null
    private var artKey: String? = null
    private var artCache: androidx.compose.ui.graphics.ImageBitmap? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            // Players send a new state for every position tick: only playing <-> paused changes the
            // tile, so skip the session lookup and art for the rest
            val playing = state?.state == PlaybackState.STATE_PLAYING || state?.state == PlaybackState.STATE_BUFFERING
            val np = nowPlaying
            if (np != null && np.playing == playing) { mediaVersion++; return }
            refreshMedia()
        }
        override fun onMetadataChanged(metadata: MediaMetadata?) = refreshMedia()
        override fun onSessionDestroyed() = refreshMedia()
        override fun onQueueChanged(queue: MutableList<android.media.session.MediaSession.QueueItem>?) = refreshMedia()
    }

    /** Bumped on every player change, so the music page reads the queue and position again. */
    var mediaVersion by mutableIntStateOf(0)
        private set

    /** Where the song is and how long it is, in ms (length 0 when the player does not say). */
    fun mediaPosition(): Pair<Long, Long>? {
        val c = controller ?: return null
        val st = c.playbackState ?: return null
        val length = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        var pos = st.position
        if (st.state == PlaybackState.STATE_PLAYING && st.lastPositionUpdateTime > 0L) {
            pos += ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
        }
        pos = pos.coerceAtLeast(0L)
        return (if (length > 0L) pos.coerceAtMost(length) else pos) to length
    }

    fun seekTo(ms: Long) { runCatching { controller?.transportControls?.seekTo(ms.coerceAtLeast(0L)) } }

    /** The player's queue, if it shares one. */
    fun mediaQueue(): List<QueueEntry> = runCatching {
        controller?.queue.orEmpty().map { q ->
            QueueEntry(q.queueId, q.description.title?.toString().orEmpty(), q.description.subtitle?.toString().orEmpty())
        }
    }.getOrDefault(emptyList())

    fun activeQueueId(): Long = controller?.playbackState?.activeQueueItemId ?: -1L

    fun skipToQueueItem(id: Long) { runCatching { controller?.transportControls?.skipToQueueItem(id) } }

    /** Opens the player's own screen: the page it offers, else the app. False when neither works. */
    fun openPlayer(): Boolean {
        val c = controller ?: return false
        val opts = android.app.ActivityOptions.makeBasic().apply {
            @Suppress("DEPRECATION")
            when {
                Build.VERSION.SDK_INT >= 36 -> setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
                Build.VERSION.SDK_INT >= 34 -> setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }
        }.toBundle()
        // The app's own screen first (its launch intent always works from the launcher in front);
        // the session's page as a fallback for players with no launcher entry
        context.packageManager.getLaunchIntentForPackage(c.packageName)?.let { launch ->
            val ok = runCatching {
                context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return c.sessionActivity?.let { pi -> runCatching { pi.send(context, 0, null, null, null, null, opts); true }.getOrDefault(false) } ?: false
    }

    /** Memory in use and in total, bytes. */
    fun memory(): Pair<Long, Long>? = runCatching {
        val info = android.app.ActivityManager.MemoryInfo()
        context.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(info)
        (info.totalMem - info.availMem) to info.totalMem
    }.getOrNull()
    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { refreshMedia() }
    private var sessionsWatched = false

    /** Follows players starting, stopping and changing song while the launcher is open. */
    private fun watchSessions(on: Boolean) {
        val msm = context.getSystemService(MediaSessionManager::class.java) ?: return
        if (on && !sessionsWatched && NotificationHub.isGranted(context)) {
            sessionsWatched = runCatching {
                msm.addOnActiveSessionsChangedListener(sessionsListener, ComponentName(context, WinNotificationListener::class.java), mainHandler)
                true
            }.getOrDefault(false)
        } else if (!on && sessionsWatched) {
            runCatching { msm.removeOnActiveSessionsChangedListener(sessionsListener) }
            sessionsWatched = false
            controller?.let { runCatching { it.unregisterCallback(controllerCallback) } }
            controller = null
        }
    }

    /**
     * The player for the music tile: the one playing, or else one that is paused (its tile keeps
     * the controls so the song can be resumed).
     */
    fun refreshMedia() {
        if (!NotificationHub.isGranted(context)) { setController(null); nowPlaying = null; return }
        val sessions = runCatching {
            context.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(context, WinNotificationListener::class.java))
        }.getOrNull().orEmpty()
        fun stateOf(c: MediaController) = c.playbackState?.state
        val chosen = sessions.firstOrNull { stateOf(it) == PlaybackState.STATE_PLAYING || stateOf(it) == PlaybackState.STATE_BUFFERING }
            ?: sessions.firstOrNull { stateOf(it) == PlaybackState.STATE_PAUSED && it.metadata != null }
            // Nothing playing or paused: the player the music page connected to, with the song it stopped at
            ?: offered?.takeIf { !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() }
        setController(chosen)
        val meta = chosen?.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = (meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty()
        if (chosen == null || meta == null || title.isBlank()) { nowPlaying = null; return }
        val s = stateOf(chosen)
        mediaVersion++
        nowPlaying = NowPlaying(
            packageName = chosen.packageName,
            title = title,
            artist = artist,
            playing = s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING,
            art = artFor(chosen.packageName + "|" + title, meta)
        ).also(::keepSong)
    }

    private var offered: MediaController? = null
    private val offeredCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refreshMedia()
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            // Once it is the player shown, controllerCallback follows it
            if (controller?.sessionToken != offered?.sessionToken) refreshMedia()
        }
        override fun onSessionDestroyed() = offerPlayer(null)
    }

    /** The music page's connected player, shown while no other one plays; null when the page closes. */
    fun offerPlayer(c: MediaController?) {
        if (offered?.sessionToken == c?.sessionToken) return
        offered?.let { runCatching { it.unregisterCallback(offeredCallback) } }
        offered = c
        c?.let { runCatching { it.registerCallback(offeredCallback, mainHandler) } }
        refreshMedia()
    }

    private val songPrefs = context.getSharedPreferences("win_last_song", Context.MODE_PRIVATE)
    private val songArt = java.io.File(context.filesDir, "last_song.jpg")
    private var keptSong: String? = null

    /** The last song seen, kept on the phone so the music page has something to show (and resume) when nothing plays. */
    var lastSong by mutableStateOf<NowPlaying?>(null)
        private set
    /** The package of the player used last, null if none was seen yet. */
    val lastPlayer: String? get() = songPrefs.getString("pkg", null)

    private fun keepSong(np: NowPlaying) {
        val key = np.packageName + "|" + np.title + "|" + np.artist + "|" + (np.art != null)
        if (key == keptSong) return
        keptSong = key
        if (!isMusicApp(np.packageName)) return
        lastSong = np.copy(playing = false)
        songPrefs.edit().putString("pkg", np.packageName).putString("title", np.title).putString("artist", np.artist).apply()
        val art = np.art?.asAndroidBitmap()
        songWriter.execute {
            runCatching {
                if (art == null) songArt.delete()
                else songArt.outputStream().use { art.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
            }
        }
    }
    /** A music app, not a browser or video app whose clip happened to play last. */
    private fun isMusicApp(pkg: String): Boolean = runCatching {
        val pm = context.packageManager
        when (pm.getApplicationInfo(pkg, 0).category) {
            android.content.pm.ApplicationInfo.CATEGORY_AUDIO -> true
            android.content.pm.ApplicationInfo.CATEGORY_VIDEO -> false
            else -> pm.queryIntentServices(Intent(android.service.media.MediaBrowserService.SERVICE_INTERFACE).setPackage(pkg), 0).isNotEmpty()
        }
    }.getOrDefault(false)
    private val songWriter by lazy { java.util.concurrent.Executors.newSingleThreadExecutor() }

    /** The kept song, read in the background when the launcher starts (the music tile shows it). */
    private fun loadLastSongAsync() {
        if (lastSong != null) return
        val pkg = lastPlayer ?: return
        val title = songPrefs.getString("title", null)?.takeIf { it.isNotBlank() } ?: return
        val artist = songPrefs.getString("artist", null).orEmpty()
        songWriter.execute {
            if (context.packageManager.getLaunchIntentForPackage(pkg) == null) return@execute
            val art = runCatching { android.graphics.BitmapFactory.decodeFile(songArt.path)?.asImageBitmap() }.getOrNull()
            mainHandler.post { if (lastSong == null) lastSong = NowPlaying(pkg, title, artist, playing = false, art = art) }
        }
    }

    /** Play on the last song from the music tile: the player goes on in the background. */
    fun resumeLast() {
        Haptics.play(Feel.Click, HapticArea.Music)
        pressPlay()
    }

    /** Data Sense: this period's mobile and wi-fi data; null without usage access. */
    var dataUsage by mutableStateOf<DataUsage.Period?>(null)
        private set

    /** Reads the data numbers again, in the background (also on every resume). */
    fun refreshData() {
        val day = context.getSharedPreferences("win_launcher", Context.MODE_PRIVATE).getInt("data_cycle_day", 1)
        songWriter.execute {
            val d = runCatching { DataUsage.read(context, day) }.getOrNull()
            mainHandler.post { dataUsage = d }
        }
    }

    /** Reads the kept song once; nothing when its player was uninstalled. */
    suspend fun loadLastSong() {
        if (lastSong != null) return
        val pkg = lastPlayer ?: return
        val title = songPrefs.getString("title", null)?.takeIf { it.isNotBlank() } ?: return
        if (context.packageManager.getLaunchIntentForPackage(pkg) == null) return
        val art = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { android.graphics.BitmapFactory.decodeFile(songArt.path)?.asImageBitmap() }.getOrNull()
        }
        if (lastSong == null) lastSong = NowPlaying(pkg, title, songPrefs.getString("artist", null).orEmpty(), playing = false, art = art)
    }

    /** The play key, as on a headset: Android hands it to the player used last, also when that one is closed. */
    fun pressPlay() {
        val am = context.getSystemService(android.media.AudioManager::class.java) ?: return
        runCatching {
            am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PLAY))
            am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PLAY))
        }
    }

    private fun setController(c: MediaController?) {
        if (controller?.sessionToken == c?.sessionToken) return
        controller?.let { runCatching { it.unregisterCallback(controllerCallback) } }
        controller = c
        if (c != null && sessionsWatched) runCatching { c.registerCallback(controllerCallback, mainHandler) }
    }

    /**
     * The album art, scaled down to tile size; converted once per song. Players often send a new song's title
     * first and its picture a moment later, so a song without art yet is looked at again on the next update
     * (only a song whose art was found is kept). Without a picture in the metadata, its art address is read.
     */
    private fun artFor(key: String, meta: MediaMetadata): androidx.compose.ui.graphics.ImageBitmap? {
        if (key == artKey && artCache != null) return artCache
        val bmp = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: uriArt(meta)
        artKey = key
        artCache = bmp?.let { b ->
            runCatching {
                // A hardware bitmap cannot be scaled: copy it into normal memory first
                val soft = if (b.config == android.graphics.Bitmap.Config.HARDWARE) b.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else b
                val big = maxOf(soft.width, soft.height)
                val out = if (big > 512) {
                    val f = 512f / big
                    android.graphics.Bitmap.createScaledBitmap(soft, (soft.width * f).toInt().coerceAtLeast(1), (soft.height * f).toInt().coerceAtLeast(1), true)
                } else soft
                out.asImageBitmap()
            }.getOrNull()
        }
        return artCache
    }

    /** The art from the address a player gives instead of a picture (content, file or resource), at about 512 px. */
    private fun uriArt(meta: MediaMetadata): android.graphics.Bitmap? {
        val address = listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI
        ).firstNotNullOfOrNull { k ->
            meta.getString(k)?.takeIf { it.startsWith("content:") || it.startsWith("file:") || it.startsWith("android.resource:") }
        } ?: return null
        return runCatching {
            val uri = android.net.Uri.parse(address)
            val cr = context.contentResolver
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512) sample *= 2
            cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }
        }.getOrNull()
    }

    fun playPause() {
        val c = controller ?: return
        Haptics.play(Feel.Click, HapticArea.Music)
        val s = c.playbackState?.state
        runCatching {
            if (s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING) c.transportControls.pause()
            else c.transportControls.play()
        }
    }

    fun skip(next: Boolean) {
        val c = controller ?: return
        Haptics.play(Feel.Click, HapticArea.Music)
        runCatching { if (next) c.transportControls.skipToNext() else c.transportControls.skipToPrevious() }
    }

    /**
     * True while the battery app is open: only then do voltage and temperature changes matter. The
     * battery broadcast comes every few seconds for those alone, and each new value redrew all of Start.
     */
    var batteryDetail = false

    private fun readBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        if (level < 0) return
        val old = battery
        val pct = level * 100 / scale
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        if (!batteryDetail && old != null && old.level == pct && old.charging == charging && old.plugged == plugged &&
            old.full == (status == BatteryManager.BATTERY_STATUS_FULL)
        ) return
        battery = BatteryInfo(
            level = level * 100 / scale,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            tempC = temp,
            full = status == BatteryManager.BATTERY_STATUS_FULL,
            voltageMv = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0),
            health = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0),
            technology = i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY).orEmpty(),
            plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0),
            cycles = if (Build.VERSION.SDK_INT >= 34) i.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) else -1
        )
    }

    /** Time to full charge in ms (Android 9+), or -1 when the phone does not know. */
    fun chargeTimeLeftMs(): Long = if (Build.VERSION.SDK_INT >= 28) {
        runCatching { context.getSystemService(BatteryManager::class.java).computeChargeTimeRemaining() }.getOrDefault(-1L)
    } else -1L

    /** Battery capacity in mAh worked out from the charge counter, or null. */
    fun capacityMah(): Int? {
        val level = battery?.level ?: return null
        if (level < 5) return null
        val counter = runCatching {
            context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        }.getOrDefault(0)
        if (counter <= 0) return null
        return (counter / 1000f * 100f / level).toInt().takeIf { it in 1000..20000 }
    }

    companion object {
        fun parseHistory(json: String?): MutableMap<String, Int> = runCatching {
            val o = org.json.JSONObject(json ?: return@runCatching mutableMapOf<String, Int>())
            o.keys().asSequence().associateWith { o.getInt(it) }.toMutableMap()
        }.getOrDefault(mutableMapOf())

        fun historyJson(map: Map<String, Int>): String = org.json.JSONObject(map).toString()
    }
}

/** Only calendars switched on in the phone's calendar app; hidden ones held copies of the same holidays. */
private const val VISIBLE_ONLY = "${CalendarContract.Instances.VISIBLE} = 1"

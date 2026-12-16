package com.winlauncher.app.core

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.winlauncher.app.MainActivity

/**
 * The clock app's stopwatch and timer. Both are saved as start/end times, so they keep going
 * while the launcher is closed; the timer rings through [TimerReceiver] even then.
 */
class ClockData(context: Context) {
    private val app = context.applicationContext
    private val sp = app.getSharedPreferences("win_clock", Context.MODE_PRIVATE)

    // Stopwatch: time counted before the last start, plus the time since it
    var swRunning by mutableStateOf(sp.getBoolean("sw_running", false))
        private set
    private var swStart = sp.getLong("sw_start", 0L)
    private var swAcc = sp.getLong("sw_acc", 0L)
    /** Lap times (total at each lap), newest first. */
    var laps by mutableStateOf(parseLaps(sp.getString("sw_laps", "")))
        private set

    fun swElapsed(now: Long) = swAcc + if (swRunning) (now - swStart).coerceAtLeast(0L) else 0L

    fun swToggle(now: Long) {
        if (swRunning) { swAcc += (now - swStart).coerceAtLeast(0L); swRunning = false }
        else { swStart = now; swRunning = true }
        saveStopwatch()
    }

    fun swLap(now: Long) { laps = listOf(swElapsed(now)) + laps.take(98); saveStopwatch() }

    fun swReset() { swAcc = 0L; swRunning = false; laps = emptyList(); saveStopwatch() }

    private fun saveStopwatch() {
        sp.edit().putBoolean("sw_running", swRunning).putLong("sw_start", swStart).putLong("sw_acc", swAcc)
            .putString("sw_laps", laps.joinToString(",")).apply()
    }

    // Timer: [timerEnd] while running, [timerLeft] while paused, both 0 when stopped
    var timerEnd by mutableLongStateOf(sp.getLong("t_end", 0L))
        private set
    var timerLeft by mutableLongStateOf(sp.getLong("t_left", 0L))
        private set
    /** The length picked for the next start. */
    var timerLength by mutableLongStateOf(sp.getLong("t_length", 5 * 60_000L))

    val timerRunning get() = timerEnd > 0L
    val timerPaused get() = timerEnd == 0L && timerLeft > 0L

    fun timerStart(now: Long, lengthMs: Long = timerLength) {
        timerLength = lengthMs
        timerEnd = now + lengthMs
        timerLeft = 0L
        TimerAlarm.schedule(app, timerEnd)
        saveTimer()
    }

    fun timerPause(now: Long) {
        if (!timerRunning) return
        timerLeft = (timerEnd - now).coerceAtLeast(1000L)
        timerEnd = 0L
        TimerAlarm.cancel(app)
        saveTimer()
    }

    fun timerResume(now: Long) {
        if (!timerPaused) return
        timerEnd = now + timerLeft
        timerLeft = 0L
        TimerAlarm.schedule(app, timerEnd)
        saveTimer()
    }

    /** Stops the timer, and its ringing if it has gone off. */
    fun timerStop() {
        timerEnd = 0L
        timerLeft = 0L
        TimerAlarm.cancel(app)
        TimerAlarm.silence(app)
        saveTimer()
    }

    private fun saveTimer() {
        sp.edit().putLong("t_end", timerEnd).putLong("t_left", timerLeft).putLong("t_length", timerLength).apply()
    }

    companion object {
        fun parseLaps(s: String?): List<Long> = s.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }

        /** 75_300 -> "1:15.30" (minutes:seconds.hundredths); with hours, "1:02:03.40". */
        fun stopwatchText(ms: Long): String {
            val t = ms.coerceAtLeast(0L)
            val h = t / 3_600_000L
            val m = t / 60_000L % 60
            val s = t / 1000L % 60
            val cs = t / 10L % 100
            return if (h > 0) "%d:%02d:%02d.%02d".format(h, m, s, cs) else "%d:%02d.%02d".format(m, s, cs)
        }

        /** Time left on a timer, rounded up to the second: "4:59", "1:00:00". */
        fun timerText(ms: Long): String {
            val t = ((ms.coerceAtLeast(0L) + 999L) / 1000L)
            val h = t / 3600
            val m = t / 60 % 60
            val s = t % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }
    }
}

/** Wakes the phone when the timer is up, even with the launcher closed. */
object TimerAlarm {
    private const val CHANNEL = "timer"
    private const val NOTE_ID = 7001

    private fun intent(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, TimerReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun schedule(context: Context, atMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, intent(context))
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, intent(context))
            }
        }
    }

    fun cancel(context: Context) {
        runCatching { context.getSystemService(AlarmManager::class.java)?.cancel(intent(context)) }
    }

    fun silence(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(NOTE_ID) }
    }

    fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Rings with the alarm sound until dismissed or tapped. */
    fun ring(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (!canNotify(context)) return
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, tr("Timer"), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = tr("Rings when the clock app's timer is up")
                    setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 600, 400, 600)
                }
            )
        }
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val note = Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(tr("Time's up"))
            .setContentText(tr("The timer has finished. Tap to stop it."))
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        note.flags = note.flags or Notification.FLAG_INSISTENT
        runCatching { nm.notify(NOTE_ID, note) }
    }
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val sp = context.getSharedPreferences("win_clock", Context.MODE_PRIVATE)
        val end = sp.getLong("t_end", 0L)
        // Paused or stopped since it was set: nothing to ring
        if (end <= 0L || end > System.currentTimeMillis() + 2000L) return
        TimerAlarm.ring(context)
    }
}

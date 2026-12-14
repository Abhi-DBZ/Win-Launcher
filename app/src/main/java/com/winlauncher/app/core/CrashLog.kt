package com.winlauncher.app.core

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Keeps the last crashes on the phone (app storage, never sent anywhere), so the user can copy them from
 * Win Settings > about and pass them on. Newest first, at most 3 crashes and 48 KB.
 */
object CrashLog {
    private const val FILE = "crash-log.txt"
    private const val MARK = "===== crash "
    private const val MAX_CRASHES = 3
    private const val MAX_CHARS = 48_000

    private fun file(context: Context) = File(context.filesDir, FILE)

    /** Called once when the app process starts: write the crash, then let Android handle it as before. */
    fun install(context: Context, version: String) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, version, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun write(context: Context, version: String, thread: Thread, error: Throwable) {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val entry = buildString {
            append(MARK).append(stamp).append(" =====\n")
            append("Win Launcher ").append(version)
            append(" · Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")")
            append(" · ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            append(" · thread ").append(thread.name).append('\n')
            append(trace.take(16_000)).append('\n')
        }
        val old = runCatching { file(context).readText() }.getOrDefault("")
        val kept = old.split(MARK).filter { it.isNotBlank() }.take(MAX_CRASHES - 1).joinToString("") { MARK + it }
        file(context).writeText((entry + kept).take(MAX_CHARS))
    }

    /** The saved crashes, newest first, or null when there are none. */
    fun read(context: Context): String? = runCatching { file(context).readText() }.getOrNull()?.takeIf { it.isNotBlank() }

    /** When the newest crash happened ("2026-12-14 10:42:03"), or null. */
    fun newest(context: Context): String? = read(context)?.substringAfter(MARK, "")?.substringBefore(" =====")?.takeIf { it.isNotBlank() }

    fun count(context: Context): Int = read(context)?.split(MARK)?.count { it.isNotBlank() } ?: 0

    fun clear(context: Context) { runCatching { file(context).delete() } }
}

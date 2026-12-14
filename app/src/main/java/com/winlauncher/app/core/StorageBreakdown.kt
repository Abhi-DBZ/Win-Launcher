package com.winlauncher.app.core

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings

/** The phone's storage split by kind, as Windows Phone's storage sense showed it. Sizes in bytes. */
data class StorageSplit(
    val total: Long,
    val free: Long,
    val apps: Long,
    val media: Long,
    val audio: Long,
    val other: Long,
    val system: Long
)

/**
 * Reads how much space apps, photos and videos, audio, other files and the system use. Android only
 * gives these sizes to apps with "usage access" (switched on in a Settings screen, not a pop-up).
 */
object StorageBreakdown {
    fun hasAccess(context: Context): Boolean = runCatching {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** Android's usage access screen, on Win Launcher's own switch where the phone supports it. */
    fun accessIntents(context: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}")),
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    )

    /** Slow (it adds up every app): call off the main thread. Null without usage access or on failure. */
    fun read(context: Context): StorageSplit? {
        if (!hasAccess(context)) return null
        return runCatching {
            val stats = context.getSystemService(StorageStatsManager::class.java)
            val uuid = StorageManager.UUID_DEFAULT
            val user = Process.myUserHandle()
            val total = stats.getTotalBytes(uuid)
            val free = stats.getFreeBytes(uuid)
            val used = (total - free).coerceAtLeast(0)
            val appStats = stats.queryStatsForUser(uuid, user)
            val ext = stats.queryExternalStatsForUser(uuid, user)
            val apps = appStats.appBytes + appStats.dataBytes
            val media = ext.imageBytes + ext.videoBytes
            val audio = ext.audioBytes
            // Shared files that are not pictures, videos or audio (downloads, documents, app folders already counted)
            val other = (ext.totalBytes - ext.imageBytes - ext.videoBytes - ext.audioBytes - ext.appBytes).coerceAtLeast(0)
            val system = (used - apps - media - audio - other).coerceAtLeast(0)
            StorageSplit(total, free, apps, media, audio, other, system)
        }.getOrNull()
    }
}

package com.winlauncher.app.core

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

/**
 * Data Sense, as on Windows Phone: mobile data used in this period (from the day it starts each month), wi-fi beside
 * it, and which apps used the most. Android gives these numbers only to apps with usage access, the same switch the
 * storage page uses. Nothing leaves the phone.
 */
object DataUsage {
    data class Period(
        val start: Long,
        val end: Long,
        val mobile: Long,
        val wifi: Long,
        val mobileToday: Long
    ) {
        /** Whole days left in the period, today counted. */
        val daysLeft: Int get() = ((end - System.currentTimeMillis() + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(1)
    }

    data class AppUse(val label: String, val pkg: String?, val bytes: Long)

    fun hasAccess(context: Context): Boolean = StorageBreakdown.hasAccess(context)

    /** The period holding today: from [day] (1-28) of this month, or of last month when today is before it. */
    fun period(day: Int): Pair<Long, Long> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val d = day.coerceIn(1, 28)
        val thisMonth = today.withDayOfMonth(d)
        val from = if (today.dayOfMonth >= d) thisMonth else thisMonth.minusMonths(1)
        return from.atStartOfDay(zone).toInstant().toEpochMilli() to from.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    private fun total(nsm: NetworkStatsManager, type: Int, from: Long, to: Long): Long =
        runCatching { nsm.querySummaryForDevice(type, null, from, to)?.let { it.rxBytes + it.txBytes } ?: 0L }.getOrDefault(0L)

    /** This period's numbers; null without usage access. Slow (it asks Android): call it off the main thread. */
    fun read(context: Context, day: Int): Period? {
        if (!hasAccess(context)) return null
        val nsm = context.getSystemService(NetworkStatsManager::class.java) ?: return null
        val (from, to) = period(day)
        val now = System.currentTimeMillis()
        val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        @Suppress("DEPRECATION")
        return Period(
            start = from,
            end = to,
            mobile = total(nsm, ConnectivityManager.TYPE_MOBILE, from, now),
            wifi = total(nsm, ConnectivityManager.TYPE_WIFI, from, now),
            mobileToday = total(nsm, ConnectivityManager.TYPE_MOBILE, midnight, now)
        )
    }

    /** Mobile data by app in this period, the biggest first. Slow: call it off the main thread. */
    fun apps(context: Context, day: Int): List<AppUse> {
        if (!hasAccess(context)) return emptyList()
        val nsm = context.getSystemService(NetworkStatsManager::class.java) ?: return emptyList()
        val (from, _) = period(day)
        val byUid = HashMap<Int, Long>()
        @Suppress("DEPRECATION")
        val stats: NetworkStats = runCatching { nsm.querySummary(ConnectivityManager.TYPE_MOBILE, null, from, System.currentTimeMillis()) }.getOrNull()
            ?: return emptyList()
        try {
            val b = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(b)
                byUid[b.uid] = (byUid[b.uid] ?: 0L) + b.rxBytes + b.txBytes
            }
        } finally {
            stats.close()
        }
        val pm = context.packageManager
        return byUid.filterValues { it > 0L }.map { (uid, bytes) ->
            when (uid) {
                NetworkStats.Bucket.UID_REMOVED -> AppUse(tr("Removed apps"), null, bytes)
                NetworkStats.Bucket.UID_TETHERING -> AppUse(tr("Hotspot and tethering"), null, bytes)
                Process.SYSTEM_UID, 0 -> AppUse(tr("Android system"), null, bytes)
                else -> {
                    val pkg = runCatching { pm.getPackagesForUid(uid)?.firstOrNull() }.getOrNull()
                    val label = pkg?.let { p -> runCatching { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() }.getOrNull() }
                    AppUse(label ?: pkg ?: tr("Other apps"), pkg, bytes)
                }
            }
        }
            // Several system parts share one label: one row for them
            .groupBy { it.label }
            .map { (label, list) -> AppUse(label, list.first().pkg, list.sumOf { it.bytes }) }
            .sortedByDescending { it.bytes }
    }

    /** "340 MB", "1.2 GB", "15 GB". */
    fun text(bytes: Long): String {
        val mb = bytes / 1_000_000.0
        return when {
            mb < 1 -> "%.0f KB".format(bytes / 1_000.0)
            mb < 1000 -> "%.0f MB".format(mb)
            mb < 10_000 -> "%.1f GB".format(mb / 1000)
            else -> "%.0f GB".format(mb / 1000)
        }
    }
}

package com.winlauncher.app.service

import android.app.Notification
import android.content.ComponentName
import android.os.Build
import android.os.Parcelable
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The newest notification of one app, for the back of its tile. */
data class LatestNote(val title: String, val text: String, val postedAt: Long)

/**
 * What live tiles read from notifications: unread counts and the newest message per app.
 * Filled only while the user has given notification access; nothing leaves the phone.
 */
object NotificationHub {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val _latest = MutableStateFlow<Map<String, LatestNote>>(emptyMap())
    private val _changes = MutableStateFlow(0)

    val counts: StateFlow<Map<String, Int>> = _counts
    val latest: StateFlow<Map<String, LatestNote>> = _latest
    /** Bumped on every change, so the now-playing check can run again. */
    val changes: StateFlow<Int> = _changes

    fun isGranted(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(context, WinNotificationListener::class.java).flattenToString()
        return enabled.split(':').any { it.equals(me, ignoreCase = true) }
    }

    /**
     * Unread messages in one notification: a chat notification (WhatsApp, Messages, Telegram...)
     * holds each unread message; others may carry the app's own badge number; else it counts one.
     */
    internal fun unreadIn(n: Notification): Int {
        val messages = runCatching {
            @Suppress("DEPRECATION")
            val arr = if (Build.VERSION.SDK_INT >= 33) n.extras?.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
            else n.extras?.getParcelableArray(Notification.EXTRA_MESSAGES)
            arr?.size ?: 0
        }.getOrDefault(0)
        return when {
            messages > 0 -> messages
            n.number > 0 -> n.number
            else -> 1
        }
    }

    internal fun update(list: Array<StatusBarNotification>?, ownPackage: String) {
        val counts = HashMap<String, Int>()
        val latest = HashMap<String, LatestNote>()
        // A group's summary sometimes carries the real total ("27 new emails") in its number
        val summaryTotals = HashMap<String, Int>()
        list?.forEach { sbn ->
            if (sbn.packageName == ownPackage || sbn.isOngoing) return@forEach
            val n = sbn.notification ?: return@forEach
            if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
                if (n.number > 0) summaryTotals[sbn.packageName] = (summaryTotals[sbn.packageName] ?: 0) + n.number
                return@forEach
            }
            val extras = n.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            if (title.isEmpty() && text.isEmpty()) return@forEach
            counts[sbn.packageName] = (counts[sbn.packageName] ?: 0) + unreadIn(n)
            val prev = latest[sbn.packageName]
            if (prev == null || sbn.postTime > prev.postedAt) {
                latest[sbn.packageName] = LatestNote(title, text, sbn.postTime)
            }
        }
        summaryTotals.forEach { (pkg, total) -> if (pkg in counts && total > (counts[pkg] ?: 0)) counts[pkg] = total }
        _counts.value = counts
        _latest.value = latest
        _changes.value = _changes.value + 1
    }
}

class WinNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        sync()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = sync()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = sync()

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NotificationHub.update(null, packageName)
    }

    private fun sync() {
        NotificationHub.update(runCatching { activeNotifications }.getOrNull(), packageName)
    }
}

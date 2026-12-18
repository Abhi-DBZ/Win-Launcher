package com.winlauncher.app.service

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import java.util.concurrent.ConcurrentHashMap
import android.os.Parcelable
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The newest notification of one app, for the back of its tile. [full] is the whole message (a
 * long one is cut short in [text]); [canReply] says the app takes an answer from the notification.
 */
data class LatestNote(
    val title: String,
    val text: String,
    val postedAt: Long,
    val key: String = "",
    val full: String = text,
    val canReply: Boolean = false
)

/** A notification's own reply action: the answer goes back through it, so the app need not open. */
private class ReplyAction(val action: Notification.Action, val input: RemoteInput)

/** One notification for the notifications page. Kept in memory only. */
data class NotifItem(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val clearable: Boolean,
    val autoCancel: Boolean,
    val intent: android.app.PendingIntent?,
    /** The app takes an answer from the notification (see [NotificationHub.reply]). */
    val canReply: Boolean = false,
    /** A player's own notification (its song is in the action center's music row). */
    val media: Boolean = false
)

/**
 * What live tiles read from notifications: unread counts and the newest message per app.
 * Filled only while the user has given notification access; nothing leaves the phone.
 */
object NotificationHub {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val _latest = MutableStateFlow<Map<String, LatestNote>>(emptyMap())
    private val _changes = MutableStateFlow(0)
    private val _items = MutableStateFlow<List<NotifItem>>(emptyList())
    /** The listener while it is connected, to dismiss notifications. */
    @Volatile internal var listener: java.lang.ref.WeakReference<WinNotificationListener>? = null

    val counts: StateFlow<Map<String, Int>> = _counts
    val latest: StateFlow<Map<String, LatestNote>> = _latest
    /** Bumped on every change, so the now-playing check can run again. */
    val changes: StateFlow<Int> = _changes
    /** Notifications, newest first, for the notifications page. */
    val items: StateFlow<List<NotifItem>> = _items

    /** Each app's status bar icon (from its newest notification): white by design, used on the lock screen. */
    private val smallIcons = ConcurrentHashMap<String, android.graphics.drawable.Icon>()

    fun smallIcon(pkg: String): android.graphics.drawable.Icon? = smallIcons[pkg]

    /** Reply actions by notification key, refreshed with every change. */
    private val replies = ConcurrentHashMap<String, ReplyAction>()

    fun dismiss(key: String) { runCatching { listener?.get()?.cancelNotification(key) } }

    /**
     * Sends [text] as the answer to notification [key] through the app's own reply action (as the
     * notification shade does), then clears the notification. False when it can no longer be answered.
     */
    fun reply(context: Context, key: String, text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val target = replies[key] ?: return false
        return runCatching {
            val intent = Intent()
            val results = Bundle().apply { putCharSequence(target.input.resultKey, clean) }
            RemoteInput.addResultsToIntent(arrayOf(target.input), intent, results)
            target.action.actionIntent.send(context, 0, intent)
            replies.remove(key)
            dismiss(key)
            true
        }.getOrDefault(false)
    }

    fun dismissAll() { runCatching { listener?.get()?.cancelAllNotifications() } }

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
        val items = ArrayList<NotifItem>()
        val replyActions = HashMap<String, ReplyAction>()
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
            val reply = n.actions?.firstNotNullOfOrNull { a ->
                val input = a.remoteInputs?.firstOrNull { it.allowFreeFormInput }
                if (input != null && a.actionIntent != null) ReplyAction(a, input) else null
            }
            items += NotifItem(
                sbn.key, sbn.packageName, title, text, sbn.postTime, sbn.isClearable,
                (n.flags and Notification.FLAG_AUTO_CANCEL) != 0, n.contentIntent, reply != null,
                media = extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true
            )
            reply?.let { replyActions[sbn.key] = it }
            val prev = latest[sbn.packageName]
            if (prev == null || sbn.postTime > prev.postedAt) {
                val full = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty().ifEmpty { text }
                latest[sbn.packageName] = LatestNote(title, text, sbn.postTime, sbn.key, full, reply != null)
                n.smallIcon?.let { smallIcons[sbn.packageName] = it }
            }
        }
        summaryTotals.forEach { (pkg, total) -> if (pkg in counts && total > (counts[pkg] ?: 0)) counts[pkg] = total }
        replies.clear()
        replies.putAll(replyActions)
        val newItems = items.sortedByDescending { it.postedAt }.take(150)
        // Only a real change wakes the screens (and the now-playing check)
        val changed = counts != _counts.value || latest != _latest.value || newItems != _items.value
        _counts.value = counts
        _latest.value = latest
        _items.value = newItems
        if (changed) _changes.value = _changes.value + 1
    }
}

class WinNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationHub.listener = java.lang.ref.WeakReference(this)
        sync()
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val syncNow = Runnable { sync() }

    // Ongoing notifications (music, downloads, navigation, timers) are left out of tiles anyway, and
    // some update every second: reading every notification again for each of those drained the
    // battery. A burst of changes (a chat posting several messages) is read once, shortly after.
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn?.isOngoing == true) return
        later()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.isOngoing == true) return
        later()
    }

    private fun later() {
        handler.removeCallbacks(syncNow)
        handler.postDelayed(syncNow, 400L)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        handler.removeCallbacks(syncNow)
        NotificationHub.listener = null
        NotificationHub.update(null, packageName)
    }

    private fun sync() {
        NotificationHub.update(runCatching { activeNotifications }.getOrNull(), packageName)
    }
}

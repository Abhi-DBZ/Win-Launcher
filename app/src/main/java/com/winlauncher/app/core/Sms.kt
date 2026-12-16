package com.winlauncher.app.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.provider.ContactsContract
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The launcher's messaging app reads the phone's SMS store and sends through Android, without being the default
 * SMS app (the phone's own messages app keeps that role, its notifications and every incoming message). Android lets
 * only the default app change the store, so "read" and "pinned" are kept here, in the launcher's own preferences.
 */
class SmsRepository(private val context: Context) {
    private val sp = context.getSharedPreferences("sms", Context.MODE_PRIVATE)

    fun canRead(): Boolean = granted(Manifest.permission.READ_SMS)
    fun canSend(): Boolean = granted(Manifest.permission.SEND_SMS)
    fun canSeeSims(): Boolean = granted(Manifest.permission.READ_PHONE_STATE)
    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    /**
     * SMS access is "hard restricted": Android lets an app hold it only once its installer allowed it. Updated by its
     * own updater, the launcher is that installer, so it allows SMS for itself before asking (best effort; a phone
     * that refuses just shows no request, and installing this version once from the downloaded file fixes that).
     */
    @android.annotation.SuppressLint("MissingPermission")
    fun allowRestricted() {
        if (Build.VERSION.SDK_INT < 29) return
        val pm = context.packageManager
        listOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS).forEach { perm ->
            runCatching { pm.addWhitelistedRestrictedPermission(context.packageName, perm, PackageManager.FLAG_PERMISSION_WHITELIST_INSTALLER) }
        }
    }

    /** The phone's default messages app (its tile opens this app when messaging is on). */
    val defaultPackage: String? get() = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()

    // ------------------------------------------------------------------ reading

    /** Every conversation, newest first: one pass over the SMS store, keeping the newest message of each thread. */
    suspend fun threads(contacts: Map<String, PhoneContact>): List<SmsThread> = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext emptyList()
        runCatching {
            val byThread = LinkedHashMap<Long, SmsThread>()
            val unread = HashMap<Long, Int>()
            val seen = seenMap()
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.READ),
                null, null, Telephony.Sms.DATE + " DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val thread = c.getLong(0)
                    val type = c.getInt(4)
                    val date = c.getLong(3)
                    // Unread: an incoming message the phone has not marked read, newer than the last time it was opened here
                    if (type == Telephony.Sms.MESSAGE_TYPE_INBOX && c.getInt(5) == 0 && date > (seen[thread] ?: 0L)) {
                        unread[thread] = (unread[thread] ?: 0) + 1
                    }
                    if (thread in byThread) continue
                    val address = c.getString(1) ?: continue
                    val body = c.getString(2).orEmpty()
                    val who = contacts[numberKey(address)]
                    byThread[thread] = SmsThread(
                        id = thread,
                        address = address,
                        name = who?.name,
                        lookup = who?.lookup,
                        snippet = body,
                        date = date,
                        fromMe = type != Telephony.Sms.MESSAGE_TYPE_INBOX,
                        failed = type == Telephony.Sms.MESSAGE_TYPE_FAILED,
                        unread = 0,
                        kind = SmsKind.Personal
                    )
                }
            }
            val pinned = pinnedThreads()
            byThread.values.map { t ->
                t.copy(unread = unread[t.id] ?: 0, kind = kindOf(t.address, t.snippet), pinned = t.id in pinned)
            }.sortedWith(compareByDescending<SmsThread> { it.pinned }.thenByDescending { it.date })
        }.getOrDefault(emptyList())
    }

    /** One conversation, oldest first (the newest 400 messages). */
    suspend fun messages(threadId: Long): List<SmsItem> = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext emptyList()
        runCatching {
            val out = ArrayList<SmsItem>()
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.SUBSCRIPTION_ID, Telephony.Sms.ADDRESS),
                Telephony.Sms.THREAD_ID + " = ?", arrayOf(threadId.toString()), Telephony.Sms.DATE + " DESC"
            )?.use { c ->
                while (c.moveToNext() && out.size < 400) {
                    out.add(SmsItem(c.getLong(0), c.getString(1).orEmpty(), c.getLong(2), c.getInt(3), c.getInt(4), c.getString(5).orEmpty()))
                }
            }
            out.reverse()
            out
        }.getOrDefault(emptyList())
    }

    /**
     * Messages whose text contains [q], newest first, one per conversation and [limit] at most: for the app list's
     * search. The sender's name comes from contacts when the launcher may read them.
     */
    suspend fun search(q: String, limit: Int = 5): List<SmsHit> = withContext(Dispatchers.IO) {
        if (q.isBlank() || !canRead()) return@withContext emptyList()
        runCatching {
            val out = ArrayList<SmsHit>()
            val threads = HashSet<Long>()
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                Telephony.Sms.BODY + " LIKE ?", arrayOf("%" + q.trim() + "%"), Telephony.Sms.DATE + " DESC"
            )?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    if (!threads.add(c.getLong(0))) continue
                    val address = c.getString(1) ?: continue
                    out.add(SmsHit(c.getLong(0), address, nameFor(address), c.getString(2).orEmpty(), c.getLong(3)))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun nameFor(address: String): String? {
        if (!granted(Manifest.permission.READ_CONTACTS)) return null
        return runCatching {
            context.contentResolver.query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
    }

    /** Calls [onChange] whenever the SMS store changes, until the returned function is called. Only while a screen shows it. */
    fun watch(onChange: () -> Unit): () -> Unit {
        if (!canRead()) return {}
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = onChange()
        }
        runCatching { context.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer) }
        return { runCatching { context.contentResolver.unregisterContentObserver(observer) } }
    }

    // ------------------------------------------------------------------ sending

    /** The phone's active SIMs (empty without phone-state access, or with one SIM there is nothing to pick). */
    fun sims(): List<Sim> {
        if (!canSeeSims()) return emptyList()
        return runCatching {
            @Suppress("MissingPermission")
            val list = context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty()
            list.sortedBy { it.simSlotIndex }.map { Sim(it.subscriptionId, it.simSlotIndex + 1, it.displayName?.toString().orEmpty()) }
        }.getOrDefault(emptyList())
    }

    /** The SIM Android sends SMS from by default, or -1 ("ask every time", or not known). */
    fun defaultSmsSim(): Int = runCatching { SubscriptionManager.getDefaultSmsSubscriptionId() }.getOrDefault(-1)

    /**
     * Sends [text] to [address], split into parts when long. Android itself saves the sent message (and marks it sent
     * or failed) because the launcher is not the default SMS app. Returns null when handed over, else why not.
     */
    fun send(address: String, text: String, subId: Int): String? {
        if (!canSend()) return tr("Allow sending SMS first.")
        return runCatching {
            val manager: SmsManager = if (Build.VERSION.SDK_INT >= 31) {
                val base = context.getSystemService(SmsManager::class.java)
                if (subId >= 0) base.createForSubscriptionId(subId) else base
            } else {
                @Suppress("DEPRECATION")
                if (subId >= 0) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
            }
            val parts = manager.divideMessage(text)
            if (parts.size <= 1) manager.sendTextMessage(address, null, text, null, null)
            else manager.sendMultipartTextMessage(address, null, parts, null, null)
            null
        }.getOrElse { it.message ?: tr("The message could not be sent.") }
    }

    // ------------------------------------------------------------------ kept by the launcher

    private fun seenMap(): Map<Long, Long> =
        sp.getStringSet("seen", emptySet()).orEmpty().mapNotNull { s ->
            val (t, ms) = s.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            (t.toLongOrNull() ?: return@mapNotNull null) to (ms.toLongOrNull() ?: 0L)
        }.toMap()

    /** The conversation was opened: its messages so far count as read here. */
    fun markSeen(threadId: Long, upTo: Long) {
        val map = seenMap().toMutableMap()
        if ((map[threadId] ?: 0L) >= upTo) return
        map[threadId] = upTo
        sp.edit().putStringSet("seen", map.map { "${it.key}:${it.value}" }.toSet()).apply()
    }

    fun pinnedThreads(): Set<Long> = sp.getStringSet("pinned", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    fun setPinned(threadId: Long, on: Boolean) {
        val now = pinnedThreads().let { if (on) it + threadId else it - threadId }
        sp.edit().putStringSet("pinned", now.map { it.toString() }.toSet()).apply()
    }

    /** What was typed but not sent, per conversation (by number). */
    fun draft(address: String): String = sp.getString("draft:" + numberKey(address), "").orEmpty()

    fun setDraft(address: String, text: String) {
        val key = "draft:" + numberKey(address)
        if (text.isBlank()) sp.edit().remove(key).apply() else sp.edit().putString(key, text).apply()
    }

    fun hasDraft(address: String): Boolean = sp.contains("draft:" + numberKey(address))

    companion object {
        /** Same number, whatever the prefix: the last 9 digits (+91 98... and 098... are one). Senders with letters stay as they are. */
        fun numberKey(address: String): String {
            val digits = address.filter(Char::isDigit)
            return if (address.any(Char::isLetter) || digits.length < 6) address.lowercase() else digits.takeLast(9)
        }

        /** A sender that can take a reply: a phone number, not a short business name like "VM-YOURBK". */
        fun canReply(address: String): Boolean = address.none(Char::isLetter) && address.count(Char::isDigit) >= 6

        private val CODE_WORDS = Regex("(?i)\\b(otp|one[ -]time|code|passcode|password|pin|verification|verify)\\b")
        private val CODE = Regex("(?<![\\d.,])(\\d{4,8})(?![\\d.,])")
        private val MONEY = Regex("(?i)(\\b(debited|credited|a/c|acct|account|upi|txn|transaction|balance|spent|withdrawn|refund|emi|bill|paid|payment)\\b|\\b(rs\\.?|inr)\\s?\\d)")

        /** The one-time code in a message, if it reads like one ("482913 is your OTP..."). */
        fun codeIn(body: String): String? {
            if (!CODE_WORDS.containsMatchIn(body)) return null
            return CODE.findAll(body).map { it.groupValues[1] }.firstOrNull { !(it.length == 4 && it.startsWith("19") || it.length == 4 && it.startsWith("20")) }
        }

        /** Which section a conversation goes in, from who sent it and what its newest message says. */
        fun kindOf(address: String, newest: String): SmsKind = when {
            canReply(address) -> SmsKind.Personal
            codeIn(newest) != null -> SmsKind.Otp
            MONEY.containsMatchIn(newest) -> SmsKind.Transaction
            else -> SmsKind.Offer
        }
    }
}

enum class SmsKind { Personal, Transaction, Otp, Offer }

data class SmsThread(
    val id: Long,
    val address: String,
    val name: String?,
    val lookup: String?,
    val snippet: String,
    val date: Long,
    val fromMe: Boolean,
    val failed: Boolean,
    val unread: Int,
    val kind: SmsKind,
    val pinned: Boolean = false
) {
    val title: String get() = name ?: address
}

/** One message. [type] is the SMS store's: 1 received, 2 sent, 4 sending, 5 failed, 6 waiting. */
data class SmsItem(val id: Long, val body: String, val date: Long, val type: Int, val subId: Int, val address: String) {
    val fromMe: Boolean get() = type != Telephony.Sms.MESSAGE_TYPE_INBOX
    val failed: Boolean get() = type == Telephony.Sms.MESSAGE_TYPE_FAILED
    val pending: Boolean get() = type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || type == Telephony.Sms.MESSAGE_TYPE_QUEUED
}

data class Sim(val subId: Int, val slot: Int, val name: String)

/** A message the app list's search found: its conversation, who it is with and its text. */
data class SmsHit(val threadId: Long, val address: String, val name: String?, val body: String, val date: Long) {
    val title: String get() = name ?: address
}

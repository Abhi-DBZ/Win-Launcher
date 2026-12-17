package com.winlauncher.app.core

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.service.media.MediaBrowserService
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

/**
 * The library of a music app that shares it with other apps, as apps made for Android Auto do:
 * its playlists, mixes and search, shown on Win Launcher's music page. The app does the signing in and the
 * streaming; Win Launcher only lists what it offers and asks it to play. Connected only while the music page
 * is open. Apps that let only Android Auto in refuse, and [status] says so.
 */
class MusicLibrary(context: Context) {
    data class Source(val pkg: String, val cls: String, val label: String)
    data class Entry(val id: String, val title: String, val subtitle: String, val art: Uri?, val folder: Boolean, val playable: Boolean)
    enum class Status { None, Connecting, Ready, Refused }

    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var browser: MediaBrowser? = null
    /** The apps of the last [connect], in the order they are asked. */
    private var tried: List<Source> = emptyList()
    private var attempt = 0

    /** The connected app's player: its song and queue, also while it is not playing. */
    var player by mutableStateOf<MediaController?>(null)
        private set

    var source by mutableStateOf<Source?>(null)
        private set
    var status by mutableStateOf(Status.None)
        private set
    var root by mutableStateOf<String?>(null)
        private set

    /** Every installed app that offers its library, by name. Parts of Android that do (Bluetooth) have no app to open and are left out. */
    fun sources(): List<Source> {
        val pm = app.packageManager
        return runCatching { pm.queryIntentServices(Intent(MediaBrowserService.SERVICE_INTERFACE), 0) }.getOrDefault(emptyList())
            .mapNotNull { it.serviceInfo }
            .filter { it.packageName != app.packageName && pm.getLaunchIntentForPackage(it.packageName) != null }
            .distinctBy { it.packageName }
            .map { s -> Source(s.packageName, s.name, runCatching { pm.getApplicationLabel(s.applicationInfo).toString() }.getOrDefault(s.packageName)) }
            .sortedBy { it.label.lowercase() }
    }

    /**
     * Connects to [pick] (a package). With "" it starts with [last], the player used last, and goes on to the next
     * app when one lets no one in. Connecting starts the player quietly in the background, so one that keeps its
     * last song and queue has them ready in [player] without being opened.
     */
    fun connect(pick: String, last: String? = null) {
        val all = sources()
        val order = all.firstOrNull { it.pkg == pick }?.let { listOf(it) } ?: all.sortedByDescending { it.pkg == last }
        val open = source
        if (open != null && (status == Status.Ready || status == Status.Connecting) && order == tried) return
        disconnect()
        tried = order
        if (order.isEmpty()) { source = null; return }
        tryAt(0)
    }

    private fun tryAt(i: Int) {
        val s = tried.getOrNull(i) ?: run {
            // No one lets Win Launcher in: the message names the first one
            source = tried.firstOrNull()
            status = Status.Refused
            return
        }
        source = s
        status = Status.Connecting
        val turn = ++attempt
        fun next() {
            if (turn != attempt) return
            browser?.let { runCatching { it.disconnect() } }
            browser = null
            tryAt(i + 1)
        }
        val b = MediaBrowser(app, ComponentName(s.pkg, s.cls), object : MediaBrowser.ConnectionCallback() {
            override fun onConnected() {
                val br = browser
                if (turn != attempt || br == null) return
                player = runCatching { MediaController(app, br.sessionToken) }.getOrNull()
                root = br.root
                status = Status.Ready
            }
            override fun onConnectionFailed() = next()
            override fun onConnectionSuspended() {
                if (turn == attempt) { player = null; status = Status.Refused }
            }
        }, null)
        browser = b
        if (runCatching { b.connect() }.isFailure) { next(); return }
        // An app that never answers counts as a no
        main.postDelayed({ if (turn == attempt && status == Status.Connecting) next() }, 6000L)
    }

    fun disconnect() {
        attempt++
        browser?.let { runCatching { it.disconnect() } }
        browser = null
        player = null
        root = null
        status = Status.None
    }

    /** Asks the app to go on with its last song or queue. */
    fun resume(): Boolean {
        val c = player ?: return false
        return runCatching { c.transportControls.play() }.isSuccess
    }

    /** What is inside a folder; empty when it cannot be read. */
    suspend fun children(id: String): List<Entry> = suspendCancellableCoroutine { cont ->
        val b = browser?.takeIf { it.isConnected }
        if (b == null) { cont.resume(emptyList()); return@suspendCancellableCoroutine }
        val cb = object : MediaBrowser.SubscriptionCallback() {
            override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) {
                runCatching { b.unsubscribe(parentId, this) }
                if (cont.isActive) cont.resume(children.map(::entry))
            }
            override fun onError(parentId: String) {
                runCatching { b.unsubscribe(parentId, this) }
                if (cont.isActive) cont.resume(emptyList())
            }
        }
        if (runCatching { b.subscribe(id, cb) }.isFailure) { cont.resume(emptyList()); return@suspendCancellableCoroutine }
        cont.invokeOnCancellation { main.post { runCatching { b.unsubscribe(id, cb) } } }
    }

    /** Asks the app to find and play [query] (a song, artist or album), as a car's voice search does. */
    fun playSearch(query: String): Boolean {
        val c = player ?: return false
        return runCatching { c.transportControls.playFromSearch(query, android.os.Bundle()) }.isSuccess
    }

    /** Asks the app to play it; the app keeps playing with the screen off, as it does for a car. */
    fun play(e: Entry): Boolean {
        val c = player ?: return false
        return runCatching { c.transportControls.playFromMediaId(e.id, null) }.isSuccess
    }

    private fun entry(m: MediaBrowser.MediaItem) = Entry(
        id = m.mediaId ?: "",
        title = m.description.title?.toString().orEmpty(),
        subtitle = m.description.subtitle?.toString().orEmpty(),
        art = m.description.iconUri,
        folder = m.isBrowsable,
        playable = m.isPlayable
    )

    /** A cover, scaled to about [px] wide; kept for the next time it shows. */
    suspend fun art(uri: Uri, px: Int): ImageBitmap? {
        val key = uri.toString()
        covers.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes = when (uri.scheme) {
                    "http", "https" -> (URL(key).openConnection() as HttpURLConnection).run {
                        connectTimeout = 8000; readTimeout = 8000
                        try { inputStream.use { it.readBytes() } } finally { disconnect() }
                    }
                    else -> app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } ?: return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= px) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?.asImageBitmap()?.also { covers.put(key, it) }
            }.getOrNull()
        }
    }

    companion object {
        private val covers = LruCache<String, ImageBitmap>(80)
    }
}

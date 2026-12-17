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
 * The library of a music app that shares it with other apps, as apps made for Android Auto do (Prism, for one):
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
    private var controller: MediaController? = null

    var source by mutableStateOf<Source?>(null)
        private set
    var status by mutableStateOf(Status.None)
        private set
    var root by mutableStateOf<String?>(null)
        private set

    /** Every installed app that offers its library, by name. */
    fun sources(): List<Source> {
        val pm = app.packageManager
        return runCatching { pm.queryIntentServices(Intent(MediaBrowserService.SERVICE_INTERFACE), 0) }.getOrDefault(emptyList())
            .mapNotNull { it.serviceInfo }
            .filter { it.packageName != app.packageName }
            .distinctBy { it.packageName }
            .map { s -> Source(s.packageName, s.name, runCatching { pm.getApplicationLabel(s.applicationInfo).toString() }.getOrDefault(s.packageName)) }
            .sortedBy { it.label.lowercase() }
    }

    /** Connects to [pick] (a package), or with "" to Prism when it is installed, else the first app that offers a library. */
    fun connect(pick: String) {
        val all = sources()
        val s = all.firstOrNull { it.pkg == pick } ?: all.firstOrNull { it.pkg == PRISM } ?: all.firstOrNull()
        if (s != null && s == source && (status == Status.Ready || status == Status.Connecting)) return
        disconnect()
        source = s
        if (s == null) { status = Status.None; return }
        status = Status.Connecting
        val b = MediaBrowser(app, ComponentName(s.pkg, s.cls), object : MediaBrowser.ConnectionCallback() {
            override fun onConnected() {
                val br = browser ?: return
                controller = runCatching { MediaController(app, br.sessionToken) }.getOrNull()
                root = br.root
                status = Status.Ready
            }
            override fun onConnectionFailed() { status = Status.Refused }
            override fun onConnectionSuspended() { controller = null; status = Status.Refused }
        }, null)
        browser = b
        if (runCatching { b.connect() }.isFailure) status = Status.Refused
    }

    fun disconnect() {
        browser?.let { runCatching { it.disconnect() } }
        browser = null
        controller = null
        root = null
        status = Status.None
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

    suspend fun search(query: String): List<Entry> = suspendCancellableCoroutine { cont ->
        val b = browser?.takeIf { it.isConnected }
        if (b == null) { cont.resume(emptyList()); return@suspendCancellableCoroutine }
        val cb = object : MediaBrowser.SearchCallback() {
            override fun onSearchResult(q: String, extras: android.os.Bundle?, items: MutableList<MediaBrowser.MediaItem>) {
                if (cont.isActive) cont.resume(items.map(::entry))
            }
            override fun onError(q: String, extras: android.os.Bundle?) {
                if (cont.isActive) cont.resume(emptyList())
            }
        }
        if (runCatching { b.search(query, null, cb) }.isFailure && cont.isActive) cont.resume(emptyList())
    }

    /** Asks the app to play it; the app keeps playing with the screen off, as it does for a car. */
    fun play(e: Entry): Boolean {
        val c = controller ?: return false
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
        const val PRISM = "com.prism.music"
        const val PRISM_URL = "https://github.com/Yigder/Prism/releases/latest"
        private val covers = LruCache<String, ImageBitmap>(80)
    }
}

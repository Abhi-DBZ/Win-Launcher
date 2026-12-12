package com.winlauncher.app.core

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.winlauncher.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** [assetApiUrl]: the APK through GitHub's API, the way to download it from a private repository with a key. */
data class ReleaseInfo(val version: String, val notes: String, val apkUrl: String, val apkSize: Long, val pageUrl: String, val assetApiUrl: String = "")

/**
 * Idle -> Checking -> UpToDate | Available -> Downloading -> Downloaded -> Installing -> (app restarts).
 * Android's install prompt only ever appears after the user taps Install.
 */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val done: Long = 0L, val total: Long = 0L) : UpdateState {
        val progress: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    }
    data class Downloaded(val release: ReleaseInfo, val note: String? = null) : UpdateState
    data class Installing(val release: ReleaseInfo) : UpdateState
    data class Error(val message: String, val release: ReleaseInfo? = null) : UpdateState
}

val UpdateState.release: ReleaseInfo?
    get() = when (this) {
        is UpdateState.Available -> release
        is UpdateState.Downloading -> release
        is UpdateState.Downloaded -> release
        is UpdateState.Installing -> release
        is UpdateState.Error -> release
        else -> null
    }

/** Checks GitHub for a newer release of Win Launcher, downloads it and hands it to Android's installer. */
class Updater(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state
    private var job: Job? = null
    @Volatile internal var promptShown = false
    private val dir: File get() = File(context.cacheDir, "update")
    private val prefs get() = context.getSharedPreferences("win_updater", Context.MODE_PRIVATE)

    val hasUpdate: Boolean get() = _state.value.let { it is UpdateState.Available || it is UpdateState.Downloaded }

    /**
     * GitHub access key (a fine-grained token that can read the repository), for updates while the
     * repository is private. Kept in this app's own storage only; not in backups.
     */
    private val _hasKey = MutableStateFlow(!prefs.getString(KEY_TOKEN, null).isNullOrBlank())
    val hasKey: StateFlow<Boolean> = _hasKey
    private val token: String? get() = prefs.getString(KEY_TOKEN, null)?.trim()?.takeIf { it.isNotEmpty() }

    /** Saves (or with null/blank, forgets) the access key, then looks for an update with it. */
    fun setKey(key: String?) {
        val clean = key?.trim()?.takeIf { it.isNotEmpty() }
        prefs.edit().apply { if (clean == null) remove(KEY_TOKEN) else putString(KEY_TOKEN, clean) }.apply()
        _hasKey.value = clean != null
        if (job?.isActive != true && _state.value !is UpdateState.Installing) {
            _state.value = UpdateState.Idle
            if (clean != null) check()
        }
    }

    /** Download a new version by itself when one is found and the phone is on Wi-Fi. */
    private val _autoWifi = MutableStateFlow(prefs.getBoolean(KEY_AUTO_WIFI, false))
    val autoWifi: StateFlow<Boolean> = _autoWifi
    fun setAutoWifi(on: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_WIFI, on).apply()
        _autoWifi.value = on
        (_state.value as? UpdateState.Available)?.let { if (on && unmetered()) download(it.release) }
    }

    private fun unmetered(): Boolean = runCatching {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    }.getOrDefault(false)

    private fun HttpURLConnection.auth() { token?.let { setRequestProperty("Authorization", "Bearer $it") } }

    init {
        active = this
        scope.launch(Dispatchers.IO) {
            dir.listFiles()?.forEach { f ->
                val v = f.name.removePrefix("WinLauncher-").substringBefore(".apk")
                if (f.name.endsWith(".part") || !isNewer(v, BuildConfig.VERSION_NAME)) f.delete()
            }
        }
    }

    /** At most once every 20 hours, quietly: a failure leaves nothing behind. */
    fun dailyCheck(enabled: Boolean) {
        if (!enabled) return
        val s = _state.value
        if (s !is UpdateState.Idle && s !is UpdateState.UpToDate && s !is UpdateState.Error) return
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("last_check", 0L) in 0 until 20L * 3600_000L) return
        prefs.edit().putLong("last_check", now).apply()
        check(silent = true)
    }

    fun check(silent: Boolean = false) {
        val before = _state.value
        if (before is UpdateState.Checking || before is UpdateState.Downloading || before is UpdateState.Installing) return
        _state.value = UpdateState.Checking
        scope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { latest() } }
            _state.value = result.fold(
                onSuccess = { r ->
                    when {
                        r == null || !isNewer(r.version, BuildConfig.VERSION_NAME) -> UpdateState.UpToDate
                        complete(r) != null -> UpdateState.Downloaded(r)
                        else -> UpdateState.Available(r)
                    }
                },
                onFailure = { e -> if (silent) before else UpdateState.Error(e.message ?: "No connection") }
            )
            (_state.value as? UpdateState.Available)?.let { if (_autoWifi.value && unmetered()) download(it.release) }
        }
    }

    fun download(r: ReleaseInfo) {
        if (job?.isActive == true) return
        if (complete(r) != null) { _state.value = UpdateState.Downloaded(r); return }
        _state.value = UpdateState.Downloading(r)
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) { fetchApk(r) }
                _state.value = UpdateState.Downloaded(r)
            } catch (e: CancellationException) {
                _state.value = UpdateState.Available(r)
                throw e
            } catch (e: Exception) {
                _state.value = UpdateState.Error("Download failed: ${e.message ?: "network error"}", r)
            }
        }
    }

    fun cancel() {
        val r = (_state.value as? UpdateState.Downloading)?.release ?: return
        job?.cancel()
        job = null
        part(r).delete()
        _state.value = UpdateState.Available(r)
    }

    fun install(r: ReleaseInfo) {
        val file = complete(r) ?: return download(r)
        if (!context.packageManager.canRequestPackageInstalls()) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            _state.value = UpdateState.Downloaded(r, "Allow Win Launcher to install apps, then come back and tap Install.")
            return
        }
        promptShown = false
        _state.value = UpdateState.Installing(r)
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { commit(file) } }
                .onFailure { _state.value = UpdateState.Error("Couldn't start the installer: ${it.message}", r) }
        }
    }

    /** Back in the launcher after Android's prompt was shown: if we are still running, it was closed. */
    fun onResumed() {
        val s = _state.value
        if (s !is UpdateState.Installing || !promptShown) return
        scope.launch {
            delay(2500)
            val now = _state.value
            if (now is UpdateState.Installing && promptShown) {
                promptShown = false
                _state.value = UpdateState.Downloaded(s.release, "Install not finished? Tap Install to try again.")
            }
        }
    }

    internal fun feedback(message: String?, cancelled: Boolean = false) {
        val r = _state.value.release
        promptShown = false
        when {
            message == null -> Unit
            cancelled && r != null && complete(r) != null -> _state.value = UpdateState.Downloaded(r, message)
            else -> _state.value = UpdateState.Error(message, r)
        }
    }

    /** The newest [n] releases' versions and notes, newest first (for "what changed lately"). */
    suspend fun recentReleases(n: Int = 3): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val conn = URL("https://api.github.com/repos/$REPO/releases?per_page=$n").openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "WinLauncher-Android")
        conn.auth()
        try {
            when (val code = runCatching { conn.responseCode }.getOrElse { error("No connection to GitHub. Try again when you are online.") }) {
                200 -> Unit
                404 -> error(if (token == null) "Can't see the releases: the repository is private. Add a GitHub access key below." else "Can't see the releases with this key.")
                401 -> error("GitHub refused the access key. Add a new one below.")
                else -> error("GitHub answered $code. Try again later.")
            }
            val arr = org.json.JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
            (0 until arr.length()).map { arr.getJSONObject(it) }
                .filter { !it.optBoolean("draft") }
                .map { it.optString("tag_name").removePrefix("v") to it.optString("body") }
                .take(n)
        } finally {
            conn.disconnect()
        }
    }

    private fun latest(): ReleaseInfo? = fetchLatest(token)

    private suspend fun fetchApk(r: ReleaseInfo) {
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val part = part(r)
        val conn = openApk(r)
        try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: r.apkSize
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastEmit = 0L
                    while (true) {
                        currentCoroutineContextEnsureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val t = SystemClock.uptimeMillis()
                        if (t - lastEmit > 200) {
                            lastEmit = t
                            val d = done
                            withContext(Dispatchers.Main) { _state.value = UpdateState.Downloading(r, d, total) }
                        }
                    }
                    if (total > 0 && done != total) error("incomplete download")
                }
            }
        } finally {
            conn.disconnect()
        }
        if (!part.renameTo(apk(r))) error("couldn't save the update")
    }

    /**
     * With a key: the asset through the API (Accept octet-stream + the key). GitHub answers with a
     * redirect to a short-lived download link, which is opened without the key (the storage host
     * refuses requests that carry one). Without a key: the public download link.
     */
    private fun openApk(r: ReleaseInfo): HttpURLConnection {
        fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "WinLauncher-Android")
        }
        if (token == null || r.assetApiUrl.isBlank()) return open(r.apkUrl).apply { instanceFollowRedirects = true }
        val api = open(r.assetApiUrl).apply {
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/octet-stream")
            auth()
        }
        val code = api.responseCode
        if (code in 300..399) {
            val to = api.getHeaderField("Location") ?: error("no download link")
            api.disconnect()
            return open(to).apply { instanceFollowRedirects = true }
        }
        if (code == 401 || code == 404) { api.disconnect(); error("the access key can't download it") }
        return api
    }

    private suspend fun currentCoroutineContextEnsureActive() = kotlinx.coroutines.currentCoroutineContext().ensureActive()

    private fun complete(r: ReleaseInfo): File? {
        val f = apk(r)
        if (!f.isFile || f.length() <= 0L) return null
        if (r.apkSize > 0 && f.length() != r.apkSize) return null
        return f
    }

    private fun commit(file: File) {
        val installer = context.packageManager.packageInstaller
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        installer.openSession(id).use { session ->
            session.openWrite("win_update.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val sender = PendingIntent.getBroadcast(context, id, Intent(context, UpdateReceiver::class.java), flags).intentSender
            session.commit(sender)
        }
    }

    private fun apk(r: ReleaseInfo) = File(dir, "WinLauncher-${r.version}.apk")
    private fun part(r: ReleaseInfo) = File(dir, "WinLauncher-${r.version}.apk.part")

    companion object {
        const val REPO = "Abhi-DBZ/Win-Launcher"
        private const val KEY_TOKEN = "github_token"
        private const val KEY_AUTO_WIFI = "auto_wifi"
        @Volatile var foreground = false
        @Volatile internal var active: Updater? = null
        const val PREFS = "win_updater"

        /** The newest release on GitHub, read with the access key if there is one. Throws on a failure. */
        fun fetchLatest(token: String?): ReleaseInfo? {
            val conn = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "WinLauncher-Android")
            token?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
            try {
                when (val code = conn.responseCode) {
                    200 -> Unit
                    // GitHub answers 404 for a private repository as well as a missing one
                    404 -> error(
                        if (token == null) "Can't see the releases: the repository is private. Add a GitHub access key below."
                        else "Can't see the releases with this key. Check that it can read Win-Launcher (Contents: read-only)."
                    )
                    401 -> error("GitHub refused the access key. It may be mistyped or expired: add a new one below.")
                    403 -> error("GitHub said no (too many checks, or the key lacks access). Try again later.")
                    else -> error("GitHub answered $code")
                }
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val assets = json.optJSONArray("assets") ?: return null
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") }
                    ?: return null
                return ReleaseInfo(
                    version = json.optString("tag_name").removePrefix("v"),
                    notes = json.optString("body"),
                    apkUrl = apk.getString("browser_download_url"),
                    apkSize = apk.optLong("size", 0L),
                    pageUrl = json.optString("html_url", "https://github.com/$REPO/releases"),
                    assetApiUrl = apk.optString("url")
                )
            } finally {
                conn.disconnect()
            }
        }

        /** The same, with the key saved in the updater's settings (for the background check). */
        fun fetchLatest(context: Context): ReleaseInfo? = fetchLatest(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TOKEN, null)?.trim()?.takeIf { it.isNotEmpty() }
        )


        fun isNewer(remote: String, local: String): Boolean {
            fun parts(v: String) = v.split('.', '-').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val a = parts(remote)
            val b = parts(local)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}

/** Android's answers about the install session. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val u = Updater.active
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (Updater.foreground) {
                    runCatching { context.startActivity(confirm) }
                        .onSuccess { u?.promptShown = true }
                        .onFailure { u?.feedback("Couldn't open Android's installer. Tap Install to try again.", cancelled = true) }
                } else {
                    u?.feedback("Open Win Settings > updates and tap Install to finish.", cancelled = true)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> u?.feedback(null)
            PackageInstaller.STATUS_FAILURE_ABORTED -> u?.feedback("Install cancelled. Tap Install to try again.", cancelled = true)
            PackageInstaller.STATUS_FAILURE_CONFLICT -> u?.feedback("This update is signed with a different key than the installed app.")
            PackageInstaller.STATUS_FAILURE_STORAGE -> u?.feedback("Not enough storage to install the update.")
            else -> u?.feedback("Install failed ($status): ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "unknown error"}")
        }
    }
}

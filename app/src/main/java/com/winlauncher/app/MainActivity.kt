package com.winlauncher.app

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.winlauncher.app.core.AppItem
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.data.BATTERY_TILE
import com.winlauncher.app.data.Background
import com.winlauncher.app.data.CLOCK_TILE
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.Prefs
import com.winlauncher.app.service.NotificationHub
import com.winlauncher.app.ui.LauncherActions
import com.winlauncher.app.ui.LauncherRoot
import com.winlauncher.app.ui.TileModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

class MainActivity : ComponentActivity(), LauncherActions {
    private lateinit var state: LauncherState
    private lateinit var repo: AppRepository
    private lateinit var live: LiveInfo
    private val photoFile by lazy { File(filesDir, "start_photo.jpg") }

    private val photoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) savePhoto(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = LauncherState(Prefs(this))
        repo = AppRepository(this)
        live = LiveInfo(this)
        setDarkBars(state.background != Background.Light)

        repo.refresh()
        lifecycleScope.launch {
            repo.apps.first { it.isNotEmpty() }
            if (!state.seeded) state.seed(repo.defaultLayout())
        }
        lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                if (photoFile.exists()) runCatching { BitmapFactory.decodeFile(photoFile.path) }.getOrNull() else null
            }
            if (bmp != null) state.photo = bmp.asImageBitmap()
            else if (state.background == Background.Photo) state.background = Background.Dark
        }
        // A new or removed notification may mean a song started or stopped
        lifecycleScope.launch { NotificationHub.changes.collect { live.refreshMedia() } }

        setContent { LauncherRoot(state, repo, live, this) }
    }

    override fun onStart() {
        super.onStart()
        live.start()
    }

    override fun onStop() {
        live.stop()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        state.isDefaultHome = isDefaultHome()
        state.notificationAccess = NotificationHub.isGranted(this)
        live.refresh()
        state.resumeSignal++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home pressed while Start is already on screen
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) state.homeSignal++
    }

    private fun isDefaultHome(): Boolean {
        val ri = runCatching {
            packageManager.resolveActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY
            )
        }.getOrNull()
        return ri?.activityInfo?.packageName == packageName
    }

    // LauncherActions

    override val version: String get() = BuildConfig.VERSION_NAME

    override fun openTile(m: TileModel): Boolean {
        m.app?.let { app ->
            return runCatching { repo.launch(app, repo.launchOptions()); true }.getOrDefault(false)
        }
        return when (m.tile.key) {
            CLOCK_TILE -> repo.openIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            BATTERY_TILE -> repo.openIntent(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) ||
                repo.openIntent(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
            else -> false
        }
    }

    override fun openApp(app: AppItem) {
        runCatching { repo.launch(app, repo.launchOptions()) }
    }

    override fun pickPhoto() {
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    override fun openNotificationAccess() {
        val detail = if (Build.VERSION.SDK_INT >= 30) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                android.content.ComponentName(this, com.winlauncher.app.service.WinNotificationListener::class.java).flattenToString()
            )
        } else null
        if (detail == null || !repo.openIntent(detail)) repo.openIntent(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    override fun openHomeSettings() {
        if (!repo.openIntent(Intent(Settings.ACTION_HOME_SETTINGS))) repo.openIntent(Intent(Settings.ACTION_SETTINGS))
    }

    override fun openUrl(url: String) {
        repo.openIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    override fun setDarkBars(dark: Boolean) {
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    /** Copies the picked photo into the app, scaled to about screen size, then uses it for Start. */
    private fun savePhoto(uri: Uri) {
        lifecycleScope.launch {
            val dm = resources.displayMetrics
            val target = max(dm.widthPixels, dm.heightPixels)
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    val decoded = decode(uri, target) ?: return@runCatching null
                    photoFile.outputStream().use { decoded.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    decoded
                }.getOrNull()
            }
            if (bmp != null) {
                state.photo = bmp.asImageBitmap()
                state.background = Background.Photo
            }
        }
    }

    private fun decode(uri: Uri, target: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder also turns camera photos the right way up
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = min(1f, target / max(w, h).toFloat())
                decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
}

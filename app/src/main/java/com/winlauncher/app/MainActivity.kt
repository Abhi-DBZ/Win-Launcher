package com.winlauncher.app

import android.Manifest
import android.app.SearchManager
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
import com.winlauncher.app.core.WeatherRepository
import com.winlauncher.app.data.PHOTOS_TILE
import com.winlauncher.app.data.STEPS_TILE
import com.winlauncher.app.data.STORAGE_TILE
import com.winlauncher.app.data.WEATHER_TILE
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

private const val MAX_TILE_PHOTOS = 10

class MainActivity : ComponentActivity(), LauncherActions {
    private lateinit var state: LauncherState
    private lateinit var repo: AppRepository
    private lateinit var live: LiveInfo
    private lateinit var weather: WeatherRepository
    private val photoFile by lazy { File(filesDir, "start_photo.jpg") }
    private val tilePhotoDir by lazy { File(filesDir, "tile_photos") }

    private val photoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) savePhoto(uri)
    }
    private val tilePhotoPicker = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_TILE_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) saveTilePhotos(uris)
    }
    private var pendingPermission: String? = null
    private val permissionAsk = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val asked = pendingPermission
        pendingPermission = null
        live.refresh()
        if (asked == Manifest.permission.ACCESS_COARSE_LOCATION) {
            if (granted) {
                lifecycleScope.launch { weather.refresh(force = true) }
            } else {
                weather.useLocation = false
            }
        }
        state.resumeSignal++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = LauncherState(Prefs(this))
        repo = AppRepository(this)
        live = LiveInfo(this)
        weather = WeatherRepository(this)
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
        lifecycleScope.launch { state.tilePhotos = withContext(Dispatchers.IO) { loadTilePhotos() } }
        // A new or removed notification may mean a song started or stopped
        lifecycleScope.launch { NotificationHub.changes.collect { live.refreshMedia() } }

        setContent { LauncherRoot(state, repo, live, weather, this) }
    }

    override fun onStart() {
        super.onStart()
        state.visible = true
        live.start()
    }

    override fun onStop() {
        state.visible = false
        live.stop()
        super.onStop()
    }

    override fun onPause() {
        state.leftAfterLaunch = true
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        state.isDefaultHome = isDefaultHome()
        state.notificationAccess = NotificationHub.isGranted(this)
        live.refresh()
        if (state.isPinned(WEATHER_TILE)) lifecycleScope.launch { weather.refresh() }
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

    override fun tapInPlace(m: TileModel): Boolean = when (m.tile.key) {
        WEATHER_TILE -> if (!weather.hasPlace) { state.personaliseOpen = true; true } else false
        STEPS_TILE -> {
            if (!live.hasStepPermission()) requestPermission(Manifest.permission.ACTIVITY_RECOGNITION)
            true
        }
        PHOTOS_TILE -> if (state.tilePhotos.isEmpty()) { pickTilePhotos(); true } else false
        else -> false
    }

    override fun openTile(m: TileModel): Boolean {
        m.app?.let { app ->
            return runCatching { repo.launch(app, repo.launchOptions()); true }.getOrDefault(false)
        }
        return when (m.tile.key) {
            CLOCK_TILE -> repo.openIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            // The Battery page of Settings; battery saver settings, then Settings itself, if a phone lacks it
            BATTERY_TILE -> repo.openIntent(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) ||
                repo.openIntent(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) ||
                repo.openIntent(Intent(Settings.ACTION_SETTINGS))
            STORAGE_TILE -> repo.openIntent(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
            WEATHER_TILE -> {
                val q = "weather " + (weather.weather?.place ?: weather.cityName).orEmpty()
                repo.openIntent(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q.trim())) ||
                    repo.openIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q.trim()))))
            }
            PHOTOS_TILE -> repo.openIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY))
            else -> false
        }
    }

    override fun openApp(app: AppItem) {
        runCatching { repo.launch(app, repo.launchOptions()) }
    }

    override fun pickTilePhotos() {
        tilePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    override fun requestPermission(permission: String) {
        pendingPermission = permission
        permissionAsk.launch(permission)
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

    /** Replaces the photos tile's pictures with the picked ones, each scaled to about 720 px. */
    private fun saveTilePhotos(uris: List<Uri>) {
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                tilePhotoDir.mkdirs()
                tilePhotoDir.listFiles()?.forEach { it.delete() }
                uris.take(MAX_TILE_PHOTOS).forEachIndexed { i, uri ->
                    runCatching {
                        val bmp = decode(uri, 720) ?: return@runCatching
                        File(tilePhotoDir, "photo_%02d.jpg".format(i)).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    }
                }
                loadTilePhotos()
            }
            state.tilePhotos = saved
            if (saved.isNotEmpty() && !state.isPinned(PHOTOS_TILE)) state.pin(PHOTOS_TILE, com.winlauncher.app.data.TileSize.Medium)
        }
    }

    private fun loadTilePhotos() = tilePhotoDir.listFiles()
        ?.filter { it.extension == "jpg" }
        ?.sortedBy { it.name }
        ?.mapNotNull { f -> runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull() }
        .orEmpty()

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

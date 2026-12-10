package com.winlauncher.app.core

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.winlauncher.app.R
import com.winlauncher.app.data.BATTERY_TILE
import com.winlauncher.app.data.CLOCK_TILE
import com.winlauncher.app.data.Tile
import com.winlauncher.app.data.TileSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap

/** One launchable app. [key] is unique across work profiles. */
data class AppItem(
    val key: String,
    val packageName: String,
    val className: String,
    val label: String,
    val user: UserHandle,
    val isMainUser: Boolean
)

class AppRepository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val infos = ConcurrentHashMap<String, LauncherActivityInfo>()
    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()

    private val _apps = MutableStateFlow<List<AppItem>>(emptyList())
    val apps: StateFlow<List<AppItem>> = _apps

    /** Packages of the phone's clock and calendar apps, for their live tiles. */
    var clockPackage: String? = null
        private set
    var calendarPackage: String? = null
        private set

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refresh()
        override fun onPackageAdded(packageName: String, user: UserHandle) = refresh()
        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
    }

    init {
        runCatching { launcherApps.registerCallback(callback) }
    }

    fun refresh() {
        scope.launch {
            val myUser = Process.myUserHandle()
            val profiles = runCatching { userManager.userProfiles }.getOrNull().orEmpty().ifEmpty { listOf(myUser) }
            val list = ArrayList<AppItem>(150)
            val seen = HashSet<String>()
            for (profile in profiles) {
                val serial = userManager.getSerialNumberForUser(profile)
                val activities = runCatching { launcherApps.getActivityList(null, profile) }.getOrDefault(emptyList())
                for (info in activities) {
                    val cn = info.componentName
                    if (cn.packageName == context.packageName) continue
                    val key = "${cn.packageName}/${cn.className}#$serial"
                    if (!seen.add(key)) continue
                    infos[key] = info
                    list.add(
                        AppItem(
                            key = key,
                            packageName = cn.packageName,
                            className = cn.className,
                            label = info.label?.toString()?.trim().orEmpty().ifEmpty { cn.packageName },
                            user = profile,
                            isMainUser = profile == myUser
                        )
                    )
                }
            }
            val collator = Collator.getInstance()
            list.sortWith { a, b -> collator.compare(a.label, b.label) }
            iconCache.clear()
            clockPackage = defaultPackage(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            calendarPackage = defaultPackage(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
            _apps.value = list
        }
    }

    fun find(key: String): AppItem? = _apps.value.firstOrNull { it.key == key }

    /**
     * The app's icon as a bitmap. With [white] the Android 13+ monochrome layer is drawn in white,
     * like Windows Phone's tile glyphs; apps without one keep their colour icon.
     */
    suspend fun icon(item: AppItem, white: Boolean, sizePx: Int = 160): ImageBitmap? {
        val cacheKey = "${item.key}|$white|$sizePx"
        iconCache[cacheKey]?.let { return it }
        return withContext(Dispatchers.IO) {
            val info = infos[item.key] ?: return@withContext null
            val drawable = runCatching { info.getIcon(0) }.getOrNull() ?: return@withContext null
            val bmp = runCatching { render(drawable, white, sizePx) }.getOrNull() ?: return@withContext null
            bmp.asImageBitmap().also { iconCache[cacheKey] = it }
        }
    }

    private fun render(drawable: Drawable, white: Boolean, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val mono = if (white && Build.VERSION.SDK_INT >= 33 && drawable is AdaptiveIconDrawable) drawable.monochrome else null
        if (mono != null) {
            // The glyph sits in the middle two thirds of the 108dp layer: draw the layer 1.5x so it fills the bitmap
            val d = mono.mutate()
            d.setTint(Color.WHITE)
            val pad = size / 4
            d.bounds = Rect(-pad, -pad, size + pad, size + pad)
            d.draw(canvas)
        } else {
            drawable.bounds = Rect(0, 0, size, size)
            drawable.draw(canvas)
        }
        return bmp
    }

    fun launch(item: AppItem, opts: android.os.Bundle?) {
        launcherApps.startMainActivity(ComponentName(item.packageName, item.className), item.user, null, opts)
    }

    fun launchOptions(): android.os.Bundle =
        ActivityOptions.makeCustomAnimation(context, R.anim.wl_app_enter, R.anim.wl_hold).toBundle()

    fun openAppInfo(item: AppItem) {
        runCatching {
            launcherApps.startAppDetailsActivity(ComponentName(item.packageName, item.className), item.user, null, null)
        }
    }

    fun uninstall(item: AppItem) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:${item.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Opens a system screen; false when the phone has none for [intent]. */
    fun openIntent(intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), launchOptions())
        true
    }.getOrDefault(false)

    private fun defaultPackage(intent: Intent): String? {
        val ri = runCatching {
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull() ?: return null
        val pkg = ri.activityInfo?.packageName ?: return null
        // "android" is the chooser: there is no default
        return pkg.takeIf { it != "android" }
    }

    /** First Start layout: the phone's own apps for calls, messages, mail and so on, where found. */
    fun defaultLayout(): List<Tile> {
        val apps = _apps.value.filter { it.isMainUser }
        fun appFor(pkg: String?): AppItem? = pkg?.let { p -> apps.firstOrNull { it.packageName == p } }
        fun cat(category: String) = defaultPackage(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category))

        val wanted: List<Pair<String?, TileSize>> = listOf(
            CLOCK_TILE to TileSize.Wide,
            appFor(defaultPackage(Intent(Intent.ACTION_DIAL)))?.key to TileSize.Medium,
            appFor(runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull())?.key to TileSize.Medium,
            appFor(cat(Intent.CATEGORY_APP_EMAIL))?.key to TileSize.Medium,
            appFor(calendarPackage)?.key to TileSize.Medium,
            appFor(cat(Intent.CATEGORY_APP_GALLERY))?.key to TileSize.Medium,
            appFor(defaultPackage(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)))?.key to TileSize.Small,
            appFor(defaultPackage(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)))?.key to TileSize.Small,
            appFor(defaultPackage(Intent(Settings.ACTION_SETTINGS)))?.key to TileSize.Small,
            appFor("com.android.vending")?.key to TileSize.Small,
            appFor(cat(Intent.CATEGORY_APP_MUSIC))?.key to TileSize.Medium,
            BATTERY_TILE to TileSize.Medium,
            appFor(cat(Intent.CATEGORY_APP_CONTACTS))?.key to TileSize.Small,
            appFor(cat(Intent.CATEGORY_APP_MAPS))?.key to TileSize.Small,
            appFor(clockPackage)?.key to TileSize.Small
        )
        val keys = LinkedHashMap<String, TileSize>()
        wanted.forEach { (k, s) -> if (k != null && k !in keys) keys[k] = s }
        // Phones that answer few of those still get a full first screen
        if (keys.size < 10) apps.take(12).forEach { if (keys.size < 14 && it.key !in keys) keys[it.key] = TileSize.Small }
        var id = 1L
        return keys.map { (k, s) -> Tile(id++, k, s) }
    }
}

package com.winlauncher.app

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.app.SearchManager
import android.speech.RecognizerIntent
import android.content.ComponentName
import android.graphics.drawable.ColorDrawable
import android.provider.ContactsContract
import android.view.WindowManager
import android.widget.Toast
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
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import com.winlauncher.app.core.AppItem
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.WeatherRepository
import com.winlauncher.app.data.PHOTOS_TILE
import com.winlauncher.app.data.STEPS_TILE
import com.winlauncher.app.data.STORAGE_TILE
import com.winlauncher.app.data.WEATHER_TILE
import com.winlauncher.app.data.RefreshMode
import com.winlauncher.app.data.BATTERY_TILE
import com.winlauncher.app.data.Background
import com.winlauncher.app.data.CLOCK_TILE
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.LockMethod
import com.winlauncher.app.service.LockService
import com.winlauncher.app.service.ScreenLock
import com.winlauncher.app.data.Prefs
import com.winlauncher.app.data.Backup
import com.winlauncher.app.data.PEOPLE_TILE
import com.winlauncher.app.data.SETTINGS_TILE
import com.winlauncher.app.data.MUSIC_TILE
import com.winlauncher.app.data.ME_TILE
import com.winlauncher.app.data.QUICK_TILE
import com.winlauncher.app.data.NOTES_TILE
import com.winlauncher.app.service.NotifItem
import android.app.ActivityOptions
import com.winlauncher.app.data.InnerApp
import com.winlauncher.app.core.Updater
import com.winlauncher.app.data.Person
import com.winlauncher.app.data.isFolderKey
import com.winlauncher.app.service.LockAdmin
import com.winlauncher.app.service.NotificationHub
import com.winlauncher.app.ui.LauncherActions
import com.winlauncher.app.ui.LauncherRoot
import com.winlauncher.app.ui.TileModel
import com.winlauncher.app.ui.resolved
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import com.winlauncher.app.core.tr

private const val MAX_TILE_PHOTOS = 10
private const val WIDGET_HOST_ID = 1024
private const val REQ_WIDGET_CONFIG = 7311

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
    // Adding: the picked ones go after those already there (several at once, or one when one place is left)
    private val tilePhotoAdder = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_TILE_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) saveTilePhotos(uris, append = true)
    }
    private val tilePhotoAdderOne = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) saveTilePhotos(listOf(uri), append = true)
    }
    private var pendingPermission: String? = null
    /** The number to call once the call permission is answered. */
    private var pendingCall: String? = null
    private val permissionAsk = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val asked = pendingPermission
        pendingPermission = null
        live.refresh()
        if (asked == Manifest.permission.READ_CONTACTS && granted) repo.clearPhotoCache()
        if (asked == Manifest.permission.CALL_PHONE) {
            pendingCall?.let { n -> if (granted) placeCall(n) else dial(n) }
            pendingCall = null
        }
        if (asked == Manifest.permission.ACCESS_COARSE_LOCATION) {
            if (granted) {
                lifecycleScope.launch { weather.refresh(force = true) }
            } else {
                weather.useLocation = false
            }
        }
        state.resumeSignal++
    }

    private val permissionsAsk = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        live.refresh()
        if (results[Manifest.permission.READ_CONTACTS] == true) repo.clearPhotoCache()
        if (results[Manifest.permission.ACCESS_COARSE_LOCATION] == true && weather.useLocation) {
            lifecycleScope.launch { weather.refresh(force = true) }
        }
        state.resumeSignal++
    }

    private val contactPicker = registerForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) addPicked(uri)
    }
    private val contactTilePicker = registerForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) addPicked(uri, asTile = true)
    }

    // Widgets: Win Launcher hosts them itself; the phone's own widget list picks (and allows) one
    private val widgetManager by lazy { android.appwidget.AppWidgetManager.getInstance(this) }
    private val widgetHost by lazy { android.appwidget.AppWidgetHost(this, WIDGET_HOST_ID) }
    private val widgetViews = HashMap<Int, android.appwidget.AppWidgetHostView>()
    private var pendingWidget = -1
    private val widgetPick = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val asked = pendingWidget
        val id = r.data?.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, asked) ?: asked
        if (r.resultCode != RESULT_OK || id < 0) {
            if (asked >= 0) runCatching { widgetHost.deleteAppWidgetId(asked) }
            pendingWidget = -1
            return@registerForActivityResult
        }
        widgetBound(id)
    }
    // Android's "allow Win Launcher to create widgets?" (asked once, with "always allow")
    private val widgetBind = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val id = pendingWidget
        if (r.resultCode == RESULT_OK && id >= 0) widgetBound(id)
        else {
            if (id >= 0) runCatching { widgetHost.deleteAppWidgetId(id) }
            pendingWidget = -1
        }
    }

    /** A widget id now has its widget: its own setup screen first if it has one, then the tile on Start. */
    private fun widgetBound(id: Int) {
        val info = widgetManager.getAppWidgetInfo(id)
        if (info?.configure != null) {
            // The widget has its own setup screen first
            pendingWidget = id
            runCatching { widgetHost.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_WIDGET_CONFIG, null) }
                .onFailure { pendingWidget = -1; addWidgetTile(id) }
        } else {
            pendingWidget = -1
            addWidgetTile(id)
        }
    }

    @Deprecated("Widget setup screens still answer through onActivityResult")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_WIDGET_CONFIG) return
        val id = pendingWidget
        pendingWidget = -1
        if (id < 0) return
        if (resultCode == RESULT_OK) addWidgetTile(id) else runCatching { widgetHost.deleteAppWidgetId(id) }
    }

    override fun pickWidget() {
        state.widgetPickerOpen = true
    }

    override fun addWidget(provider: android.content.ComponentName, profile: android.os.UserHandle) {
        val id = runCatching { widgetHost.allocateAppWidgetId() }.getOrNull() ?: return toast(tr("Widgets are not available"))
        pendingWidget = id
        val allowed = runCatching { widgetManager.bindAppWidgetIdIfAllowed(id, profile, provider, null) }.getOrDefault(false)
        if (allowed) { widgetBound(id); return }
        val ask = Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, profile)
        runCatching { widgetBind.launch(ask) }.onFailure {
            runCatching { widgetHost.deleteAppWidgetId(id) }
            pendingWidget = -1
            toast(tr("This phone does not allow it"))
        }
    }

    override fun pickWidgetSystem() {
        val id = runCatching { widgetHost.allocateAppWidgetId() }.getOrNull() ?: return toast(tr("Widgets are not available"))
        pendingWidget = id
        val intent = Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_PICK)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        runCatching { widgetPick.launch(intent) }.onFailure {
            runCatching { widgetHost.deleteAppWidgetId(id) }
            pendingWidget = -1
            toast(tr("This phone has no widget list"))
        }
    }

    /** Puts a picked widget on Start, sized from the room it asks for (about 70 dp a block). */
    private fun addWidgetTile(id: Int) {
        val info = widgetManager.getAppWidgetInfo(id)
        val d = resources.displayMetrics.density
        val wBlocks = ((info?.minWidth ?: 0) / d / 70f).toInt() + 1
        val hBlocks = ((info?.minHeight ?: 0) / d / 70f).toInt() + 1
        val size = when {
            hBlocks >= 4 -> com.winlauncher.app.data.TileSize.Large
            hBlocks >= 3 -> com.winlauncher.app.data.TileSize.Wide43
            wBlocks <= 2 && hBlocks <= 2 -> com.winlauncher.app.data.TileSize.Medium
            else -> com.winlauncher.app.data.TileSize.Wide
        }
        state.pin(com.winlauncher.app.data.widgetKey(id), size)
        toast(tr("The widget is at the end of Start"), warn = false)
    }

    override fun widgetView(id: Int): android.view.View? {
        widgetViews[id]?.let { return it }
        val info = widgetManager.getAppWidgetInfo(id) ?: return null
        return runCatching { widgetHost.createView(applicationContext, id, info) }.getOrNull()?.also { widgetViews[id] = it }
    }

    override fun pickContactTile() {
        runCatching { contactTilePicker.launch(null) }.onFailure { toast(tr("No contacts app found")) }
    }
    private val backupSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) writeBackup(uri)
    }
    private val backupOpener = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) readBackup(uri)
    }
    private val voiceAsk = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val said = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (!said.isNullOrEmpty()) state.voiceQuery = said
    }
    // Android 8-9: the phone's own lock screen confirms it is you (newer phones use the biometric prompt)
    private var unlockDone: (() -> Unit)? = null
    private val credentialAsk = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) unlockDone?.invoke()
        unlockDone = null
    }

    override fun unlockHidden(onOk: () -> Unit) {
        val keyguard = getSystemService(android.app.KeyguardManager::class.java)
        // No screen lock on the phone: nothing to ask for
        if (keyguard == null || !keyguard.isDeviceSecure) { onOk(); return }
        if (Build.VERSION.SDK_INT >= 29) {
            val builder = android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle(tr("Hidden apps"))
                .setSubtitle(tr("Confirm it is you"))
            if (Build.VERSION.SDK_INT >= 30) {
                builder.setAllowedAuthenticators(
                    android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
            runCatching {
                builder.build().authenticate(
                    android.os.CancellationSignal(),
                    mainExecutor,
                    object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                            onOk()
                        }
                    }
                )
            }.onFailure {
                // No biometric prompt here: the phone's lock screen asks instead
                @Suppress("DEPRECATION")
                val intent = keyguard.createConfirmDeviceCredentialIntent(tr("Hidden apps"), tr("Confirm it is you"))
                if (intent == null) toast(tr("Could not ask for the screen lock"))
                else { unlockDone = onOk; runCatching { credentialAsk.launch(intent) }.onFailure { unlockDone = null } }
            }
        } else {
            @Suppress("DEPRECATION")
            val intent = keyguard.createConfirmDeviceCredentialIntent(tr("Hidden apps"), tr("Confirm it is you"))
            if (intent == null) { onOk(); return }
            unlockDone = onOk
            runCatching { credentialAsk.launch(intent) }.onFailure { unlockDone = null }
        }
    }

    private val adminAsk = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        state.doubleTapLock = isLockAdmin()
    }
    private val lockAdmin by lazy { ComponentName(this, LockAdmin::class.java) }
    private val policy by lazy { getSystemService(DevicePolicyManager::class.java) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.winlauncher.app.core.Haptics.init(applicationContext)
        state = LauncherState(Prefs(this))
        tidyIconPictures()
        // The quick settings tile did the same as the notifications tile (both open the action center): gone
        if (state.isPinned(QUICK_TILE)) state.unpinKey(QUICK_TILE)
        repo = AppRepository(this)
        live = LiveInfo(this)
        weather = WeatherRepository(this)
        val nightNow = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        setDarkBars(state.background.resolved(nightNow) != Background.Light)
        setShowWallpaper(state.background == Background.Wallpaper)
        setPortraitOnly(state.portraitOnly)
        // Widgets whose tile is gone (unpinned earlier) are given back to the phone
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) widgetHost.appWidgetIds
                .filter { id -> state.tiles.none { it.key == com.winlauncher.app.data.widgetKey(id) } }
                .forEach { widgetHost.deleteAppWidgetId(it) }
        }
        // The chosen way of locking was taken away in the phone's settings
        if (state.doubleTapLock && !ScreenLock.ready(this, state.lockMethod)) state.doubleTapLock = false
        // The "screen off" lock had the screen timeout at its shortest when the launcher was stopped: put it back
        restoreTimeout()

        repo.refresh()
        lifecycleScope.launch {
            repo.apps.first { it.isNotEmpty() }
            if (!state.seeded) state.seed(repo.defaultLayout())
            state.offerSettingsTile()
        }
        lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                if (photoFile.exists()) runCatching { BitmapFactory.decodeFile(photoFile.path) }.getOrNull() else null
            }
            if (bmp != null) state.photo = bmp.asImageBitmap()
            else if (state.background == Background.Photo) state.background = Background.Dark
        }
        lifecycleScope.launch { state.tilePhotos = withContext(Dispatchers.IO) { loadTilePhotos() } }
        // A new or removed notification may mean a song started or stopped: checked only while the
        // launcher is on screen (it is checked again on return anyway)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { NotificationHub.changes.collect { live.refreshMedia() } }
        }
        // Refresh rate mode from Win Settings: High holds the fastest rate, Dynamic asks for it only
        // while something moves (see dispatchTouchEvent and boostRefresh), Auto never asks
        lifecycleScope.launch {
            snapshotFlow { state.refreshMode }.collect { mode ->
                refreshHandler.removeCallbacks(settleRefresh)
                applyRefreshRate(mode == RefreshMode.High)
            }
        }

        // The background update check (a notification when a new version is out)
        com.winlauncher.app.core.UpdateJob.schedule(this)
        openUpdateFrom(intent)

        setContent { LauncherRoot(state, repo, live, weather, this) }
    }

    override fun onStart() {
        super.onStart()
        runCatching { widgetHost.startListening() }
        state.visible = true
        repo.setOnScreen(true)
        live.start()
    }

    override fun onStop() {
        // The screen went off (or another app came): the black cover goes and the timeout is put back
        endBlackout()
        runCatching { widgetHost.stopListening() }
        state.visible = false
        repo.setOnScreen(false)
        // Hidden apps lock again once Win Launcher leaves the screen
        state.hiddenUnlocked = false
        // Locking the phone puts the action center away, as on Windows Phone (a panel opened from it keeps it)
        val screenOn = getSystemService(android.os.PowerManager::class.java)?.isInteractive != false
        if (!screenOn) state.actionCenterOpen = false
        // Another app came in front (not the screen going off): Start swings back in whenever it returns, however
        // the app was opened, as on Windows Phone. ColorOS and others play no home animation for other launchers.
        // The tiles wait swung away, so the first frame back is not a still Start.
        if (screenOn && state.animations && state.onboarded && state.innerApp == null && !state.settingsOpen && state.editKey == null) {
            state.returnPending = true
            state.enterDone = false
            // Left from All apps: that is where back returns, so the list swings in there, not Start
            state.swingList = state.onAppsPage
            state.phase = com.winlauncher.app.data.Phase.In
            lifecycleScope.launch { state.turnstile.snapTo(0f) }
        }
        live.stop()
        super.onStop()
    }

    override fun onPause() {
        Updater.foreground = false
        state.leftAfterLaunch = true
        super.onPause()
    }

    override fun onResume() {
        com.winlauncher.app.ui.Idle.touched()
        super.onResume()
        // Just unlocked from Win Launcher's lock screen onto Start: the tiles swing in, as on Windows Phone 8.1
        if (com.winlauncher.app.core.LockScreen.consumeUnlocked() && state.animations && state.onboarded &&
            state.innerApp == null && !state.settingsOpen && state.editKey == null && !state.onAppsPage
        ) {
            state.returnPending = true
            state.enterDone = true
            state.swingList = false
            state.phase = com.winlauncher.app.data.Phase.In
            lifecycleScope.launch { state.turnstile.snapTo(0f) }
        }
        state.isDefaultHome = isDefaultHome()
        state.notificationAccess = NotificationHub.isGranted(this)
        live.refresh()
        if (state.isPinned(WEATHER_TILE)) lifecycleScope.launch { weather.refresh() }
        Updater.foreground = true
        updater.onResumed()
        updater.dailyCheck(state.autoUpdate)
        state.resumeSignal++
        // Back from Android's page for the chosen way of locking: turn double-tap-to-lock on if it was allowed
        if (lockPending) {
            lockPending = false
            if (ScreenLock.ready(this, state.lockMethod)) state.doubleTapLock = true
        }
        if (state.doubleTapLock && !ScreenLock.ready(this, state.lockMethod)) state.doubleTapLock = false
        // The tiles swing back in on return
        boostRefresh(1200L)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // With gesture navigation Start is resumed as soon as the swipe begins, still under the app;
        // the focus comes only once the app has gone, which is when the tiles should swing in
        if (hasFocus) state.focusSignal++
    }

    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        // Back from an app: Start gets the focus as soon as the app closes, while the phone still plays the
        // app's close animation over it. This comes once that animation is over: the moment to swing in.
        state.enterDone = true
        state.enterDoneSignal++
    }

    /** Tapped the "new version" notification: Win Settings opens on updates, with the check done again. */
    private fun openUpdateFrom(intent: Intent?) {
        if (intent?.getBooleanExtra(com.winlauncher.app.core.UpdateJob.EXTRA_UPDATE, false) != true) return
        intent.removeExtra(com.winlauncher.app.core.UpdateJob.EXTRA_UPDATE)
        com.winlauncher.app.core.UpdateJob.clear(this)
        updater.check(silent = true)
        state.settingsPage = "updates"
        state.settingsOpen = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openUpdateFrom(intent)
        // Home pressed, or the home gesture. It closes whatever is open over Start; while Start was
        // already in front it also scrolls back to the top. (A swipe-up home pauses the launcher
        // for a moment, so "resumed" alone would miss it: that is why pages stayed open.)
        if (intent.hasCategory(Intent.CATEGORY_HOME) || intent.action == Intent.ACTION_MAIN) {
            state.homeToTop = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            state.homeSignal++
        }
    }

    private val refreshHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val settleRefresh = Runnable { if (state.refreshMode == RefreshMode.Dynamic) applyRefreshRate(false) }

    /**
     * Dynamic refresh rate: the fastest rate from the moment a finger touches the screen until a
     * little after it lifts (a fling and the turnstile are still moving then), then back to the
     * phone's choice so an LTPO screen can drop low while Start sits still.
     */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) com.winlauncher.app.ui.Idle.touched()
        if (state.refreshMode == RefreshMode.Dynamic) {
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    refreshHandler.removeCallbacks(settleRefresh)
                    applyRefreshRate(true)
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> boostRefresh(1500L)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    /** Dynamic mode: the fastest rate for [ms] (the turnstile swinging back in, for one). */
    private fun boostRefresh(ms: Long) {
        if (state.refreshMode != RefreshMode.Dynamic) return
        applyRefreshRate(true)
        refreshHandler.removeCallbacks(settleRefresh)
        refreshHandler.postDelayed(settleRefresh, ms)
    }

    /** The fastest display mode at the current resolution, worked out once. */
    private var fastestMode = -1

    /**
     * With [high]: asks for the screen's fastest refresh rate (90 or 120 Hz on many phones) at the
     * current resolution. That pins the screen there even when nothing moves, so it is off by
     * default: then the phone picks the rate itself (and drops it when Start is still).
     */
    @Suppress("DEPRECATION")
    private fun applyRefreshRate(high: Boolean) {
        runCatching {
            val wanted = if (!high) 0 else {
                if (fastestMode < 0) {
                    val disp = (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay) ?: return
                    val current = disp.mode
                    fastestMode = disp.supportedModes
                        .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                        .maxByOrNull { it.refreshRate }?.modeId ?: return
                }
                fastestMode
            }
            if (wanted != window.attributes.preferredDisplayModeId) {
                window.attributes = window.attributes.apply { preferredDisplayModeId = wanted }
            }
        }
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
        WEATHER_TILE -> if (!weather.hasPlace) { state.settingsPage = "weather"; state.settingsOpen = true; true } else false
        STEPS_TILE -> if (!live.hasStepPermission()) { requestPermission(Manifest.permission.ACTIVITY_RECOGNITION); true } else false
        SETTINGS_TILE -> { state.settingsOpen = true; true }
        PHOTOS_TILE -> when {
            state.photosApp == com.winlauncher.app.data.PHOTOS_BUILTIN -> { state.photosOpen = true; true }
            state.tilePhotos.isEmpty() -> { pickTilePhotos(); true }
            else -> false
        }
        PEOPLE_TILE -> { state.peopleOpen = true; true }
        com.winlauncher.app.data.GAMES_TILE -> { state.gamesOpen = true; true }
        // A contact tile opens its call / message menu; a folder opens (or closes) in place, under its row;
        // a widget takes its own taps (nothing opens)
        else -> when {
            com.winlauncher.app.data.parseWidget(m.tile.key) != null -> true
            com.winlauncher.app.data.parseContact(m.tile.key) != null -> { state.contactMenu = com.winlauncher.app.data.parseContact(m.tile.key); true }
            isFolderKey(m.tile.key) -> { state.openFolder = if (state.openFolder == m.tile.key) null else m.tile.key; true }
            else -> false
        }
    }

    override fun openTile(m: TileModel): Boolean {
        com.winlauncher.app.data.parseShortcut(m.tile.key)?.let { sc ->
            val app = m.app ?: return false
            state.markOpened(app.packageName)
            // A shortcut the phone no longer has (or Win Launcher is not the home app): open the app
            return repo.startShortcut(app, sc.id) || runCatching { repo.launch(app, repo.launchOptions()); true }.getOrDefault(false)
        }
        m.app?.let { app ->
            state.markOpened(app.packageName)
            state.noteLaunch(app.key)
            return runCatching { repo.launch(app, repo.launchOptions()); true }.getOrDefault(false)
        }
        return when (m.tile.key) {
            CLOCK_TILE -> repo.openIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            // The Battery page of Settings; battery saver settings, then Settings itself, if a phone lacks it
            STORAGE_TILE -> repo.openIntent(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
            // The gallery picked in Win Settings > photos, else the phone's own
            PHOTOS_TILE -> state.photosApp.takeIf { it.isNotEmpty() && it != com.winlauncher.app.data.PHOTOS_BUILTIN }
                ?.let { pkg -> repo.apps.value.firstOrNull { it.packageName == pkg && it.isMainUser } }
                ?.let { app -> runCatching { repo.launch(app, repo.launchOptions()); true }.getOrDefault(false) }
                ?: repo.openIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY))
            // Music page turned off: the player itself, else the phone's music app
            // Calculator turned off: the phone's own calculator
            com.winlauncher.app.data.CALC_TILE -> repo.openIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
            MUSIC_TILE -> live.openPlayer() || repo.openIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
            else -> false
        }
    }

    override fun innerAppFor(m: TileModel): InnerApp? = when {
        m.tile.key == WEATHER_TILE -> InnerApp.Weather
        m.tile.key == BATTERY_TILE -> InnerApp.Battery
        m.tile.key == STEPS_TILE -> InnerApp.Steps
        m.tile.key == CLOCK_TILE && state.isOn(InnerApp.Clock) -> InnerApp.Clock
        m.tile.key == STORAGE_TILE && state.isOn(InnerApp.Storage) -> InnerApp.Storage
        m.tile.key == com.winlauncher.app.data.DATA_TILE -> InnerApp.Data
        m.tile.key == MUSIC_TILE && state.isOn(InnerApp.Music) -> InnerApp.Music
        m.tile.key == ME_TILE -> InnerApp.Notifications
        m.tile.key == QUICK_TILE -> InnerApp.Quick
        m.tile.key == NOTES_TILE -> InnerApp.Notes
        m.tile.key == com.winlauncher.app.data.CALC_TILE && state.isOn(InnerApp.Calc) -> InnerApp.Calc
        state.calendarAgenda && m.app != null && m.app.packageName == repo.calendarPackage -> InnerApp.Calendar
        state.isOn(InnerApp.Phone) && m.app != null && m.app.isMainUser && m.app.packageName == repo.dialerPackage -> InnerApp.Phone
        state.isOn(InnerApp.Messages) && m.app != null && m.app.isMainUser &&
            m.app.packageName == runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull() -> {
            // The tile shows a new message: open that conversation, not the list
            val pkg = m.app.packageName
            val note = com.winlauncher.app.service.NotificationHub.latest.value[pkg]
            if ((com.winlauncher.app.service.NotificationHub.counts.value[pkg] ?: 0) > 0 && note != null && note.title.isNotBlank()) {
                state.messagesTo = note.title
            }
            InnerApp.Messages
        }
        else -> null
    }

    override fun startIntent(intent: Intent): Boolean = repo.openIntent(intent)

    override fun callNumber(number: String) {
        if (number.isBlank()) return
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) placeCall(number)
        else {
            pendingCall = number
            requestPermission(Manifest.permission.CALL_PHONE)
        }
    }

    private fun telUri(number: String) = Uri.fromParts("tel", number, null)

    /** The phone's own call screen takes over from here. */
    private fun placeCall(number: String) {
        if (!repo.openIntent(Intent(Intent.ACTION_CALL, telUri(number)))) dial(number)
    }

    private fun dial(number: String) {
        if (!repo.openIntent(Intent(Intent.ACTION_DIAL, telUri(number)))) toast(tr("No phone app found"))
    }

    override fun openCalendarApp() {
        val app = repo.apps.value.firstOrNull { it.packageName == repo.calendarPackage && it.isMainUser }
        if (app != null) openApp(app)
        else repo.openIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
    }

    override val updater: Updater by lazy { Updater(applicationContext) }

    override fun voiceSearch() {
        val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, tr("Say an app, or what to search for"))
        runCatching { voiceAsk.launch(ask) }.onFailure {
            // No speech service to answer us: the phone's own voice search, if there is one
            if (!repo.openIntent(Intent(RecognizerIntent.ACTION_WEB_SEARCH))) toast(tr("Voice search is not available on this phone"))
        }
    }

    override fun webSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        repo.openIntent(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q)) ||
            repo.openIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
    }

    override fun mediaPlayPause() = live.playPause()
    override fun mediaNext() = live.skip(next = true)
    override fun mediaPrevious() = live.skip(next = false)

    override fun openNotification(item: NotifItem) {
        // A message from the phone's messages app, with the launcher's messaging app on: open that conversation here
        if (state.isOn(InnerApp.Messages) && checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED &&
            item.packageName == runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()
        ) {
            state.actionCenterOpen = false
            state.openMessages(item.title.ifBlank { item.text })
            return
        }
        val sent = item.intent?.let { pi ->
            runCatching {
                // Android 14+: the launcher is in front, so it may let the notification's app start
                val opts = if (Build.VERSION.SDK_INT >= 34) {
                    @Suppress("DEPRECATION") val mode = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode).toBundle()
                } else null
                pi.send(this, 0, null, null, null, null, opts)
                true
            }.getOrDefault(false)
        } ?: false
        if (!sent) {
            val app = repo.apps.value.firstOrNull { it.packageName == item.packageName && it.isMainUser }
            if (app != null) openApp(app) else toast(tr("Could not open it"))
        }
        if (item.autoCancel) NotificationHub.dismiss(item.key)
    }

    override fun openApp(app: AppItem) {
        state.markOpened(app.packageName)
        state.noteLaunch(app.key)
        runCatching { repo.launch(app, repo.launchOptions()) }
    }

    override fun pickPerson() {
        runCatching { contactPicker.launch(null) }.onFailure { toast(tr("No contacts app found")) }
    }

    override fun openPerson(person: Person) {
        if (!repo.openIntent(Intent(Intent.ACTION_VIEW, Uri.parse(person.lookup)))) toast(tr("That contact is no longer on this phone"))
    }

    override fun exportBackup() {
        runCatching { backupSaver.launch("win-launcher-backup.json") }.onFailure { toast(tr("No file app found")) }
    }

    override fun importBackup() {
        runCatching { backupOpener.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
            .onFailure { toast(tr("No file app found")) }
    }

    /** Asked Android for the chosen way of locking; onResume turns the switch on when it was allowed. */
    private var lockPending = false
    private val lockPrefs by lazy { Prefs(this) }
    private var screenOffReceiver: android.content.BroadcastReceiver? = null

    override fun setLockEnabled(enabled: Boolean) {
        if (!enabled) {
            state.doubleTapLock = false
            runCatching { if (isLockAdmin()) policy.removeActiveAdmin(lockAdmin) }
            return
        }
        when (state.lockMethod) {
            LockMethod.Screen -> {
                if (Settings.System.canWrite(this)) { state.doubleTapLock = true; return }
                lockPending = true
                runCatching { startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))) }
                    .onFailure { lockPending = false; toast(tr("This phone does not allow it")) }
                return
            }
            LockMethod.Access -> {
                if (Build.VERSION.SDK_INT < 28) { toast(tr("Needs Android 9 or later")); return }
                if (LockService.isOn(this)) { state.doubleTapLock = true; return }
                lockPending = true
                toast(tr("Turn on \"Win Launcher screen lock\""))
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    .onFailure { lockPending = false; toast(tr("This phone does not allow it")) }
                return
            }
            LockMethod.Admin -> Unit
        }
        if (isLockAdmin()) { state.doubleTapLock = true; return }
        val ask = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, lockAdmin)
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                tr("Lets Win Launcher turn the screen off when you double-tap Start. It cannot do anything else.")
            )
        runCatching { adminAsk.launch(ask) }.onFailure { toast(tr("This phone does not allow it")) }
    }

    override fun setLockMethod(method: LockMethod) {
        if (method == state.lockMethod) return
        val wasOn = state.doubleTapLock
        // Leaving device admin gives it back, so banking apps stop objecting
        if (method != LockMethod.Admin) runCatching { if (isLockAdmin()) policy.removeActiveAdmin(lockAdmin) }
        state.lockMethod = method
        state.doubleTapLock = false
        if (wasOn) setLockEnabled(true)
    }

    override fun lockScreen() {
        when (state.lockMethod) {
            LockMethod.Admin -> if (isLockAdmin()) runCatching { policy.lockNow() } else state.doubleTapLock = false
            LockMethod.Access -> if (!LockService.lockNow()) {
                if (LockService.isOn(this)) toast(tr("The screen lock is starting. Try again."), warn = false)
                else { state.doubleTapLock = false; toast(tr("Turn the screen lock on again in Win Settings")) }
            }
            LockMethod.Screen -> startBlackout()
        }
    }

    /**
     * The "screen off" lock: Start goes black at once (lowest brightness, no bars) and the phone's screen timeout is
     * set to its shortest, so Android turns the screen off and locks it as after any timeout (about 10 seconds on
     * most phones). The timeout is put back as soon as the screen goes off, or when a touch takes the cover away.
     */
    private fun startBlackout() {
        if (state.blackout) return
        if (!Settings.System.canWrite(this)) { state.doubleTapLock = false; toast(tr("Allow Win Launcher to change system settings again")); return }
        val ok = runCatching {
            if (lockPrefs.savedTimeout < 0) lockPrefs.savedTimeout = Settings.System.getInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 1000)
        }.getOrDefault(false)
        if (!ok) { restoreTimeout(); toast(tr("This phone did not allow it")); return }
        state.blackout = true
        window.attributes = window.attributes.apply { screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF }
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).let {
            it.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: Intent?) = endBlackout()
        }
        screenOffReceiver = receiver
        runCatching { registerReceiver(receiver, android.content.IntentFilter(Intent.ACTION_SCREEN_OFF)) }
    }

    override fun endBlackout() {
        screenOffReceiver?.let { r -> runCatching { unregisterReceiver(r) } }
        screenOffReceiver = null
        restoreTimeout()
        if (!state.blackout) return
        state.blackout = false
        window.attributes = window.attributes.apply { screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        if (state.winStatusBar) setWinStatusBar(true)
    }

    /** Puts the phone's own screen timeout back after the "screen off" lock. */
    private fun restoreTimeout() {
        val saved = lockPrefs.savedTimeout
        if (saved < 0) return
        runCatching { Settings.System.putInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, saved) }
        lockPrefs.savedTimeout = -1
    }

    private fun isLockAdmin() = runCatching { policy.isAdminActive(lockAdmin) }.getOrDefault(false)

    override fun setPortraitOnly(on: Boolean) {
        // Portrait: Android never offers its rotate button for Start. Unspecified: follows the phone's auto-rotate.
        val want = if (on) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (requestedOrientation != want) requestedOrientation = want
    }

    override fun setShowWallpaper(show: Boolean) {
        if (show) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        } else {
            // The wallpaper stays behind (see the theme); the opaque background hides it
            window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        }
    }

    /** A short message; [warn] (most of them: something could not be done) also gives two quick taps. */
    private fun toast(text: String, warn: Boolean = true) {
        if (warn) com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Double, com.winlauncher.app.core.HapticArea.Warnings)
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }

    /** The picked contact's name and lasting lookup link; the picker's grant allows this one read. */
    private fun addPicked(uri: Uri, asTile: Boolean = false) {
        lifecycleScope.launch {
            val person = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.query(
                        uri,
                        arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME),
                        null, null, null
                    )?.use { c ->
                        if (!c.moveToFirst()) return@use null
                        val id = c.getLong(0)
                        val key = c.getString(1) ?: return@use null
                        val name = c.getString(2)?.takeIf { it.isNotBlank() } ?: "Contact"
                        Person(ContactsContract.Contacts.getLookupUri(id, key).toString(), name)
                    }
                }.getOrNull()
            }
            if (person == null) { toast(tr("Could not read that contact")); return@launch }
            if (asTile) {
                state.pin(com.winlauncher.app.data.contactKey(person.lookup, person.name), com.winlauncher.app.data.TileSize.Medium)
                if (!repo.hasContactsPermission()) requestPermission(Manifest.permission.READ_CONTACTS)
                return@launch
            }
            state.addPerson(person)
            if (!state.isPinned(PEOPLE_TILE)) state.pin(PEOPLE_TILE, com.winlauncher.app.data.TileSize.Medium)
            // Photos need contacts access; names and calling work without it
            if (!repo.hasContactsPermission()) requestPermission(Manifest.permission.READ_CONTACTS)
        }
    }

    private fun writeBackup(uri: Uri) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = Backup.export(this@MainActivity, version)
                    contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray()) } != null
                }.getOrDefault(false)
            }
            toast(if (ok) tr("Backup saved") else tr("Could not save the backup"), warn = !ok)
        }
    }

    private fun readBackup(uri: Uri) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return@runCatching false
                    Backup.restore(this@MainActivity, text)
                }.getOrDefault(false)
            }
            if (ok) {
                toast(tr("Backup restored"), warn = false)
                recreate()
            } else toast(tr("That file is not a Win Launcher backup"))
        }
    }

    override fun pickTilePhotos() {
        tilePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    override fun addTilePhotos() {
        val left = MAX_TILE_PHOTOS - photoFiles().size
        if (left <= 0) return
        val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (left == 1) tilePhotoAdderOne.launch(req) else tilePhotoAdder.launch(req)
    }

    override fun removeTilePhoto(index: Int) {
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                photoFiles().getOrNull(index)?.delete()
                loadTilePhotos()
            }
            state.tilePhotos = saved
        }
    }

    override fun requestPermission(permission: String) {
        pendingPermission = permission
        permissionAsk.launch(permission)
    }

    override fun requestPermissions(permissions: List<String>) {
        if (permissions.isNotEmpty()) runCatching { permissionsAsk.launch(permissions.toTypedArray()) }
    }

    private var deleteDone: ((Boolean) -> Unit)? = null
    private val deleteAsk = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        deleteDone?.invoke(result.resultCode == RESULT_OK)
        deleteDone = null
    }

    override fun deleteMedia(uris: List<Uri>, onDone: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 30 || uris.isEmpty()) { onDone(false); return }
        runCatching {
            val ask = android.provider.MediaStore.createDeleteRequest(contentResolver, uris)
            deleteDone = onDone
            deleteAsk.launch(androidx.activity.result.IntentSenderRequest.Builder(ask.intentSender).build())
        }.onFailure { deleteDone = null; onDone(false) }
    }

    private var iconPicked: ((Uri) -> Unit)? = null
    private val iconPicturePicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) iconPicked?.invoke(uri)
        iconPicked = null
    }

    override fun pickIconPicture(onPicked: (Uri) -> Unit) {
        iconPicked = onPicked
        runCatching { iconPicturePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            .onFailure { iconPicked = null; toast(tr("No gallery found")) }
    }

    /** Icon pictures: a tile whose picture is missing (a backup from another phone) gets its own icon back, unused pictures go. */
    private fun tidyIconPictures() {
        val pictures = com.winlauncher.app.core.IconPictures
        state.customs.toMap().forEach { (key, c) ->
            val spec = c.icon ?: return@forEach
            if (pictures.isPicture(spec) && !pictures.exists(this, spec)) state.editCustom(key) { it.copy(icon = null, pictureFill = null) }
        }
        pictures.clean(this, state.customs.values.mapNotNull { it.icon }.toSet())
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

    override fun setWinStatusBar(on: Boolean) {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).let {
            it.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (on) it.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            else it.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }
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

    /** The photos tile's picture files, in the order the tile shows them. */
    private fun photoFiles(): List<File> = tilePhotoDir.listFiles()?.filter { it.extension == "jpg" }
        ?.sortedBy { it.nameWithoutExtension.substringAfter("photo_").toIntOrNull() ?: 0 }.orEmpty()

    /**
     * Replaces the photos tile's pictures with the picked ones (or, with [append], adds them after the
     * others, 10 at most in all), each scaled to about 720 px.
     */
    private fun saveTilePhotos(uris: List<Uri>, append: Boolean = false) {
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                tilePhotoDir.mkdirs()
                if (!append) tilePhotoDir.listFiles()?.forEach { it.delete() }
                val have = photoFiles()
                // New names sort after every file already there
                var next = (have.mapNotNull { it.nameWithoutExtension.substringAfter("photo_").toIntOrNull() }.maxOrNull() ?: -1) + 1
                uris.take((MAX_TILE_PHOTOS - have.size).coerceAtLeast(0)).forEach { uri ->
                    runCatching {
                        val bmp = decode(uri, 720) ?: return@runCatching
                        File(tilePhotoDir, "photo_%03d.jpg".format(next++)).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    }
                }
                loadTilePhotos()
            }
            state.tilePhotos = saved
            if (saved.isNotEmpty() && !state.isPinned(PHOTOS_TILE)) state.pin(PHOTOS_TILE, com.winlauncher.app.data.TileSize.Medium)
        }
    }

    private fun loadTilePhotos() = photoFiles()
        .mapNotNull { f -> runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull() }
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

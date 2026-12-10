package com.winlauncher.app.data

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap

enum class Phase { Idle, Out, In }

/**
 * Everything the screens read. Settings write through to [Prefs] when set;
 * the rest (edit mode, animation phase, open pages) lives only while the launcher runs.
 */
class LauncherState(private val prefs: Prefs) {
    private val _accent = mutableIntStateOf(prefs.accent)
    var accent: Int
        get() = _accent.intValue
        set(v) { _accent.intValue = v; prefs.accent = v }

    private val _background = mutableStateOf(prefs.background)
    var background: Background
        get() = _background.value
        set(v) { _background.value = v; prefs.background = v }

    private val _columns = mutableIntStateOf(prefs.columns)
    var columns: Int
        get() = _columns.intValue
        set(v) { _columns.intValue = v; prefs.columns = v }

    private val _rounded = mutableStateOf(prefs.rounded)
    var rounded: Boolean
        get() = _rounded.value
        set(v) { _rounded.value = v; prefs.rounded = v }

    private val _live = mutableStateOf(prefs.liveTiles)
    var liveTiles: Boolean
        get() = _live.value
        set(v) { _live.value = v; prefs.liveTiles = v }

    private val _anim = mutableStateOf(prefs.animations)
    var animations: Boolean
        get() = _anim.value
        set(v) { _anim.value = v; prefs.animations = v }

    private val _white = mutableStateOf(prefs.whiteIcons)
    var whiteIcons: Boolean
        get() = _white.value
        set(v) { _white.value = v; prefs.whiteIcons = v }

    private val _photoMotion = mutableStateOf(prefs.photoMotion)
    var photoMotion: Boolean
        get() = _photoMotion.value
        set(v) { _photoMotion.value = v; prefs.photoMotion = v }

    private val _iconPack = mutableStateOf(prefs.iconPack)
    /** Package of the chosen icon pack, "" for none. */
    var iconPack: String
        get() = _iconPack.value
        set(v) { _iconPack.value = v; prefs.iconPack = v }

    /** Per-app (and per built-in tile) name, icon and colours, by tile key. */
    val customs = mutableStateMapOf<String, AppCustom>().apply { putAll(prefs.customs) }

    fun setCustom(key: String, custom: AppCustom?) {
        if (custom == null || custom.isEmpty) customs.remove(key) else customs[key] = custom
        prefs.customs = customs.toMap()
    }

    fun editCustom(key: String, change: (AppCustom) -> AppCustom) =
        setCustom(key, change(customs[key] ?: AppCustom()))

    /** Start background picture for the Photo look, null until the user picks one. */
    var photo by mutableStateOf<ImageBitmap?>(null)

    /** Pictures the photos tile cycles through (up to 10, picked by the user). */
    var tilePhotos by mutableStateOf<List<ImageBitmap>>(emptyList())

    val tiles = mutableStateListOf<Tile>().apply { addAll(prefs.tiles) }
    val seeded: Boolean get() = prefs.seeded

    // Saved as false at once on a new install, so leaving mid-guide does not skip it next time
    private val _onboarded = mutableStateOf(prefs.onboarded).also { if (!it.value) prefs.onboarded = false }
    /** False while the first-run guide should show. */
    var onboarded: Boolean
        get() = _onboarded.value
        set(v) { _onboarded.value = v; prefs.onboarded = v }

    // Screen state, not saved
    var editingId by mutableStateOf<Long?>(null)
    var personaliseOpen by mutableStateOf(false)
    /** Key of the app or tile whose edit page is open. */
    var editKey by mutableStateOf<String?>(null)
    var phase by mutableStateOf(Phase.Idle)
    var launchId by mutableStateOf<Long?>(null)
    val turnstile = Animatable(0f)
    /** Set when a tile launched an app; Start swings back in when the launcher returns. */
    var returnPending = false
    /** Set by onPause: the launcher really went behind the app a tile opened. */
    var leftAfterLaunch = false
    /** True between onStart and onStop. Repeating animations run only while this is true. */
    var visible by mutableStateOf(false)
    /** Bumped each time Home is pressed while the launcher is already showing. */
    var homeSignal by mutableIntStateOf(0)
    /** Bumped on every onResume, to play the return turnstile and refresh the clock. */
    var resumeSignal by mutableIntStateOf(0)
    /** Length of the swing-in, worked out by Start from the current layout. */
    var inTotalMs = 400f
    var isDefaultHome by mutableStateOf(true)
    var notificationAccess by mutableStateOf(false)

    fun seed(defaults: List<Tile>) {
        tiles.clear(); tiles.addAll(defaults); save()
    }

    fun isPinned(key: String) = tiles.any { it.key == key }

    fun pin(key: String, size: TileSize = TileSize.Medium) {
        if (isPinned(key)) return
        tiles.add(Tile(nextId(), key, size)); save()
    }

    fun unpinKey(key: String) {
        if (tiles.removeAll { it.key == key }) save()
    }

    fun unpin(id: Long) {
        tiles.removeAll { it.id == id }
        if (editingId == id) editingId = null
        save()
    }

    fun resize(id: Long) {
        val i = tiles.indexOfFirst { it.id == id }
        if (i < 0) return
        tiles[i] = tiles[i].copy(size = tiles[i].size.next()); save()
    }

    fun move(from: Int, to: Int) {
        if (from == to || from !in tiles.indices || to !in tiles.indices) return
        val t = tiles.removeAt(from)
        tiles.add(to, t); save()
    }

    // Never reuses the id of a tile that was unpinned, so no tile inherits another's on-screen state
    private fun nextId(): Long = maxOf(System.currentTimeMillis(), (tiles.maxOfOrNull { it.id } ?: 0L) + 1L)

    private fun save() { prefs.tiles = tiles.toList() }
}

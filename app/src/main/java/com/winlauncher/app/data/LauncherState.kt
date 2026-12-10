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

/** The launcher's own small apps behind its tiles. */
enum class InnerApp { Weather, Battery, Steps, Calendar, Clock, Storage, Music, Notifications, Quick, Notes, Calc }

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

    private val _topSpace = mutableIntStateOf(prefs.topSpace)
    var topSpace: Int
        get() = _topSpace.intValue
        set(v) { _topSpace.intValue = v; prefs.topSpace = v }

    private val _tileGap = mutableIntStateOf(prefs.tileGap)
    var tileGap: Int
        get() = _tileGap.intValue
        set(v) { _tileGap.intValue = v; prefs.tileGap = v }

    private val _stepGoal = mutableIntStateOf(prefs.stepGoal)
    var stepGoal: Int
        get() = _stepGoal.intValue
        set(v) { _stepGoal.intValue = v; prefs.stepGoal = v }

    private val _calendarAgenda = mutableStateOf(prefs.calendarAgenda)
    var calendarAgenda: Boolean
        get() = _calendarAgenda.value
        set(v) { _calendarAgenda.value = v; prefs.calendarAgenda = v }

    private val _unreadCounts = mutableStateOf(prefs.unreadCounts)
    var unreadCounts: Boolean
        get() = _unreadCounts.value
        set(v) { _unreadCounts.value = v; prefs.unreadCounts = v }

    private val _autoUpdate = mutableStateOf(prefs.autoUpdate)
    var autoUpdate: Boolean
        get() = _autoUpdate.value
        set(v) { _autoUpdate.value = v; prefs.autoUpdate = v }

    /** Small apps the user turned off in Win Settings. */
    var offApps by mutableStateOf(prefs.offApps.mapNotNull { n -> InnerApp.entries.firstOrNull { it.name == n } }.toSet())
        private set

    fun isOn(app: InnerApp) = app !in offApps

    fun setOn(app: InnerApp, on: Boolean) {
        offApps = if (on) offApps - app else offApps + app
        prefs.offApps = offApps.map { it.name }.toSet()
    }

    /** Time zones on the clock app's world page. */
    val worldClocks = mutableStateListOf<String>().apply { addAll(prefs.worldClocks) }

    fun addWorldClock(zone: String) {
        if (zone in worldClocks) return
        worldClocks.add(zone); prefs.worldClocks = worldClocks.toList()
    }

    fun removeWorldClock(zone: String) {
        if (worldClocks.remove(zone)) prefs.worldClocks = worldClocks.toList()
    }

    /** Notes, newest first. */
    val notes = mutableStateListOf<QuickNote>().apply { addAll(prefs.notes.sortedByDescending { it.updated }) }

    /** Saves [text] as note [id] (0 = a new note) and moves it to the top; blank text deletes it. */
    fun saveNote(id: Long, text: String) {
        val old = notes.firstOrNull { it.id == id }
        if (old != null && old.text == text) return
        notes.removeAll { it.id == id }
        if (text.isNotBlank()) {
            val now = System.currentTimeMillis()
            notes.add(0, QuickNote(if (id == 0L) maxOf(now, (notes.maxOfOrNull { it.id } ?: 0L) + 1L) else id, text, now))
        }
        prefs.notes = notes.toList()
    }

    fun deleteNote(id: Long) {
        if (notes.removeAll { it.id == id }) prefs.notes = notes.toList()
    }

    /** Puts the Win Settings tile on Start the first time this version runs. */
    fun offerSettingsTile() {
        if (prefs.settingsTileAdded) return
        prefs.settingsTileAdded = true
        pin(SETTINGS_TILE, TileSize.Small)
    }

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

    /** Folder key -> app keys inside. */
    val folders = mutableStateMapOf<String, List<String>>().apply { putAll(prefs.folders) }

    /** Apps left out of the app list. */
    var hidden by mutableStateOf(prefs.hidden)
        private set

    fun setHidden(key: String, hide: Boolean) {
        hidden = if (hide) hidden + key else hidden - key
        prefs.hidden = hidden
    }

    /** Recently installed packages opened from the launcher (no more "new" label). */
    var opened by mutableStateOf(prefs.opened)
        private set

    fun markOpened(packageName: String) {
        if (packageName in opened) return
        opened = opened + packageName
        prefs.opened = opened
    }

    val people = mutableStateListOf<Person>().apply { addAll(prefs.people) }

    fun addPerson(p: Person) {
        if (people.any { it.lookup == p.lookup }) return
        people.add(p); prefs.people = people.toList()
    }

    fun removePerson(lookup: String) {
        if (people.removeAll { it.lookup == lookup }) prefs.people = people.toList()
    }

    private val _doubleTapLock = mutableStateOf(prefs.doubleTapLock)
    var doubleTapLock: Boolean
        get() = _doubleTapLock.value
        set(v) { _doubleTapLock.value = v; prefs.doubleTapLock = v }

    // Saved as false at once on a new install, so leaving mid-guide does not skip it next time
    private val _onboarded = mutableStateOf(prefs.onboarded).also { if (!it.value) prefs.onboarded = false }
    /** False while the first-run guide should show. */
    var onboarded: Boolean
        get() = _onboarded.value
        set(v) { _onboarded.value = v; prefs.onboarded = v }

    // Screen state, not saved
    var editingId by mutableStateOf<Long?>(null)
    var settingsOpen by mutableStateOf(false)
    /** The small app open over Start (its tile swung away to open it). */
    var innerApp by mutableStateOf<InnerApp?>(null)
    /** Win Settings page to open straight away (e.g. "weather" from the weather app), or null. */
    var settingsPage by mutableStateOf<String?>(null)
    /** Key of the app or tile whose edit page is open. */
    var editKey by mutableStateOf<String?>(null)
    /** Key of the folder whose contents are open. */
    var openFolder by mutableStateOf<String?>(null)
    var peopleOpen by mutableStateOf(false)
    /** While dragging in edit mode: the tile a drop would make a folder with. */
    var folderTarget by mutableStateOf<Long?>(null)
    var phase by mutableStateOf(Phase.Idle)
    var launchId by mutableStateOf<Long?>(null)
    val turnstile = Animatable(0f)
    /** Set when a tile launched an app; Start swings back in when the launcher returns. */
    var returnPending = false
    /** Set by onPause: the launcher really went behind the app a tile opened. */
    var leftAfterLaunch = false
    /** True between onStart and onStop. Repeating animations run only while this is true. */
    var visible by mutableStateOf(false)
    /** Bumped each time Home is pressed (or the home gesture made). */
    var homeSignal by mutableIntStateOf(0)
    /** The last Home came while Start was already in front: scroll back to the top. */
    var homeToTop = false
    /** Words from voice search, for the app list's search box. */
    var voiceQuery by mutableStateOf<String?>(null)
    /** Bumped on every onResume, to play the return turnstile and refresh the clock. */
    var resumeSignal by mutableIntStateOf(0)
    /** Length of the swing-in, worked out by Start from the current layout. */
    var inTotalMs = 400f
    var isDefaultHome by mutableStateOf(true)
    var notificationAccess by mutableStateOf(false)

    fun seed(defaults: List<Tile>) {
        tiles.clear(); tiles.addAll(defaults); save()
    }

    /** On Start as a tile, or inside a folder. */
    fun isPinned(key: String) = tiles.any { it.key == key } || folders.values.any { key in it }

    fun pin(key: String, size: TileSize = TileSize.Medium) {
        if (isPinned(key)) return
        tiles.add(Tile(nextId(), key, size)); save()
    }

    fun unpinKey(key: String) {
        val removed = tiles.removeAll { it.key == key }
        folders.filterValues { key in it }.keys.forEach { f -> takeOutOfFolder(f, key, putOnStart = false) }
        if (removed) save()
    }

    /** Unpinning a folder puts what was inside back on Start, where the folder was. */
    fun unpin(id: Long) {
        val i = tiles.indexOfFirst { it.id == id }
        if (i < 0) return
        val t = tiles.removeAt(i)
        if (isFolderKey(t.key)) {
            val inside = folders.remove(t.key).orEmpty()
            inside.filter { k -> tiles.none { it.key == k } }.forEachIndexed { n, k ->
                tiles.add((i + n).coerceAtMost(tiles.size), Tile(nextId() + n, k, TileSize.Medium))
            }
            customs.remove(t.key)
            saveFolders(); prefs.customs = customs.toMap()
        }
        if (editingId == id) editingId = null
        save()
    }

    /**
     * Drops tile [dragId] on tile [targetId]: onto a folder it goes inside; onto an app it makes a
     * new folder of the two, where the target was. Folders do not go inside folders.
     */
    fun dropIntoFolder(dragId: Long, targetId: Long) {
        val drag = tiles.firstOrNull { it.id == dragId } ?: return
        val ti = tiles.indexOfFirst { it.id == targetId }
        if (ti < 0 || dragId == targetId || isFolderKey(drag.key) || drag.key.startsWith("w:")) return
        val target = tiles[ti]
        if (isFolderKey(target.key)) {
            folders[target.key] = (folders[target.key].orEmpty() - drag.key) + drag.key
        } else {
            if (target.key.startsWith("w:")) return
            val key = FOLDER_PREFIX + nextId()
            folders[key] = listOf(target.key, drag.key)
            tiles[ti] = Tile(target.id, key, if (target.size == TileSize.Small) TileSize.Medium else target.size)
        }
        tiles.removeAll { it.id == dragId }
        if (editingId == dragId) editingId = targetId
        saveFolders(); save()
    }

    /**
     * Takes [key] out of folder [folder]; with [putOnStart] it becomes a tile right after the
     * folder. A folder left with one app turns back into that app's tile.
     */
    fun takeOutOfFolder(folder: String, key: String, putOnStart: Boolean = true) {
        val left = folders[folder].orEmpty() - key
        val fi = tiles.indexOfFirst { it.key == folder }
        if (putOnStart && tiles.none { it.key == key }) {
            tiles.add(if (fi < 0) tiles.size else fi + 1, Tile(nextId(), key, TileSize.Medium))
        }
        if (left.size <= 1) {
            folders.remove(folder)
            customs.remove(folder); prefs.customs = customs.toMap()
            val at = tiles.indexOfFirst { it.key == folder }
            if (at >= 0) {
                val last = left.firstOrNull()
                if (last != null && tiles.none { it.key == last }) tiles[at] = Tile(tiles[at].id, last, tiles[at].size)
                else tiles.removeAt(at)
            }
            if (openFolder == folder) openFolder = null
        } else {
            folders[folder] = left
        }
        saveFolders(); save()
    }

    private fun saveFolders() { prefs.folders = folders.toMap() }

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

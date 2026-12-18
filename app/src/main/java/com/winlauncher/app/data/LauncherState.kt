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
enum class InnerApp { Weather, Battery, Steps, Calendar, Clock, Storage, Music, Notifications, Quick, Notes, Calc, Phone, Messages, Data }

/**
 * Everything the screens read. Settings write through to [Prefs] when set;
 * the rest (edit mode, animation phase, open pages) lives only while the launcher runs.
 */
/** A tile just unpinned: where it was, and (for a folder) its apps and look, so undo can restore it. */
data class Unpinned(val tile: Tile, val index: Int, val folderApps: List<String>?, val custom: AppCustom?, val label: String)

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

    private val _refreshMode = mutableStateOf(prefs.refreshMode)
    var refreshMode: RefreshMode
        get() = _refreshMode.value
        set(v) { _refreshMode.value = v; prefs.refreshMode = v }

    private val _tileMotion = mutableStateOf(prefs.tileMotion)
    var tileMotion: String
        get() = _tileMotion.value
        set(v) { _tileMotion.value = v; prefs.tileMotion = v }
    private val _newsTiles = mutableStateOf(prefs.newsTiles)
    var newsTiles: Boolean
        get() = _newsTiles.value
        set(v) { _newsTiles.value = v; prefs.newsTiles = v }
    private val _idleTiles = mutableStateOf(prefs.idleTiles)
    var idleTiles: Boolean
        get() = _idleTiles.value
        set(v) { _idleTiles.value = v; prefs.idleTiles = v }
    private val _photosBackdrop = mutableStateOf(prefs.photosBackdrop)
    var photosBackdrop: Boolean
        get() = _photosBackdrop.value
        set(v) { _photosBackdrop.value = v; prefs.photosBackdrop = v }

    private val _photoMosaic = mutableStateOf(prefs.photoMosaic)
    var photoMosaic: Boolean
        get() = _photoMosaic.value
        set(v) { _photoMosaic.value = v; prefs.photoMosaic = v }
    private val _photoMotion = mutableStateOf(prefs.photoMotion)
    var photoMotion: Boolean
        get() = _photoMotion.value
        set(v) { _photoMotion.value = v; prefs.photoMotion = v }

    private val _topSpace = mutableIntStateOf(prefs.topSpace)
    var topSpace: Int
        get() = _topSpace.intValue
        set(v) { _topSpace.intValue = v; prefs.topSpace = v }

    private val _tileTint = mutableIntStateOf(prefs.tileTint)
    var tileTint: Int
        get() = _tileTint.intValue
        set(v) { _tileTint.intValue = v.coerceIn(0, 100); prefs.tileTint = v.coerceIn(0, 100) }

    private val _tileGap = mutableIntStateOf(prefs.tileGap)
    var tileGap: Int
        get() = _tileGap.intValue
        set(v) { _tileGap.intValue = v; prefs.tileGap = v }

    private val _parallax = mutableStateOf(prefs.parallax)
    var parallax: Boolean
        get() = _parallax.value
        set(v) { _parallax.value = v; prefs.parallax = v }

    private val _lockScreen = mutableStateOf(prefs.lockScreen)
    var lockScreen: Boolean
        get() = _lockScreen.value
        set(v) { _lockScreen.value = v; prefs.lockScreen = v }
    private val _lockPicture = mutableStateOf(prefs.lockPicture)
    var lockPicture: String
        get() = _lockPicture.value
        set(v) { _lockPicture.value = v; prefs.lockPicture = v }
    private val _lockMusic = mutableStateOf(prefs.lockMusic)
    var lockMusic: Boolean
        get() = _lockMusic.value
        set(v) { _lockMusic.value = v; prefs.lockMusic = v }
    private val _lockEvent = mutableStateOf(prefs.lockEvent)
    var lockEvent: Boolean
        get() = _lockEvent.value
        set(v) { _lockEvent.value = v; prefs.lockEvent = v }
    private val _lockCounts = mutableStateOf(prefs.lockCounts)
    var lockCounts: Boolean
        get() = _lockCounts.value
        set(v) { _lockCounts.value = v; prefs.lockCounts = v }
    private val _lockWeather = mutableStateOf(prefs.lockWeather)
    var lockWeather: Boolean
        get() = _lockWeather.value
        set(v) { _lockWeather.value = v; prefs.lockWeather = v }
    private val _lockSteps = mutableStateOf(prefs.lockSteps)
    var lockSteps: Boolean
        get() = _lockSteps.value
        set(v) { _lockSteps.value = v; prefs.lockSteps = v }
    private val _lockCharging = mutableStateOf(prefs.lockCharging)
    var lockCharging: Boolean
        get() = _lockCharging.value
        set(v) { _lockCharging.value = v; prefs.lockCharging = v }
    private val _lockAlarm = mutableStateOf(prefs.lockAlarm)
    var lockAlarm: Boolean
        get() = _lockAlarm.value
        set(v) { _lockAlarm.value = v; prefs.lockAlarm = v }
    private val _lockIcons = mutableStateOf(prefs.lockIcons)
    var lockIcons: String
        get() = _lockIcons.value
        set(v) { _lockIcons.value = v; prefs.lockIcons = v }

    private val _dataLimitMb = mutableIntStateOf(prefs.dataLimitMb)
    var dataLimitMb: Int
        get() = _dataLimitMb.intValue
        set(v) { _dataLimitMb.intValue = v; prefs.dataLimitMb = v }

    private val _dataCycleDay = mutableIntStateOf(prefs.dataCycleDay)
    var dataCycleDay: Int
        get() = _dataCycleDay.intValue
        set(v) { _dataCycleDay.intValue = v; prefs.dataCycleDay = v }

    /** How far Start is scrolled, 0 at the top to 1 at the bottom; the moving picture follows it. Not saved. */
    var startScroll by androidx.compose.runtime.mutableFloatStateOf(0f)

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

    private val _quickOrder = mutableStateOf(prefs.quickOrder)
    var quickOrder: List<String>
        get() = _quickOrder.value
        set(v) { _quickOrder.value = v; prefs.quickOrder = v }

    private val _letterSquare = mutableStateOf(prefs.letterSquare)
    /** The accent letter square on All apps' right edge while scrolling (the sticky letters show it anyway). */
    var letterSquare: Boolean
        get() = _letterSquare.value
        set(v) { _letterSquare.value = v; prefs.letterSquare = v }
    private val _haptics = mutableStateOf(prefs.haptics.also { com.winlauncher.app.core.Haptics.level = it })
    /** Haptics strength, 0 off .. 3 strong; also sets [com.winlauncher.app.core.Haptics.level]. */
    var haptics: Int
        get() = _haptics.value
        set(v) { _haptics.value = v; prefs.haptics = v; com.winlauncher.app.core.Haptics.level = v }
    private val _hapticsOff = mutableStateOf(prefs.hapticsOff.also { com.winlauncher.app.core.Haptics.off = it })
    /** Haptic areas switched off (Win Settings > haptics); also sets [com.winlauncher.app.core.Haptics.off]. */
    var hapticsOff: Set<String>
        get() = _hapticsOff.value
        set(v) { _hapticsOff.value = v; prefs.hapticsOff = v; com.winlauncher.app.core.Haptics.off = v }
    private val _portraitOnly = mutableStateOf(prefs.portraitOnly)
    /** Start (and the launcher's own apps) stay upright, as on Windows Phone: no rotate button from Android. */
    var portraitOnly: Boolean
        get() = _portraitOnly.value
        set(v) { _portraitOnly.value = v; prefs.portraitOnly = v }
    private val _mediaControls = mutableStateOf(prefs.mediaControls)
    /** The song and its previous / play / next buttons in the action center. */
    var mediaControls: Boolean
        get() = _mediaControls.value
        set(v) { _mediaControls.value = v; prefs.mediaControls = v }
    private val _winStatusBar = mutableStateOf(prefs.winStatusBar)
    /** Win Launcher's own Windows Phone status bar on its own screens, in place of Android's. */
    var winStatusBar: Boolean
        get() = _winStatusBar.value
        set(v) { _winStatusBar.value = v; prefs.winStatusBar = v }
    private val _brightnessSlider = mutableStateOf(prefs.brightnessSlider)
    var brightnessSlider: Boolean
        get() = _brightnessSlider.value
        set(v) { _brightnessSlider.value = v; prefs.brightnessSlider = v }

    private val _updateSeen = mutableStateOf(prefs.updateSeen)
    var updateSeen: String
        get() = _updateSeen.value
        set(v) { _updateSeen.value = v; prefs.updateSeen = v }

    /** Small apps the user turned off in Win Settings. */
    var offApps by mutableStateOf(prefs.offApps.mapNotNull { n -> InnerApp.entries.firstOrNull { it.name == n } }.toSet())
        private set

    /** The messaging app starts off (it needs SMS access): its own switch, not in [offApps]. */
    private val _messagesOn = mutableStateOf(prefs.messagesOn)

    fun isOn(app: InnerApp) = if (app == InnerApp.Messages) _messagesOn.value else app !in offApps

    fun setOn(app: InnerApp, on: Boolean) {
        if (app == InnerApp.Messages) { _messagesOn.value = on; prefs.messagesOn = on; return }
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

    /** Sets the live tile motion for every tile at once: tiles' own choices are dropped. */
    fun setMotionForAll(v: String) {
        tileMotion = v
        customs.keys.toList().forEach { k -> customs[k]?.let { c -> if (c.anim != null) setCustom(k, c.copy(anim = null)) } }
    }

    /** Sets "animate with news" for every tile at once: tiles' own choices are dropped. */
    fun setNewsForAll(on: Boolean) {
        newsTiles = on
        customs.keys.toList().forEach { k -> customs[k]?.let { c -> if (c.news != null) setCustom(k, c.copy(news = null)) } }
    }

    /** Sets "animate with nothing new" for every tile at once: tiles' own choices are dropped. */
    fun setIdleForAll(on: Boolean) {
        idleTiles = on
        customs.keys.toList().forEach { k -> customs[k]?.let { c -> if (c.idle != null) setCustom(k, c.copy(idle = null)) } }
    }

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

    /** Win Launcher's own apps that also show in the app list (Win Settings > app list). */
    var listedBuiltIns by mutableStateOf(prefs.listedBuiltIns)
        private set

    fun setListed(key: String, on: Boolean) {
        listedBuiltIns = if (on) listedBuiltIns + key else listedBuiltIns - key
        prefs.listedBuiltIns = listedBuiltIns
    }

    private val _lockHidden = mutableStateOf(prefs.lockHidden)
    var lockHidden: Boolean
        get() = _lockHidden.value
        set(v) { _lockHidden.value = v; prefs.lockHidden = v }

    /** A contact tile was tapped: its call / message menu is open. */
    var contactMenu by mutableStateOf<Person?>(null)

    /** Unlocked with the phone's lock since Win Launcher came to the front; locks again when it leaves. */
    var hiddenUnlocked by mutableStateOf(false)

    /** Hidden apps may be shown now (search results, the hidden apps page). */
    val hiddenVisible: Boolean get() = !lockHidden || hiddenUnlocked

    fun setHidden(key: String, hide: Boolean) {
        hidden = if (hide) hidden + key else hidden - key
        prefs.hidden = hidden
    }

    /** Recently installed packages opened from the launcher (no more "new" label). */
    var opened by mutableStateOf(prefs.opened)
        private set

    /** Apps opened lately, newest first, 8 at most. */
    var recents by mutableStateOf(prefs.recents)
        private set

    /** When each app was last opened from the launcher (60 newest). */
    var lastOpened by mutableStateOf(prefs.lastOpened)
        private set
    var gamesAdded by mutableStateOf(prefs.gamesAdded)
        private set
    var gamesRemoved by mutableStateOf(prefs.gamesRemoved)
        private set

    /** In the games hub: games the phone knows as games, plus those added by hand, minus those taken out. */
    fun isGame(app: com.winlauncher.app.core.AppItem): Boolean =
        app.key !in gamesRemoved && (app.isGame || app.key in gamesAdded)

    fun setGame(key: String, on: Boolean) {
        gamesAdded = if (on) gamesAdded + key else gamesAdded - key
        gamesRemoved = if (on) gamesRemoved - key else gamesRemoved + key
        prefs.gamesAdded = gamesAdded
        prefs.gamesRemoved = gamesRemoved
    }

    private val _gamesInList = mutableStateOf(prefs.gamesInList)
    var gamesInList: Boolean
        get() = _gamesInList.value
        set(v) { _gamesInList.value = v; prefs.gamesInList = v }

    private val _photosApp = mutableStateOf(prefs.photosApp)
    /** The package the photos tile opens; empty = the phone's own gallery. */
    var photosApp: String
        get() = _photosApp.value
        set(v) { _photosApp.value = v; prefs.photosApp = v }

    fun noteLaunch(key: String) {
        val now = System.currentTimeMillis()
        lastOpened = (lastOpened + (key to now)).entries.sortedByDescending { it.value }.take(60).associate { it.key to it.value }
        prefs.lastOpened = lastOpened
        val next = (listOf(key) + recents.filter { it != key }).take(8)
        if (next == recents) return
        recents = next
        prefs.recents = next
    }

    private val _musicLibrary = mutableStateOf(prefs.musicLibrary)
    /** The app whose library the music page shows (a package); "" = the player used last, else the first that lets Win Launcher in. */
    var musicLibrary: String
        get() = _musicLibrary.value
        set(v) { _musicLibrary.value = v; prefs.musicLibrary = v }
    private val _playerArt = mutableStateOf(prefs.playerArt)
    var playerArt: Boolean
        get() = _playerArt.value
        set(v) { _playerArt.value = v; prefs.playerArt = v }

    private val _tileArt = mutableStateOf(prefs.tileArt)
    var tileArt: Boolean
        get() = _tileArt.value
        set(v) { _tileArt.value = v; prefs.tileArt = v }

    private val _seeThroughColours = mutableStateOf(prefs.seeThroughColours)
    var seeThroughColours: Boolean
        get() = _seeThroughColours.value
        set(v) { _seeThroughColours.value = v; prefs.seeThroughColours = v }

    private val _showRecents = mutableStateOf(prefs.showRecents)
    var showRecents: Boolean
        get() = _showRecents.value
        set(v) { _showRecents.value = v; prefs.showRecents = v }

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

    private val _lockMethod = mutableStateOf(LockMethod.from(prefs.lockMethod))
    var lockMethod: LockMethod
        get() = _lockMethod.value
        set(v) { _lockMethod.value = v; prefs.lockMethod = v.id }
    /** The "screen off" lock is waiting for the screen to go off: Start is covered in black. Not saved. */
    var blackout by mutableStateOf(false)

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
    /** A number the messaging app opens at (from a contact card or a contact tile's menu); it clears it. */
    var messagesTo by mutableStateOf<String?>(null)

    /** Opens the launcher's messaging app at the conversation with [number]. */
    fun openMessages(number: String) {
        messagesTo = number
        innerApp = InnerApp.Messages
    }
    /** The action center (quick settings and notifications), pulled down over Start. */
    var actionCenterOpen by mutableStateOf(false)
    /** Win Settings page to open straight away (e.g. "weather" from the weather app), or null. */
    var settingsPage by mutableStateOf<String?>(null)
    /** Key of the app or tile whose edit page is open. */
    var editKey by mutableStateOf<String?>(null)
    /** Key of the folder open on Start (swung down under its row). */
    var openFolder by mutableStateOf<String?>(null)
    /** Key of the folder whose app picker (the + in an open folder) is showing. */
    var pickFolder by mutableStateOf<String?>(null)
    /** In edit mode: the tile whose size picker is showing. */
    var sizingId by mutableStateOf<Long?>(null)
    var peopleOpen by mutableStateOf(false)
    /** 0..1 while Home closes the launcher's own apps: their pages turn away before they go. */
    var homeExit by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** The games hub (from All apps or the games tile). */
    var gamesOpen by mutableStateOf(false)
    /** The menu from holding an empty spot on Start: add a widget, add a tile, Win Settings. */
    var startMenuOpen by mutableStateOf(false)
    /** The app list's held row (its menu is open): the other rows sink back meanwhile. */
    var heldRow by mutableStateOf<String?>(null)
    /** Win Launcher's own widget list (hold an empty spot on Start, or Win Settings > applications). */
    var widgetPickerOpen by mutableStateOf(false)
    /** The launcher's own photos hub (the photos tile, when Win Settings > photos says so). */
    var photosOpen by mutableStateOf(false)
    /** The person whose contact card is open (from the people hub or a contact tile). */
    var personCard by mutableStateOf<Person?>(null)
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
    /** Bumped each time the launcher's window gets the focus: Start really is in front then. */
    var focusSignal by mutableIntStateOf(0)
    /** Bumped when the window's open animation has finished (onEnterAnimationComplete). */
    var enterDoneSignal by mutableIntStateOf(0)
    /** All apps is the page showing (kept up to date by LauncherRoot). */
    var onAppsPage = false
    /** The return swing-in plays on the All apps list, not on Start (Start stays still, off screen). */
    var swingList by mutableStateOf(false)
    /** The open animation finished since Start last left the screen. */
    var enterDone = false
    /** Length of the swing-in, worked out by Start from the current layout. */
    var inTotalMs = 400f
    /** Length of the swing-away when a tile opens something, worked out by Start from the current layout. */
    var outTotalMs = 400f
    /** Bumped by each swing-in, so an older one that was cut short does not settle the newer one's tiles. */
    var swingGen = 0
    var isDefaultHome by mutableStateOf(true)
    var notificationAccess by mutableStateOf(false)

    fun seed(defaults: List<Tile>) {
        tiles.clear(); tiles.addAll(defaults); save()
    }

    /** On Start as a tile, or inside a folder. */
    fun isPinned(key: String) = tiles.any { it.key == key } || folders.values.any { key in it }

    /** A tile of its own on Start (an app only inside a folder is not). */
    fun isOnStart(key: String) = tiles.any { it.key == key }

    /** Pins [key] as its own tile, also when it is already inside a folder (it then shows in both places). */
    fun pin(key: String, size: TileSize = TileSize.Medium) {
        if (isOnStart(key)) return
        tiles.add(Tile(nextId(), key, size)); save()
    }

    /** Takes [key]'s own tile off Start; a copy inside a folder stays there. */
    fun unpinTile(key: String) {
        if (tiles.removeAll { it.key == key }) save()
    }

    fun unpinKey(key: String) {
        val removed = tiles.removeAll { it.key == key }
        folders.filterValues { key in it }.keys.forEach { f -> takeOutOfFolder(f, key, putOnStart = false) }
        if (removed) save()
    }

    /** Unpinning a folder removes it; the apps that were inside stay in the app list. */
    /** The tile last unpinned from Start, with what is needed to put it back; null once undo is gone. */
    var lastUnpinned by mutableStateOf<Unpinned?>(null)

    /** Puts the last unpinned tile back where it was, with its folder apps and its name and colours. */
    fun undoUnpin() {
        val u = lastUnpinned ?: return
        lastUnpinned = null
        if (tiles.any { it.key == u.tile.key }) return
        tiles.add(u.index.coerceIn(0, tiles.size), u.tile)
        u.folderApps?.let { folders[u.tile.key] = it; saveFolders() }
        u.custom?.let { customs[u.tile.key] = it; prefs.customs = customs.toMap() }
        save()
    }

    fun unpin(id: Long, label: String = "") {
        val i = tiles.indexOfFirst { it.id == id }
        if (i < 0) return
        val t = tiles.removeAt(i)
        lastUnpinned = Unpinned(t, i, folders[t.key], customs[t.key], label)
        if (isFolderKey(t.key)) {
            folders.remove(t.key)
            customs.remove(t.key)
            if (openFolder == t.key) openFolder = null
            saveFolders(); prefs.customs = customs.toMap()
        }
        if (editingId == id) editingId = null
        save()
    }

    /**
     * A new folder tile at the end of Start, named [name], holding [keys] (from Win Settings,
     * add a tile). Folders are only made this way: dropping a tile on another just moves it.
     */
    fun addFolder(name: String, size: TileSize, keys: List<String>) {
        val key = FOLDER_PREFIX + nextId()
        folders[key] = keys.distinct()
        if (name.isNotBlank()) customs[key] = AppCustom(label = name.trim())
        prefs.customs = customs.toMap()
        tiles.add(Tile(nextId() + 1, key, size))
        saveFolders(); save()
    }

    /**
     * Sets what folder [folder] holds to [keys] (the ticks in its app picker): apps already in it
     * keep their place, new ones go at the end.
     */
    fun setFolderApps(folder: String, keys: Collection<String>) {
        if (folder !in folders) return
        val now = folders[folder].orEmpty()
        folders[folder] = now.filter { it in keys } + keys.filter { it !in now }.distinct()
        saveFolders()
    }

    /**
     * Takes [key] out of folder [folder]; with [putOnStart] it becomes a tile right after the
     * folder. The folder stays, even empty: it goes only when unpinned.
     */
    fun takeOutOfFolder(folder: String, key: String, putOnStart: Boolean = false) {
        val fi = tiles.indexOfFirst { it.key == folder }
        if (putOnStart && tiles.none { it.key == key }) {
            tiles.add(if (fi < 0) tiles.size else fi + 1, Tile(nextId(), key, TileSize.Medium))
            save()
        }
        if (folder in folders) folders[folder] = folders[folder].orEmpty() - key
        saveFolders()
    }

    /**
     * Saves the order of the apps in folder [folder] after one was dragged in its edit mode: [shown] is
     * the new order of the apps on screen; any key not shown (an app since uninstalled) stays at the end.
     */
    fun reorderFolder(folder: String, shown: List<String>) {
        val now = folders[folder] ?: return
        folders[folder] = shown.filter { it in now } + now.filter { it !in shown }
        saveFolders()
    }

    private fun saveFolders() { prefs.folders = folders.toMap() }

    fun resize(id: Long) {
        val i = tiles.indexOfFirst { it.id == id }
        if (i < 0) return
        tiles[i] = tiles[i].copy(size = tiles[i].size.next()); save()
    }

    /** Gives tile [id] the size picked in edit mode. */
    fun setSize(id: Long, size: TileSize) {
        val i = tiles.indexOfFirst { it.id == id }
        if (i < 0 || tiles[i].size == size) return
        tiles[i] = tiles[i].copy(size = size); save()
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

/**
 * How double-tap-to-lock turns the screen off.
 * [Screen]: black at once, Android's own timeout locks a few seconds later (fingerprint and banking apps fine).
 * [Access]: an accessibility service presses the lock action, instantly (some banking apps object).
 * [Admin]: device admin, instantly (the next unlock needs the PIN, and many banking apps refuse to open).
 */
enum class LockMethod(val id: String) {
    Screen("screen"), Access("access"), Admin("admin");

    companion object {
        fun from(id: String): LockMethod = entries.firstOrNull { it.id == id } ?: Screen
    }
}

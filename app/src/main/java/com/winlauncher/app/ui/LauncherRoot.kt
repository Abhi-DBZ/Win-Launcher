package com.winlauncher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import com.winlauncher.app.core.AppItem
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.LiveInfo
import com.winlauncher.app.core.WeatherRepository
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.Phase
import com.winlauncher.app.data.InnerApp
import com.winlauncher.app.core.Updater
import com.winlauncher.app.core.UpdateState
import com.winlauncher.app.data.Background
import com.winlauncher.app.data.Person
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import androidx.compose.runtime.key
import kotlinx.coroutines.delay

/** What the screens ask the activity to do. */
interface LauncherActions {
    /** Handles a tap that opens no other app (asks for a permission, picks photos...): no turnstile then. */
    fun tapInPlace(m: TileModel): Boolean
    /** Opens what a tile stands for; false when nothing could be opened. */
    fun openTile(m: TileModel): Boolean
    fun openApp(app: AppItem)
    fun pickPhoto()
    /** Picks one picture from the gallery for a tile's icon; nothing happens when it is cancelled. */
    fun pickIconPicture(onPicked: (android.net.Uri) -> Unit)
    fun pickTilePhotos()
    /** Adds pictures to the photos tile's (up to 10 in all) instead of replacing them. */
    fun addTilePhotos()
    /** Takes one picture (by its place on the tile) off the photos tile. */
    fun removeTilePhoto(index: Int)
    fun requestPermission(permission: String)
    /** Asks for several permissions in a row (Win Settings > permissions > allow all). */
    fun requestPermissions(permissions: List<String>)
    fun openNotificationAccess()
    fun openHomeSettings()
    fun openUrl(url: String)
    fun setDarkBars(dark: Boolean)
    /** Hides Android's status bar on Win Launcher's screens while its own one is on (a swipe from the top shows it for a moment). */
    fun setWinStatusBar(on: Boolean)
    /** Adds a favourite contact to the people tile (contact picker). */
    fun pickPerson()
    fun openPerson(person: Person)
    /** Opens the phone's widget list; the widget picked goes on Start as a tile. */
    fun pickWidget()
    /** The phone's own widget list (the app bar of Win Launcher's widget list). */
    fun pickWidgetSystem()
    /** Puts [provider]'s widget on Start: asks Android once to allow it, then the widget's own setup if it has one. */
    fun addWidget(provider: android.content.ComponentName, profile: android.os.UserHandle)
    /** The view of a widget tile (made once, then reused), or null if the widget is gone. */
    fun widgetView(id: Int): android.view.View?
    /** Picks one contact and pins them to Start as their own tile. */
    fun pickContactTile()
    fun exportBackup()
    fun importBackup()
    /** Turns double-tap-to-lock on (asks for the screen-lock admin) or off (gives it back). */
    fun setLockEnabled(enabled: Boolean)
    /** Picks how double-tap-to-lock locks; gives the device admin back when leaving it. */
    fun setLockMethod(method: com.winlauncher.app.data.LockMethod)
    fun lockScreen()
    /** Takes the black cover of the "screen off" lock away (a touch on it) and puts the screen timeout back. */
    fun endBlackout()
    /** Shows the phone's wallpaper behind the launcher window, or a solid colour. */
    fun setShowWallpaper(show: Boolean)
    /** Portrait only, or turning with the phone. */
    fun setPortraitOnly(on: Boolean)
    /** The launcher's own app behind a tile (weather, battery, steps, calendar), or null. */
    fun innerAppFor(m: TileModel): InnerApp?
    /** Starts an activity; false when nothing on the phone can handle it. */
    /** Asks for the phone's fingerprint, face or PIN (none set: at once), then runs [onOk]. */
    fun unlockHidden(onOk: () -> Unit)
    fun startIntent(intent: android.content.Intent): Boolean
    /** Calls [number] at once (asks for the call permission the first time; no permission: the dialer with it filled in). */
    fun callNumber(number: String)
    fun openCalendarApp()
    /** Speech to text; the words land in the app list's search. */
    fun voiceSearch()
    fun webSearch(query: String)
    fun mediaPlayPause()
    fun mediaNext()
    fun mediaPrevious()
    /** Opens what a notification leads to (or its app), from the notifications page. */
    fun openNotification(item: com.winlauncher.app.service.NotifItem)
    /** Asks Android to delete a photo or video (it shows its own confirmation); [onDone] says if it went. */
    fun deleteMedia(uris: List<android.net.Uri>, onDone: (Boolean) -> Unit)
    val updater: Updater
    val version: String
}

@Composable
fun LauncherRoot(state: LauncherState, repo: AppRepository, live: LiveInfo, weather: WeatherRepository, actions: LauncherActions) {
    val palette = paletteOf(state.background.resolved(androidx.compose.foundation.isSystemInDarkTheme()), state.accent)
    val pager = rememberPagerState { 2 }
    val startScroll = rememberScrollState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val apps by repo.apps.collectAsState()
    val updateState by actions.updater.state.collectAsState()
    // Keeps the edit page drawn while it fades out
    val lastEditKey = remember { mutableStateOf<String?>(null) }
    val lastPick = remember { mutableStateOf<String?>(null) }

    /** Closes the small app; the tiles swing back in (see the effect on [anyPage] below). */
    fun closeInner() {
        state.innerApp = null
    }

    /**
     * Opens one of the launcher's own pages from Start as an app opens: the tiles swing away first (the tapped one
     * last), then the page turns in. From All apps, or with animations off, it just opens.
     */
    fun openOverStart(tileId: Long?, open: () -> Unit) {
        if (!state.animations || pager.currentPage != 0 || state.phase != Phase.Idle) { open(); return }
        scope.launch {
            try {
                state.launchId = tileId
                state.phase = Phase.Out
                state.turnstile.snapTo(0f)
                state.turnstile.animateTo(state.outTotalMs, tween(state.outTotalMs.toInt(), easing = LinearEasing))
            } finally {
                open()
            }
        }
    }

    // The last of the launcher's own pages closed (back, Home, or its own close): Start's tiles swing back in, or the
    // All apps list if that is where it was opened, just as when coming back from another app
    val anyPage = state.innerApp != null || state.settingsOpen || state.peopleOpen || state.gamesOpen || state.photosOpen || state.widgetPickerOpen || state.personCard != null
    val hadPage = remember { booleanArrayOf(false) }
    // Set while Home closes the pages: Home always lands on Start, so Start swings in even from All apps
    val homeClosing = remember { booleanArrayOf(false) }
    LaunchedEffect(anyPage) {
        if (anyPage) { hadPage[0] = true; return@LaunchedEffect }
        if (!hadPage[0]) return@LaunchedEffect
        hadPage[0] = false
        state.swingList = !homeClosing[0] && pager.currentPage == 1 && state.phase == Phase.Idle
        homeClosing[0] = false
        swingIn(state)
    }

    // Registered first, so the screens' own back handlers (jump grid, settings pages) win
    BackHandler {
        when {
            state.actionCenterOpen -> state.actionCenterOpen = false
            state.editKey != null -> state.editKey = null
            state.pickFolder != null -> state.pickFolder = null
            state.openFolder != null -> state.openFolder = null
            state.widgetPickerOpen -> state.widgetPickerOpen = false
            state.personCard != null -> state.personCard = null
            state.gamesOpen -> state.gamesOpen = false
            state.photosOpen -> state.photosOpen = false
            state.peopleOpen -> state.peopleOpen = false
            state.settingsOpen -> state.settingsOpen = false
            state.innerApp != null -> closeInner()
            state.editingId != null -> state.editingId = null
            pager.currentPage == 1 -> scope.launch { pager.animateScrollToPage(0) }
            else -> scope.launch { startScroll.animateScrollTo(0) }
        }
    }

    LaunchedEffect(palette.dark) { actions.setDarkBars(palette.dark) }
    LaunchedEffect(state.winStatusBar) { actions.setWinStatusBar(state.winStatusBar) }
    val wallpaper = state.background == Background.Wallpaper
    LaunchedEffect(wallpaper) { actions.setShowWallpaper(wallpaper) }
    LaunchedEffect(state.portraitOnly) { actions.setPortraitOnly(state.portraitOnly) }

    // Home pressed while already home: close everything and go to the top of Start
    LaunchedEffect(state.homeSignal) {
        if (state.homeSignal == 0) return@LaunchedEffect
        // Back from an app by the home gesture: it arrives as the finger lifts, while the phone's own close
        // animation still plays, well before the focus (on ColorOS ~1 s later, a black gap). Swing in now.
        if (state.returnPending) {
            state.returnPending = false
            // Home always lands on Start, so Start swings in even if the app was opened from All apps
            state.swingList = false
            scope.launch { swingIn(state) }
        }
        state.editKey = null
        state.editingId = null
        state.openFolder = null
        state.pickFolder = null
        state.startMenuOpen = false
        state.actionCenterOpen = false
        // The launcher's own apps (small apps, hubs, contact card, Win Settings) turn away as with back, then close
        val pagesOpen = state.innerApp != null || state.settingsOpen || state.peopleOpen || state.gamesOpen || state.photosOpen || state.widgetPickerOpen || state.personCard != null
        if (pagesOpen) homeClosing[0] = true
        try {
            if (pagesOpen && state.animations) {
                androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween(PAGE_OUT_MS, easing = LinearEasing)) { v, _ -> state.homeExit = v }
            }
        } finally {
            state.settingsOpen = false
            state.widgetPickerOpen = false
            state.peopleOpen = false
            state.gamesOpen = false
            state.photosOpen = false
            state.personCard = null
            if (state.innerApp != null) closeInner()
            state.homeExit = 0f
        }
        // Home while Start was in front: back to the top. Coming back from an app: Start stays where it was.
        if (state.homeToTop) {
            if (pager.currentPage != 0) pager.animateScrollToPage(0) else startScroll.animateScrollTo(0)
        } else if (pager.currentPage != 0) pager.scrollToPage(0)
    }

    // Back from an app by back (no home intent): the tiles swing back in once Start is really in front (it has
    // the focus). A home swipe resumes Start while the app still covers it, so swinging on resume played unseen.
    // The focus comes as the app starts closing, so the swing-in waits for the end of the close animation
    // (or 450 ms at most, should the phone not report it), else it plays while the phone is still closing the app.
    LaunchedEffect(state.focusSignal) {
        if (!state.returnPending) return@LaunchedEffect
        if (!state.enterDone) {
            val seen = state.enterDoneSignal
            var waited = 0
            while (waited < 450 && state.enterDoneSignal == seen && state.returnPending) { delay(15); waited += 15 }
        }
        if (!state.returnPending) return@LaunchedEffect
        state.returnPending = false
        swingIn(state)
    }
    // Safety net: should the focus never come, Start does not stay swung away and untouchable
    LaunchedEffect(state.resumeSignal) {
        if (!state.returnPending) return@LaunchedEffect
        delay(2500)
        if (state.returnPending && state.visible) {
            state.returnPending = false
            swingIn(state)
        }
    }

    fun launchTile(m: TileModel, outTotal: Float) {
        // A light tick for every tile tapped (apps, folders, the launcher's own pages)
        com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Tick, com.winlauncher.app.core.HapticArea.Start)
        // Win Settings, people and games open as the launcher's own pages: the tiles swing away first
        if (m.tile.key == com.winlauncher.app.data.SETTINGS_TILE || m.tile.key == com.winlauncher.app.data.PEOPLE_TILE ||
            m.tile.key == com.winlauncher.app.data.GAMES_TILE ||
            (m.tile.key == com.winlauncher.app.data.PHOTOS_TILE && state.photosApp == com.winlauncher.app.data.PHOTOS_BUILTIN) ||
            (m.tile.key == com.winlauncher.app.data.WEATHER_TILE && !weather.hasPlace)
        ) {
            openOverStart(m.tile.id) { actions.tapInPlace(m) }
            return
        }
        if (actions.tapInPlace(m)) return
        // The launcher's own apps: the tiles swing away and stay away while the app is open
        actions.innerAppFor(m)?.let { app ->
            // The notifications and quick settings tiles open the action center, over Start
            if (app == com.winlauncher.app.data.InnerApp.Notifications || app == com.winlauncher.app.data.InnerApp.Quick) {
                state.actionCenterOpen = true
                return
            }
            scope.launch {
                try {
                    if (state.animations) {
                        state.launchId = m.tile.id
                        state.phase = Phase.Out
                        state.turnstile.snapTo(0f)
                        state.turnstile.animateTo(outTotal, tween(outTotal.toInt(), easing = LinearEasing))
                    }
                } finally {
                    state.innerApp = app
                }
            }
            return
        }
        scope.launch {
            try {
                if (state.animations) {
                    state.launchId = m.tile.id
                    state.phase = Phase.Out
                    state.turnstile.snapTo(0f)
                    state.turnstile.animateTo(outTotal, tween(outTotal.toInt(), easing = LinearEasing))
                }
                state.leftAfterLaunch = false
                val opened = actions.openTile(m)
                if (opened && state.animations) {
                    state.returnPending = true
                    // The launcher normally goes behind the app within a moment. If it never does
                    // (the app opened as a small window, or refused), swing back in instead of
                    // leaving Start blank and still.
                    delay(2000)
                    if (state.returnPending && !state.leftAfterLaunch) {
                        state.returnPending = false
                        swingIn(state)
                    }
                }
            } finally {
                // Whatever happened (cancelled, failed, nothing opened), Start must end up usable
                if (!state.returnPending && state.phase == Phase.Out) settle(state)
            }
        }
    }

    // Made once: a new function on each redraw would redraw all of Start (and cost battery)
    val widgetHost = remember(actions) { { id: Int -> actions.widgetView(id) } }
    val homeExit = remember(state) { { state.homeExit } }
    CompositionLocalProvider(LocalPalette provides palette, LocalWidgetHost provides widgetHost, LocalHomeExit provides homeExit) {
        // Wallpaper mode: the window is see-through and Start paints black around its tiles itself
        BoxWithConstraints(Modifier.fillMaxSize().background(if (wallpaper) Color.Transparent else palette.bg)) {
            val screen = IntSize(constraints.maxWidth, constraints.maxHeight)
            CompositionLocalProvider(LocalScreenSize provides screen) {
                SideEffect { state.onAppsPage = pager.currentPage == 1 }
                HorizontalPager(
                    state = pager,
                    userScrollEnabled = state.editingId == null && state.phase == Phase.Idle && state.pickFolder == null && !state.peopleOpen &&
                        !state.gamesOpen && !state.photosOpen && state.personCard == null,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    if (page == 0) {
                        StartScreen(
                            state = state,
                            // Live tiles and photos move only while Start is really on screen
                            active = state.visible && state.onboarded && pager.currentPage == 0 &&
                                !state.settingsOpen && state.editKey == null &&
                                state.pickFolder == null && !state.peopleOpen && state.innerApp == null && !state.actionCenterOpen &&
                                !state.gamesOpen && !state.photosOpen && state.personCard == null,
                            repo = repo,
                            live = live,
                            weather = weather,
                            apps = apps,
                            scroll = startScroll,
                            onTileLaunch = ::launchTile,
                            onOpenApp = actions::openApp,
                            onOpenApps = { state.editingId = null; scope.launch { pager.animateScrollToPage(1) } },
                            onOpenHomeSettings = actions::openHomeSettings,
                            onDoubleTapEmpty = {
                                com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, com.winlauncher.app.core.HapticArea.Start)
                                actions.lockScreen()
                            },
                            onHoldEmpty = { state.startMenuOpen = true },
                            onPullDown = {
                                if (state.isOn(com.winlauncher.app.data.InnerApp.Notifications) && state.editingId == null &&
                                    state.phase == Phase.Idle && state.innerApp == null
                                ) {
                                    com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Tick, com.winlauncher.app.core.HapticArea.Start)
                                    state.actionCenterOpen = true
                                }
                            }
                        )
                    } else {
                        // The launcher's own apps the user listed (Win Settings > app list) join the phone's apps
                        val context = androidx.compose.ui.platform.LocalContext.current
                        val listed = listableBuiltIns(state).filter { it in state.listedBuiltIns }
                        val withBuiltIns = remember(apps, listed) {
                            apps + listed.map { key ->
                                com.winlauncher.app.core.AppItem(
                                    key = key, packageName = context.packageName, className = BUILT_IN_CLASS,
                                    label = builtInName(key).orEmpty(), user = android.os.Process.myUserHandle(), isMainUser = true
                                )
                            }
                        }
                        AppListScreen(
                            state = state,
                            repo = repo,
                            apps = withBuiltIns,
                            listState = listState,
                            active = pager.currentPage == 1,
                            onBackToStart = { scope.launch { pager.animateScrollToPage(0) } },
                            onLaunch = actions::openApp,
                            onOpenSettings = { state.settingsOpen = true },
                            onVoice = actions::voiceSearch,
                            onWebSearch = actions::webSearch,
                            updateReady = updateState.let { it is UpdateState.Available || it is UpdateState.Downloaded },
                            onOpenContact = { state.personCard = it },
                            onOpenIntent = { actions.startIntent(it) },
                            onOpenWinSettings = { page -> state.settingsPage = page; state.settingsOpen = true },
                            onCallContact = { person ->
                                scope.launch {
                                    val number = repo.contactDetails(person.lookup)?.numbers?.firstOrNull()?.second
                                    if (number != null) actions.callNumber(number) else state.personCard = person
                                }
                            },
                            onTextContact = { person ->
                                scope.launch {
                                    val number = repo.contactDetails(person.lookup)?.numbers?.firstOrNull()?.second
                                    when {
                                        number == null -> state.personCard = person
                                        state.isOn(InnerApp.Messages) -> state.openMessages(number)
                                        else -> actions.startIntent(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + android.net.Uri.encode(number))))
                                    }
                                }
                            },
                            onOpenMessage = { address -> state.openMessages(address) },
                            onOpenBuiltIn = { key ->
                                // As its tile would open it, without Start's tiles swinging (Start is not on screen)
                                val m = TileModel(com.winlauncher.app.data.Tile(-1L, key, builtInTileSize(key)), null, builtInName(key).orEmpty(), Face.Iconic(0), null, builtInGlyph(key))
                                com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Tick, com.winlauncher.app.core.HapticArea.Apps)
                                if (!actions.tapInPlace(m)) {
                                    val inner = actions.innerAppFor(m)
                                    if (inner != null) state.innerApp = inner else actions.openTile(m)
                                }
                            }
                        )
                    }
                }
                // "unpinned ... undo" for a few seconds after a tile leaves Start
                UndoBar(state)
                // A new version: a Windows Phone reminder-style pop-up at the top, once per version
                UpdateBanner(state, actions)
                // A contact tile was tapped: call, message, WhatsApp or their card
                state.contactMenu?.let { person -> key(person.lookup) { ContactMenu(person, state, repo, actions) } }
                // An empty spot on Start was held
                if (state.startMenuOpen) StartMenu(state, actions) { go -> openOverStart(null, go) }
                // The people hub (people tile) and the games hub (All apps, games tile): they turnstile in and out themselves
                if (state.peopleOpen) PeopleHub(state, repo, actions) { state.peopleOpen = false }
                if (state.gamesOpen) GamesScreen(state, repo, apps, actions) { state.gamesOpen = false }
                if (state.photosOpen) androidx.compose.runtime.CompositionLocalProvider(LocalHapticArea provides com.winlauncher.app.core.HapticArea.Photos) {
                    PhotosHub(state, actions) { state.photosOpen = false }
                }
                // A contact card, over the hub or Start
                state.personCard?.let { person -> key(person.lookup) { ContactCard(person, state, repo, actions) { state.personCard = null } } }
                // Weather, battery, steps, calendar: the launcher's own small apps (they swing in themselves)
                state.innerApp?.let { app ->
                    // The shared buttons and choices in a built-in app play that app's haptics
                    val area = when (app) {
                        com.winlauncher.app.data.InnerApp.Clock -> com.winlauncher.app.core.HapticArea.Clock
                        com.winlauncher.app.data.InnerApp.Music -> com.winlauncher.app.core.HapticArea.Music
                        com.winlauncher.app.data.InnerApp.Messages -> com.winlauncher.app.core.HapticArea.Messaging
                        com.winlauncher.app.data.InnerApp.Phone, com.winlauncher.app.data.InnerApp.Calc -> com.winlauncher.app.core.HapticArea.Keys
                        else -> com.winlauncher.app.core.HapticArea.Settings
                    }
                    androidx.compose.runtime.CompositionLocalProvider(LocalHapticArea provides area) {
                        key(app) { InnerAppScreen(app, state, repo, live, weather, actions) { closeInner() } }
                    }
                }
                // The action center slides down from the top, as on Windows Phone 8.1
                AnimatedVisibility(
                    visible = state.actionCenterOpen,
                    enter = slideInVertically(tween(240)) { -it },
                    exit = slideOutVertically(tween(200)) { -it }
                ) {
                    ActionCenter(state, repo, live, actions) { state.actionCenterOpen = false }
                }
                // Win Settings turnstiles in and out by itself
                if (state.settingsOpen) WinSettingsScreen(state, repo, live, weather, actions) { state.settingsOpen = false }
                // Win Launcher's own widget list, over Win Settings
                if (state.widgetPickerOpen) WidgetPicker(state, actions) { state.widgetPickerOpen = false }
                // Ticking apps for a folder: the + in an open folder, or a new folder from Win Settings
                val pick = state.pickFolder
                AnimatedVisibility(visible = pick != null, enter = slideInVertically { it / 10 } + fadeIn(), exit = fadeOut(tween(150))) {
                    val key = pick ?: lastPick.value
                    if (key != null) {
                        key(key) { FolderPicker(state, repo, key, apps) { state.pickFolder = null } }
                    }
                }
                SideEffect { if (pick != null) lastPick.value = pick }
                // Edit one tile's name, icon and colours (from edit mode or the app list)
                val editKey = state.editKey
                AnimatedVisibility(
                    visible = editKey != null,
                    enter = slideInVertically { it / 10 } + fadeIn(),
                    exit = fadeOut()
                ) {
                    val key = editKey ?: lastEditKey.value
                    if (key != null) {
                        // key(): a fresh page (and text field) for each tile, so text the keyboard is
                        // still sending for one tile can never land on the next one
                        key(key) {
                            EditAppScreen(state, repo, live, weather, actions, key, apps.firstOrNull { it.key == key }) { state.editKey = null }
                        }
                    }
                }
                SideEffect { if (editKey != null) lastEditKey.value = editKey }

                // First run: the guide, on top of everything; Start swings in when it closes
                AnimatedVisibility(visible = !state.onboarded, enter = fadeIn(), exit = fadeOut(tween(250))) {
                    WelcomeScreen(
                        state = state,
                        live = live,
                        weather = weather,
                        onRequestPermission = actions::requestPermission,
                        onOpenNotificationAccess = actions::openNotificationAccess,
                        onOpenHomeSettings = actions::openHomeSettings,
                        onRequestPermissions = actions::requestPermissions,
                        onSetLock = actions::setLockEnabled,
                        onDone = {
                            state.onboarded = true
                            state.settingsOpen = false
                            scope.launch {
                                pager.scrollToPage(0)
                                startScroll.scrollTo(0)
                                swingIn(state)
                            }
                        }
                    )
                }
                // Win Launcher's own status bar, over every page of its own
                if (state.winStatusBar && !state.blackout) WinStatusBar(state, live)
                // The "screen off" lock: black over everything until Android turns the screen off; a touch takes it away
                if (state.blackout) {
                    BackHandler { actions.endBlackout() }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(androidx.compose.ui.graphics.Color.Black)
                            .pointerInput(Unit) { detectTapGestures(onPress = { actions.endBlackout() }) }
                    )
                }
            }
        }
    }
}

/**
 * Start's tiles swing in from the left edge (or just appear, with animations off). Interrupted
 * (another resume, Home pressed), the tiles jump to place: Start never stays half-swung, which
 * would leave it ignoring touches.
 */
private suspend fun swingIn(state: LauncherState) {
    val gen = ++state.swingGen
    try {
        if (state.animations) {
            state.phase = Phase.In
            state.turnstile.snapTo(0f)
            val total = if (state.swingList) LIST_IN_TOTAL_MS else state.inTotalMs
            state.turnstile.animateTo(total, tween(total.toInt(), easing = LinearEasing))
        }
    } finally {
        // A newer swing-in took over (it cut this one short): leave the tiles to it
        if (state.swingGen == gen) settle(state)
    }
}

/** Tiles in place and touchable. Not suspending, so it also runs from a cancelled coroutine. */
private fun settle(state: LauncherState) {
    state.phase = Phase.Idle
    state.launchId = null
    state.swingList = false
}

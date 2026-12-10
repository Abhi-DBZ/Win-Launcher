package com.winlauncher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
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
    fun pickTilePhotos()
    fun requestPermission(permission: String)
    fun openNotificationAccess()
    fun openHomeSettings()
    fun openUrl(url: String)
    fun setDarkBars(dark: Boolean)
    val version: String
}

@Composable
fun LauncherRoot(state: LauncherState, repo: AppRepository, live: LiveInfo, weather: WeatherRepository, actions: LauncherActions) {
    val palette = paletteOf(state.background, state.accent)
    val pager = rememberPagerState { 2 }
    val startScroll = rememberScrollState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val apps by repo.apps.collectAsState()
    // Keeps the edit page drawn while it fades out
    val lastEditKey = remember { mutableStateOf<String?>(null) }

    // Registered first, so the screens' own back handlers (jump grid, personalise) win
    BackHandler {
        when {
            state.editKey != null -> state.editKey = null
            state.personaliseOpen -> state.personaliseOpen = false
            state.editingId != null -> state.editingId = null
            pager.currentPage == 1 -> scope.launch { pager.animateScrollToPage(0) }
            else -> scope.launch { startScroll.animateScrollTo(0) }
        }
    }

    LaunchedEffect(palette.dark) { actions.setDarkBars(palette.dark) }

    // Home pressed while already home: close everything and go to the top of Start
    LaunchedEffect(state.homeSignal) {
        if (state.homeSignal == 0) return@LaunchedEffect
        state.personaliseOpen = false
        state.editKey = null
        state.editingId = null
        if (pager.currentPage != 0) pager.animateScrollToPage(0) else startScroll.animateScrollTo(0)
    }

    // Back from an app opened by a tile: the tiles swing back in
    LaunchedEffect(state.resumeSignal) {
        if (!state.returnPending) return@LaunchedEffect
        state.returnPending = false
        swingIn(state)
    }

    fun launchTile(m: TileModel, outTotal: Float) {
        if (actions.tapInPlace(m)) return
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

    CompositionLocalProvider(LocalPalette provides palette) {
        BoxWithConstraints(Modifier.fillMaxSize().background(palette.bg)) {
            val screen = IntSize(constraints.maxWidth, constraints.maxHeight)
            CompositionLocalProvider(LocalScreenSize provides screen) {
                HorizontalPager(
                    state = pager,
                    userScrollEnabled = state.editingId == null && state.phase == Phase.Idle,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    if (page == 0) {
                        StartScreen(
                            state = state,
                            // Live tiles and photos move only while Start is really on screen
                            active = state.visible && state.onboarded && pager.currentPage == 0 &&
                                !state.personaliseOpen && state.editKey == null,
                            repo = repo,
                            live = live,
                            weather = weather,
                            apps = apps,
                            scroll = startScroll,
                            onTileLaunch = ::launchTile,
                            onOpenApps = { state.editingId = null; scope.launch { pager.animateScrollToPage(1) } },
                            onOpenPersonalise = { state.editingId = null; state.personaliseOpen = true },
                            onOpenHomeSettings = actions::openHomeSettings
                        )
                    } else {
                        AppListScreen(
                            state = state,
                            repo = repo,
                            apps = apps,
                            listState = listState,
                            active = pager.currentPage == 1,
                            onBackToStart = { scope.launch { pager.animateScrollToPage(0) } },
                            onLaunch = actions::openApp
                        )
                    }
                }
                AnimatedVisibility(
                    visible = state.personaliseOpen,
                    enter = slideInVertically { it / 10 } + fadeIn(),
                    exit = fadeOut()
                ) {
                    PersonaliseScreen(
                        state = state,
                        repo = repo,
                        live = live,
                        weather = weather,
                        version = actions.version,
                        onClose = { state.personaliseOpen = false },
                        onPickPhoto = actions::pickPhoto,
                        onPickTilePhotos = actions::pickTilePhotos,
                        onRequestPermission = actions::requestPermission,
                        onOpenNotificationAccess = actions::openNotificationAccess,
                        onOpenHomeSettings = actions::openHomeSettings,
                        onOpenUrl = actions::openUrl
                    )
                }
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
                            EditAppScreen(state, repo, key, apps.firstOrNull { it.key == key }) { state.editKey = null }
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
                        onDone = {
                            state.onboarded = true
                            state.personaliseOpen = false
                            scope.launch {
                                pager.scrollToPage(0)
                                startScroll.scrollTo(0)
                                swingIn(state)
                            }
                        }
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
    try {
        if (state.animations) {
            state.phase = Phase.In
            state.turnstile.snapTo(0f)
            state.turnstile.animateTo(state.inTotalMs, tween(state.inTotalMs.toInt(), easing = LinearEasing))
        }
    } finally {
        settle(state)
    }
}

/** Tiles in place and touchable. Not suspending, so it also runs from a cancelled coroutine. */
private fun settle(state: LauncherState) {
    state.phase = Phase.Idle
    state.launchId = null
}

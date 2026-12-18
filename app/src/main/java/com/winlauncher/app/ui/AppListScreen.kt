package com.winlauncher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.composed
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.winlauncher.app.core.AppItem
import com.winlauncher.app.core.AppShortcut
import com.winlauncher.app.data.Person
import com.winlauncher.app.data.TileSize
import com.winlauncher.app.data.shortcutKey
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.data.Background
import androidx.compose.foundation.shape.CircleShape
import com.winlauncher.app.data.LauncherState
import kotlinx.coroutines.launch
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import com.winlauncher.app.core.tr

private const val JUMP_LETTERS = "#ABCDEFGHIJKLMNOPQRSTUVWXYZ"

/** Apps installed this recently, and not opened yet, carry a "new" label. */
private const val NEW_FOR_MS = 7L * 24 * 60 * 60 * 1000

private fun letterOf(label: String): String = indexLetter(label)

/** Alphabets whose names get their own letter boxes (each sign of Chinese, Japanese or Korean would be one box, so those stay under #). */
private val OWN_LETTERS = setOf(
    Character.UnicodeScript.CYRILLIC, Character.UnicodeScript.GREEK, Character.UnicodeScript.DEVANAGARI, Character.UnicodeScript.BENGALI,
    Character.UnicodeScript.GURMUKHI, Character.UnicodeScript.GUJARATI, Character.UnicodeScript.ORIYA, Character.UnicodeScript.TAMIL,
    Character.UnicodeScript.TELUGU, Character.UnicodeScript.KANNADA, Character.UnicodeScript.MALAYALAM, Character.UnicodeScript.ARABIC,
    Character.UnicodeScript.HEBREW, Character.UnicodeScript.THAI, Character.UnicodeScript.ARMENIAN, Character.UnicodeScript.GEORGIAN
)

/**
 * The letter box a name goes under: A to Z for Latin letters (accents dropped), the name's own first letter in
 * other alphabets (Cyrillic, Devanagari, Greek, Arabic...), # for digits, signs and the rest.
 */
internal fun indexLetter(name: String): String {
    val first = name.firstOrNull { !it.isWhitespace() } ?: return "#"
    val plain = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).firstOrNull() ?: first
    val up = plain.uppercaseChar()
    if (up in 'A'..'Z') return up.toString()
    val script = runCatching { Character.UnicodeScript.of(up.code) }.getOrNull()
    return if (Character.isLetter(up) && script in OWN_LETTERS) up.toString() else "#"
}

/** Where a letter box goes: # first, then A to Z, then other alphabets in their own order. */
internal fun letterRank(letter: String): Int = when {
    letter == "#" -> 0
    letter.length == 1 && letter[0] in 'A'..'Z' -> 1 + (letter[0] - 'A')
    else -> 100 + (letter.firstOrNull()?.code ?: 0)
}

/** Matches by name, by any word in it, or by initials ("gm" finds Google Maps). */
private fun matches(label: String, q: String): Boolean {
    val l = label.lowercase(Locale.getDefault())
    if (l.contains(q)) return true
    val initials = l.split(' ', '-', '.', '_').filter { it.isNotEmpty() }.joinToString("") { it.take(1) }
    return q.length >= 2 && initials.startsWith(q)
}

@Composable
fun AppListScreen(
    state: LauncherState,
    repo: AppRepository,
    apps: List<AppItem>,
    listState: LazyListState,
    active: Boolean,
    onBackToStart: () -> Unit,
    onLaunch: (AppItem) -> Unit,
    onOpenSettings: () -> Unit,
    onVoice: () -> Unit,
    onWebSearch: (String) -> Unit,
    /** A new version is waiting: "update" beside Win Settings. */
    updateReady: Boolean,
    onOpenContact: (Person) -> Unit = {},
    onOpenIntent: (android.content.Intent) -> Unit = {},
    onOpenWinSettings: (String) -> Unit = {},
    onCallContact: (Person) -> Unit = {},
    onTextContact: (Person) -> Unit = {},
    onOpenMessage: (String) -> Unit = {},
    /** One of Win Launcher's own apps listed here (Win Settings > app list), by its tile key. */
    onOpenBuiltIn: (String) -> Unit = {}
) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var jumpOpen by remember { mutableStateOf(false) }
    // Select mode: tick several apps, then pin them all at once
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    fun endSelect() { selecting = false; picked = emptySet() }
    // The rest of the list sinks back while an app's menu is open
    androidx.compose.runtime.DisposableEffect(menuFor, selecting) {
        state.heldRow = menuFor.takeIf { !selecting }
        onDispose { state.heldRow = null }
    }

    // Leaving the list clears it, like Windows Phone did
    LaunchedEffect(active) {
        if (!active) {
            query = ""; menuFor = null; jumpOpen = false; endSelect()
            focus.clearFocus(); keyboard?.hide()
        }
    }
    // Words from voice search go into the search box
    LaunchedEffect(state.voiceQuery) {
        state.voiceQuery?.let { query = it; menuFor = null; state.voiceQuery = null }
    }
    BackHandler(enabled = active && (jumpOpen || menuFor != null || selecting || query.isNotEmpty())) {
        when {
            jumpOpen -> jumpOpen = false
            menuFor != null -> menuFor = null
            selecting -> endSelect()
            else -> { query = ""; focus.clearFocus() }
        }
    }

    val q = query.trim().lowercase(Locale.getDefault())
    // Names the user gave apps count for sorting, letters and search
    val customs = state.customs.toMap()
    fun nameOf(app: AppItem) = customs[app.key]?.label?.takeIf { it.isNotBlank() } ?: app.label
    val sorted = remember(apps, customs) {
        val collator = Collator.getInstance()
        apps.sortedWith { a, b -> collator.compare(nameOf(a), nameOf(b)) }
    }
    // Hidden apps are left out of the list; a search still finds them
    val hidden = state.hidden
    // With the lock on, a search finds hidden apps only after the phone's lock confirmed it is you
    val hiddenVisible = state.hiddenVisible
    val filtered = remember(sorted, q, hidden, hiddenVisible) {
        if (q.isEmpty()) sorted.filter { it.key !in hidden }
        else sorted.filter { (matches(nameOf(it), q) || matches(it.label, q)) && (hiddenVisible || it.key !in hidden) }
    }
    val now = remember(apps, active) { System.currentTimeMillis() }
    val opened = state.opened
    val groups = remember(filtered) {
        val map = LinkedHashMap<String, MutableList<AppItem>>()
        filtered.forEach { map.getOrPut(letterOf(nameOf(it))) { mutableListOf() }.add(it) }
        map.entries.sortedBy { letterRank(it.key) }.map { it.key to it.value.toList() }
    }
    // Win Settings is the list's first row (and turns up when searching for it)
    val settingsShown = !selecting && (q.isEmpty() || matches("win settings", q) || matches(tr("win settings"), q))
    // Recent apps: a row of icons above the list (not while searching or selecting); hidden apps stay out
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val recentApps = if (q.isEmpty() && !selecting && state.showRecents) state.recents.mapNotNull { byKey[it] }.filter { it.key !in hidden }.take(5) else emptyList()
    // A search also finds people and settings pages
    val contacts by produceState(emptyList<Person>(), q) {
        value = if (q.length >= 2) { kotlinx.coroutines.delay(150); repo.searchContacts(q) } else emptyList()
    }
    // Messages (with the launcher's messaging app on): one line per conversation whose text has the words
    val smsRepo = remember { com.winlauncher.app.core.SmsRepository(context.applicationContext) }
    val messagingOn = state.isOn(com.winlauncher.app.data.InnerApp.Messages)
    val messageHits by produceState(emptyList<com.winlauncher.app.core.SmsHit>(), q, messagingOn) {
        value = if (q.length >= 3 && messagingOn) { kotlinx.coroutines.delay(200); smsRepo.search(q) } else emptyList()
    }
    // The phone's settings pages, Win Settings' pages, and every single Win Settings option
    val settingHits = remember(q) {
        if (q.length < 2) emptyList()
        else (SettingsSearch + WinOptions).filter { s -> matches(s.name, q) || matches(s.shown(), q) || s.words.any { matches(it, q) } }.distinctBy { it.name }.take(8)
    }
    // Index of each letter box in the list, for the jump grid
    val headerIndex = remember(groups, settingsShown, selecting, recentApps.isNotEmpty()) {
        var i = (if (settingsShown) 1 else 0) + (if (selecting) 1 else 0) + (if (recentApps.isNotEmpty()) 1 else 0)
        groups.associate { (letter, list) -> (letter to i).also { i += 1 + list.size } }
    }

    // Over the phone's wallpaper the list gets its own solid page
    Box(Modifier.fillMaxSize().then(if (state.background == Background.Wallpaper) Modifier.background(p.bg) else Modifier)) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.topBar))
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = (state.topSpace / 2).dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(40.dp).plainClick(tr("Back to Start"), onBackToStart), contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.back, p.fg, 24.dp)
                }
                Spacer(Modifier.width(4.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it; menuFor = null },
                    singleLine = true,
                    textStyle = textStyle(16, color = p.fg),
                    cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { filtered.firstOrNull()?.let { if (it.isBuiltIn) onOpenBuiltIn(it.key) else onLaunch(it) } }),
                    modifier = Modifier.weight(1f).semantics { contentDescription = tr("Search apps") },
                    decorationBox = { inner ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .border(2.dp, p.outline, shapeOf(state.rounded))
                                .padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Glyph(Glyphs.search, p.fg, 20.dp)
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f)) {
                                if (query.isEmpty()) BasicText(tr("Search apps"), style = textStyle(16, color = Color(0xFF8A8A8A)))
                                inner()
                            }
                            Box(
                                Modifier.size(36.dp).plainClick(if (selecting) tr("Stop selecting") else tr("Select apps to pin")) {
                                    if (selecting) endSelect() else { selecting = true; menuFor = null; focus.clearFocus(); keyboard?.hide() }
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                Glyph(Glyphs.select, if (selecting) p.accent else p.fg, 22.dp)
                            }
                            Box(Modifier.size(36.dp).plainClick(tr("Voice search"), onVoice), contentAlignment = Alignment.Center) {
                                Glyph(Glyphs.mic, p.fg, 22.dp)
                            }
                        }
                    }
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)
            ) {
                if (selecting) {
                    swingItem(state, key = "selecting") {
                        BasicText(
                            if (picked.isEmpty()) tr("tick the apps to pin to Start") else tr("{0} selected", picked.size),
                            style = textStyle(15, FontWeight.SemiBold, p.accentText),
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }
                if (settingsShown) {
                    swingItem(state, key = "settings") { SettingsRow(state.rounded, updateReady, onOpenSettings) }
                }
                if (recentApps.isNotEmpty()) {
                    swingItem(state, key = "recent") { RecentRow(recentApps, repo, state) { onLaunch(it) } }
                }
                if (filtered.isEmpty()) {
                    swingItem(state, key = "empty") {
                        BasicText(tr("No apps match that search."), style = textStyle(16, color = p.muted), modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
                groups.forEach { (letter, list) ->
                    // The letter stays at the top while its apps scroll by; the next letter pushes it up
                    swingSticky(state, key = "h:$letter") {
                        Box(Modifier.fillMaxWidth().background(p.bg)) {
                            LetterBox(letter, state.rounded, Modifier.heldBack(state.heldRow != null, state.animations).padding(top = 10.dp, bottom = 6.dp)) {
                                focus.clearFocus(); keyboard?.hide(); jumpOpen = true
                                com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, com.winlauncher.app.core.HapticArea.Apps)
                            }
                        }
                    }
                    swingItems(state, list, key = { it.key }) { app ->
                        AppRow(
                            app = app,
                            name = nameOf(app),
                            repo = repo,
                            state = state,
                            menuOpen = menuFor == app.key && !selecting,
                            selecting = selecting,
                            checked = app.key in picked,
                            isNew = app.installedAt > 0 && now - app.installedAt < NEW_FOR_MS && app.packageName !in opened,
                            isHidden = app.key in hidden,
                            onTap = {
                                when {
                                    selecting -> picked = if (app.key in picked) picked - app.key else picked + app.key
                                    menuFor != null -> menuFor = null
                                    app.isBuiltIn -> onOpenBuiltIn(app.key)
                                    else -> onLaunch(app)
                                }
                            },
                            onLongPress = {
                                com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Thud, com.winlauncher.app.core.HapticArea.Apps)
                                if (selecting) picked = if (app.key in picked) picked - app.key else picked + app.key
                                else menuFor = app.key
                            },
                            onPin = {
                                if (state.isOnStart(app.key)) state.unpinTile(app.key)
                                else state.pin(app.key, if (app.isBuiltIn) builtInTileSize(app.key) else TileSize.Medium)
                                menuFor = null
                            },
                            onEdit = { menuFor = null; state.editKey = app.key },
                            onFolder = { folder ->
                                val now = state.folders[folder].orEmpty()
                                state.setFolderApps(folder, if (app.key in now) now - app.key else now + app.key)
                            },
                            onHide = {
                                // One of the launcher's own apps leaves the list (it is added again in Win Settings > app list)
                                if (app.isBuiltIn) state.setListed(app.key, false) else state.setHidden(app.key, app.key !in hidden)
                                menuFor = null
                            },
                            onInfo = { menuFor = null; repo.openAppInfo(app) },
                            onUninstall = { menuFor = null; repo.uninstall(app) },
                            onShortcut = { sc -> menuFor = null; repo.startShortcut(sc.app, sc.id) },
                            onPinShortcut = { sc ->
                                val k = shortcutKey(sc.app.key, sc.id, sc.label)
                                if (state.isPinned(k)) state.unpinKey(k)
                                else { state.pin(k, TileSize.Small); repo.keepShortcut(sc.app, sc.id) }
                            }
                        )
                    }
                }
                if (contacts.isNotEmpty()) {
                    swingItem(state, key = "h:people") { SearchHeader(tr("people")) }
                    contacts.forEach { person ->
                        swingItem(state, key = "c:${person.lookup}") {
                            PersonSearchRow(person, state, repo, onOpen = { onOpenContact(person) }, onCall = { onCallContact(person) }, onText = { onTextContact(person) })
                        }
                    }
                }
                if (messageHits.isNotEmpty()) {
                    swingItem(state, key = "h:messages") { SearchHeader(tr("messages")) }
                    messageHits.forEach { m ->
                        swingItem(state, key = "m:${m.threadId}") {
                            MessageSearchRow(m, q, state.rounded) { onOpenMessage(m.address) }
                        }
                    }
                }
                if (settingHits.isNotEmpty()) {
                    swingItem(state, key = "h:settings") { SearchHeader(tr("settings")) }
                    settingHits.forEach { s ->
                        swingItem(state, key = "s:${s.name}") {
                            SearchRow(s.shown(), Glyphs.gear, state.rounded) {
                                if (s.winPage != null) onOpenWinSettings(s.winPage) else s.intent()?.let(onOpenIntent)
                            }
                        }
                    }
                }
                if (q.isNotEmpty()) {
                    swingItem(state, key = "web") {
                        Row(
                            Modifier.fillMaxWidth().plainClick(tr("Search the web")) { onWebSearch(query) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(48.dp).border(2.dp, p.fg, shapeOf(state.rounded)), contentAlignment = Alignment.Center) {
                                Glyph(Glyphs.search, p.fg, 24.dp)
                            }
                            Spacer(Modifier.width(14.dp))
                            BasicText(tr("search the web for \"{0}\"", query.trim()), style = textStyle(18, SemiLight, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                item(key = "end") { if (!selecting) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
            }
            // The letter square on the right edge while scrolling; hold and drag it to run through the list
            if (state.letterSquare && q.isEmpty() && groups.size > 1 && menuFor == null) LetterScroller(listState, headerIndex, state.rounded)
            }
            // Select mode's app bar: pin everything ticked, or stop
            AnimatedVisibility(selecting, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                MetroAppBar(
                    listOf(
                        BarAction(Glyphs.pin, if (picked.isEmpty()) tr("pin") else tr("pin {0}", picked.size)) {
                            sorted.filter { it.key in picked }.forEach { state.pin(it.key) }
                            endSelect()
                        },
                        BarAction(Glyphs.check, tr("all")) {
                            picked = if (picked.size == filtered.size) emptySet() else filtered.map { it.key }.toSet()
                        },
                        BarAction(Glyphs.close, tr("cancel")) { endSelect() }
                    )
                )
            }
        }

        // The grid's tiles flip in by themselves; leaving, it zooms a little and fades
        AnimatedVisibility(
            jumpOpen,
            enter = fadeIn(tween(if (state.animations) 90 else 0)),
            exit = if (state.animations) fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 1.06f) else fadeOut(tween(0))
        ) {
            JumpGrid(
                animate = state.animations,
                present = headerIndex.keys,
                rounded = state.rounded,
                onPick = { letter ->
                    com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, com.winlauncher.app.core.HapticArea.Apps)
                    jumpOpen = false
                    headerIndex[letter]?.let { idx -> scope.launch { listState.scrollToItem(idx) } }
                },
                onDismiss = { jumpOpen = false }
            )
        }
    }
}

@Composable
private fun LetterBox(letter: String, rounded: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier
            .size(48.dp)
            .border(2.dp, p.accent, shapeOf(rounded))
            .plainClick(tr("Letter {0}, open the letter grid", letter), onClick)
            .padding(start = 8.dp, bottom = 2.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        BasicText(letter.lowercase(), style = textStyle(26, FontWeight.Light, p.fg))
    }
}

/** Win Settings, at the top of the app list like an app of its own. */
/** Up to five apps opened lately, as icons in a row under Win Settings. */
@Composable
private fun RecentRow(apps: List<AppItem>, repo: AppRepository, state: LauncherState, onLaunch: (AppItem) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
        BasicText(tr("recent"), style = textStyle(15, FontWeight.SemiBold, p.muted), modifier = Modifier.padding(bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            apps.forEach { app ->
                val icon by produceState<ImageBitmap?>(null, app.key, state.whiteIcons, state.iconPack, state.customs[app.key]?.icon) {
                    value = repo.icon(app, state.whiteIcons, 160, state.iconPack, state.customs[app.key]?.icon)
                }
                val tint = state.customs[app.key]?.tileColor?.let { Color(it) } ?: p.accent
                Box(
                    Modifier.size(52.dp).background(tint, shapeOf(state.rounded)).plainClick(tr("Open {0}", app.label)) { onLaunch(app) },
                    contentAlignment = Alignment.Center
                ) { icon?.let { SquareIcon(it, state.customs[app.key]?.fillsTile == true, 34.dp, state.rounded) } }
            }
        }
    }
}

@Composable
private fun SearchHeader(text: String) {
    val p = LocalPalette.current
    BasicText(text, style = textStyle(15, FontWeight.SemiBold, p.muted), modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
}

@Composable
private fun SearchRow(text: String, glyph: androidx.compose.ui.graphics.vector.ImageVector, rounded: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().plainClick(text, onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).border(2.dp, p.fg, shapeOf(rounded)), contentAlignment = Alignment.Center) { Glyph(glyph, p.fg, 24.dp) }
        Spacer(Modifier.width(14.dp))
        BasicText(text, style = textStyle(18, SemiLight, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A contact found by the search: tap for their card, or call or text them straight from the round buttons. */
@Composable
private fun PersonSearchRow(person: Person, state: LauncherState, repo: AppRepository, onOpen: () -> Unit, onCall: () -> Unit, onText: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).plainClick(person.name, onOpen), verticalAlignment = Alignment.CenterVertically) {
            PersonThumb(person.lookup, person.name, 48.dp, state, repo)
            Spacer(Modifier.width(14.dp))
            BasicText(person.name, style = textStyle(18, SemiLight, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        SearchCircle(Glyphs.phone, tr("Call {0}", person.name), onCall)
        Spacer(Modifier.width(10.dp))
        SearchCircle(Glyphs.send, tr("Text {0}", person.name), onText)
    }
}

@Composable
private fun SearchCircle(glyph: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(40.dp).border(2.dp, p.fg, androidx.compose.foundation.shape.CircleShape).plainClick(label, onClick), contentAlignment = Alignment.Center) {
        Glyph(glyph, p.fg, 18.dp)
    }
}

/** A message found by the search: who it is with, and its text around the words searched for (in the accent). */
@Composable
private fun MessageSearchRow(m: com.winlauncher.app.core.SmsHit, q: String, rounded: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val body = m.body.replace('\n', ' ')
    val at = body.lowercase(Locale.getDefault()).indexOf(q)
    val from = if (at > 24) at - 18 else 0
    val shown = (if (from > 0) "..." else "") + body.substring(from)
    val hit = if (at >= 0) at - from + (if (from > 0) 3 else 0) else -1
    val text = androidx.compose.ui.text.buildAnnotatedString {
        append(shown)
        if (hit >= 0 && hit + q.length <= shown.length) {
            addStyle(androidx.compose.ui.text.SpanStyle(color = p.accentText, fontWeight = FontWeight.SemiBold), hit, hit + q.length)
        }
    }
    Row(Modifier.fillMaxWidth().plainClick(m.title, onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).border(2.dp, p.fg, shapeOf(rounded)), contentAlignment = Alignment.Center) { Glyph(Glyphs.reply, p.fg, 24.dp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            BasicText(m.title, style = textStyle(18, SemiLight, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(text, style = textStyle(14, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A settings page the app list's search can find: the phone's own ([intent]) or a Win Settings page. */
private class SettingHit(val name: String, val words: List<String>, val winPage: String? = null, val intent: () -> android.content.Intent? = { null })

/** Its name in the launcher's language. */
private fun SettingHit.shown(): String =
    if (name.startsWith("Win Settings: ")) tr("Win Settings") + ": " + tr(name.removePrefix("Win Settings: ")) else tr(name)

private fun phone(action: String) = { android.content.Intent(action) }

private val SettingsSearch: List<SettingHit> = listOf(
    SettingHit("Wi-Fi", listOf("wifi", "wireless", "internet", "network"), intent = phone(android.provider.Settings.ACTION_WIFI_SETTINGS)),
    SettingHit("Bluetooth", listOf("pair", "headphones"), intent = phone(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)),
    SettingHit("Mobile network", listOf("sim", "data", "roaming", "cellular"), intent = phone(android.provider.Settings.ACTION_NETWORK_OPERATOR_SETTINGS)),
    SettingHit("Data usage", listOf("data", "mobile data"), intent = phone(android.provider.Settings.ACTION_DATA_USAGE_SETTINGS)),
    SettingHit("Airplane mode", listOf("flight", "aeroplane"), intent = phone(android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS)),
    SettingHit("Display", listOf("brightness", "screen", "dark", "font size", "refresh"), intent = phone(android.provider.Settings.ACTION_DISPLAY_SETTINGS)),
    SettingHit("Sound", listOf("volume", "ringtone", "vibrate", "silent"), intent = phone(android.provider.Settings.ACTION_SOUND_SETTINGS)),
    SettingHit("Battery", listOf("power", "battery saver", "charging"), intent = phone(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS)),
    SettingHit("Storage", listOf("space", "memory", "files"), intent = phone(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)),
    SettingHit("Apps", listOf("applications", "app info", "permissions"), intent = phone(android.provider.Settings.ACTION_APPLICATION_SETTINGS)),
    SettingHit("Default apps", listOf("home app", "browser", "launcher"), intent = phone(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)),
    SettingHit("Notifications", listOf("alerts", "do not disturb"), intent = phone(android.provider.Settings.ACTION_SETTINGS)),
    SettingHit("Location", listOf("gps", "maps"), intent = phone(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)),
    SettingHit("Security", listOf("lock", "fingerprint", "password", "pin", "face"), intent = phone(android.provider.Settings.ACTION_SECURITY_SETTINGS)),
    SettingHit("Privacy", listOf("permissions"), intent = phone(android.provider.Settings.ACTION_PRIVACY_SETTINGS)),
    SettingHit("Date and time", listOf("clock", "time zone"), intent = phone(android.provider.Settings.ACTION_DATE_SETTINGS)),
    SettingHit("Language", listOf("keyboard", "input"), intent = phone(android.provider.Settings.ACTION_LOCALE_SETTINGS)),
    SettingHit("Accessibility", listOf("talkback", "magnify"), intent = phone(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)),
    SettingHit("NFC", listOf("tap to pay", "contactless"), intent = phone(android.provider.Settings.ACTION_NFC_SETTINGS)),
    SettingHit("Developer options", listOf("usb debugging", "developer"), intent = phone(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)),
    SettingHit("About phone", listOf("android version", "model", "device"), intent = phone(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS)),
    SettingHit("Wallpaper", listOf("background"), intent = { android.content.Intent(android.content.Intent.ACTION_SET_WALLPAPER) }),
    // Win Launcher's own pages
    SettingHit("Win Settings: start+theme", listOf("accent", "colour", "color", "theme", "background", "dark"), winPage = "start+theme"),
    SettingHit("Win Settings: tiles", listOf("tiles per row", "columns", "spacing", "icon pack", "rounded"), winPage = "tiles"),
    SettingHit("Win Settings: app list", listOf("letter square", "recent apps", "app list"), winPage = "app list"),
    SettingHit("Win Settings: add a tile", listOf("folder", "new folder", "tile", "widget"), winPage = "add a tile"),
    SettingHit("Win Settings: live tiles", listOf("live", "unread", "flip"), winPage = "live tiles"),
    SettingHit("Win Settings: gestures+animations", listOf("animations", "refresh rate", "double tap", "lock", "rotation", "portrait", "motion"), winPage = "gestures+animations"),
    SettingHit("Win Settings: permissions", listOf("permission", "allow"), winPage = "permissions"),
    SettingHit("Win Settings: hidden apps", listOf("hide", "hidden"), winPage = "hidden apps"),
    SettingHit("Win Settings: backup+updates", listOf("restore", "export", "backup", "update", "version", "download"), winPage = "backup+updates")
)

/** Every single Win Settings option (the same list Win Settings' own search uses), each opening its page. */
private val WinOptions: List<SettingHit> = SETTINGS_INDEX.map { (name, page, words) ->
    SettingHit(name, words.split(' ').filter { it.isNotBlank() }, winPage = page)
}

@Composable
private fun SettingsRow(rounded: Boolean, updateReady: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().plainClick(tr("Win Settings"), onClick).padding(top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(48.dp).background(p.accent, shapeOf(rounded)), contentAlignment = Alignment.Center) {
            Glyph(Glyphs.gear, Color.White, 30.dp)
        }
        Spacer(Modifier.width(14.dp))
        BasicText(tr("Win Settings"), style = textStyle(20, SemiLight, p.fg), maxLines = 1)
        if (updateReady) {
            Spacer(Modifier.width(8.dp))
            BasicText(tr("update"), style = textStyle(12, FontWeight.SemiBold, p.accentText))
        }
    }
}

@Composable
private fun AppRow(
    app: AppItem,
    name: String,
    repo: AppRepository,
    state: LauncherState,
    menuOpen: Boolean,
    selecting: Boolean,
    checked: Boolean,
    isNew: Boolean,
    isHidden: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onPin: () -> Unit,
    onEdit: () -> Unit,
    onFolder: (String) -> Unit,
    onHide: () -> Unit,
    onInfo: () -> Unit,
    onUninstall: () -> Unit,
    onShortcut: (AppShortcut) -> Unit,
    onPinShortcut: (AppShortcut) -> Unit
) {
    val p = LocalPalette.current
    val white = state.whiteIcons
    val pack = state.iconPack
    val custom = state.customs[app.key]
    val spec = custom?.icon
    // The launcher's own apps draw their line icon, unless the user gave them a picture
    val icon by produceState<ImageBitmap?>(null, app.key, white, pack, spec) {
        value = if (app.isBuiltIn && spec == null) null else repo.icon(app, white, 128, pack, spec)
    }
    val boxColor = custom?.tileColor?.let { Color(it) } ?: p.accent
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = name
                    role = Role.Button
                    onClick { onTap(); true }
                    onLongClick(label = tr("Options")) { onLongPress(); true }
                }
                .pointerInput(app.key) { detectTapGestures(onTap = { onTap() }, onLongPress = { onLongPress() }) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Select mode: a check box slides in before the icon, as in Windows Phone lists
            AnimatedVisibility(selecting, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MetroCheckBox(checked, state.rounded)
                    Spacer(Modifier.width(14.dp))
                }
            }
            Box(
                Modifier.size(48.dp).background(boxColor, shapeOf(state.rounded)),
                contentAlignment = Alignment.Center
            ) {
                icon?.let { SquareIcon(it, custom?.fillsTile == true, 32.dp, state.rounded) }
                    ?: builtInGlyph(app.key)?.let { if (app.isBuiltIn) Glyph(it, Color.White, 28.dp) }
            }
            Spacer(Modifier.width(14.dp))
            BasicText(
                name,
                style = textStyle(20, SemiLight, p.fg),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!app.isMainUser) {
                Spacer(Modifier.width(8.dp))
                BasicText(tr("work"), style = textStyle(12, FontWeight.SemiBold, p.muted))
            }
            if (isNew) {
                Spacer(Modifier.width(8.dp))
                BasicText(tr("new"), style = textStyle(12, FontWeight.SemiBold, p.accentText))
            }
            if (isHidden) {
                Spacer(Modifier.width(8.dp))
                BasicText(tr("hidden"), style = textStyle(12, FontWeight.SemiBold, p.muted))
            }
            if (selecting && state.isOnStart(app.key)) {
                Spacer(Modifier.width(8.dp))
                BasicText(tr("on Start"), style = textStyle(12, FontWeight.SemiBold, p.muted))
            }
        }
        AnimatedVisibility(menuOpen, enter = menuEnter(state.animations), exit = menuExit(state.animations)) {
            val anim = state.animations
            HoldBox(state.rounded) {
                // One of Win Launcher's own apps: pin, edit, or take it out of the list (no shortcuts, info or uninstall)
                if (app.isBuiltIn) {
                    OptionLine(if (state.isOnStart(app.key)) tr("unpin from Start") else tr("pin to Start"), 0, anim, onPin)
                    OptionLine(tr("edit name, icon and colours"), 1, anim, onEdit)
                    OptionLine(tr("remove from app list"), 2, anim, onHide)
                } else {
                OptionLine(if (state.isOnStart(app.key)) tr("unpin from Start") else tr("pin to Start"), 0, anim, onPin)
                // The app's own shortcuts, folded under one item so the menu stays short: tap one to open it, or pin
                // it to Start as its own tile
                val shortcuts by produceState(emptyList<AppShortcut>(), app.key) { value = repo.shortcuts(app) }
                if (shortcuts.isNotEmpty()) {
                    var shortcutsOpen by remember { mutableStateOf(false) }
                    OptionLine(if (shortcutsOpen) tr("shortcuts:") else tr("shortcuts"), 1, anim) { shortcutsOpen = !shortcutsOpen }
                    MenuFold(shortcutsOpen, anim) {
                        Column(Modifier.padding(start = 20.dp, bottom = 4.dp)) {
                            shortcuts.forEach { sc -> ShortcutRow(sc, repo, state, onOpen = { onShortcut(sc) }, onPin = { onPinShortcut(sc) }) }
                        }
                    }
                }
                // Put the app in a folder on Start (or take it out): the folders open under this item
                val folders = state.tiles.map { it.key }.filter { it in state.folders }
                if (folders.isNotEmpty()) {
                    var foldersOpen by remember { mutableStateOf(false) }
                    OptionLine(if (foldersOpen) tr("add to folder:") else tr("add to folder"), 2, anim) { foldersOpen = !foldersOpen }
                    MenuFold(foldersOpen, anim) {
                        Column(Modifier.padding(start = 20.dp)) {
                            val names = folders.map { f -> state.customs[f]?.label?.takeIf { it.isNotBlank() } ?: tr("folder") }
                            folders.forEachIndexed { i, f ->
                                val inIt = app.key in state.folders[f].orEmpty()
                                // Two folders with the same name: the second shows as "name (2)", in Start's order
                                val same = names.count { it.equals(names[i], ignoreCase = true) } > 1
                                val fname = if (!same) names[i] else "${names[i]} (${names.take(i + 1).count { it.equals(names[i], ignoreCase = true) }})"
                                Row(
                                    Modifier.fillMaxWidth().plainClick(if (inIt) tr("Take out of {0}", fname) else tr("Add to {0}", fname)) { onFolder(f) }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MetroCheckBox(inIt, state.rounded)
                                    Spacer(Modifier.width(12.dp))
                                    BasicText(fname.lowercase(Locale.getDefault()), style = textStyle(17, color = p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                OptionLine(tr("edit name, icon and colours"), 3, anim, onEdit)
                OptionLine(if (isHidden) tr("show in app list") else tr("hide from app list"), 4, anim, onHide)
                OptionLine(tr("app info"), 5, anim, onInfo)
                if (app.isMainUser) OptionLine(tr("uninstall"), 6, anim, onUninstall)
                }
            }
        }
    }
}

@Composable
private fun ShortcutRow(sc: AppShortcut, repo: AppRepository, state: LauncherState, onOpen: () -> Unit, onPin: () -> Unit) {
    val p = LocalPalette.current
    val icon by produceState<ImageBitmap?>(null, sc.app.key, sc.id) { value = repo.shortcutIcon(sc.app, sc.id, 96) }
    val pinned = state.isPinned(shortcutKey(sc.app.key, sc.id, sc.label))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).plainClick(sc.label, onClick = onOpen).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(28.dp)) }
            }
            Spacer(Modifier.width(12.dp))
            BasicText(sc.label.lowercase(Locale.getDefault()), style = textStyle(17, color = p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicText(
            if (pinned) tr("unpin") else tr("pin"),
            style = textStyle(15, FontWeight.SemiBold, p.fg),
            modifier = Modifier.plainClick(if (pinned) tr("Unpin {0} from Start", sc.label) else tr("Pin {0} to Start", sc.label), onClick = onPin)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

private const val JUMP_STEP_MS = 14f
private const val JUMP_FLIP_MS = 220f

@Composable
internal fun JumpGrid(animate: Boolean, present: Set<String>, rounded: Boolean, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val shape = shapeOf(rounded)
    // One clock for all tiles; each starts a little after the one before (row by row, left to right)
    // # and A to Z always; letters of other alphabets when some names start with them
    val letters = remember(present) { JUMP_LETTERS.map { it.toString() } + present.filter { letterRank(it) >= 100 }.sortedBy(::letterRank) }
    val totalMs = JUMP_STEP_MS * (minOf(letters.size, 40) - 1) + JUMP_FLIP_MS
    val clock = remember { Animatable(if (animate) 0f else totalMs) }
    LaunchedEffect(Unit) { if (animate) clock.animateTo(totalMs, tween(totalMs.toInt(), easing = LinearEasing)) }
    Column(
        Modifier
            .fillMaxSize()
            .background(if (p.dark) Color.Black.copy(alpha = 0.94f) else Color.White.copy(alpha = 0.96f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            // Two alphabets can be more than a screen
            .then(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.topBar))
        Spacer(Modifier.height(36.dp))
        letters.chunked(4).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEachIndexed { c, letter ->
                    val has = letter in present
                    val delay = minOf(r * 4 + c, 39) * JUMP_STEP_MS
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                // Flips down from its top edge, as the Windows Phone letter tiles did
                                val local = ((clock.value - delay) / JUMP_FLIP_MS).coerceIn(0f, 1f)
                                val eased = 1f - (1f - local) * (1f - local) * (1f - local)
                                if (eased < 1f) {
                                    transformOrigin = TransformOrigin(0.5f, 0f)
                                    rotationX = -80f * (1f - eased)
                                    cameraDistance = 12f * density
                                    alpha = local
                                }
                            }
                            .then(
                                if (has) Modifier.background(p.accent, shape)
                                else Modifier.border(2.dp, if (p.dark) Color(0xFF2E2E2E) else Color(0xFFDDDDDD), shape)
                            )
                            .then(if (has) Modifier.plainClick(tr("Jump to {0}", letter)) { onPick(letter) } else Modifier)
                            .padding(start = 10.dp, bottom = 4.dp),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        BasicText(
                            letter.lowercase(),
                            style = textStyle(30, FontWeight.Light, if (has) Color.White else if (p.dark) Color(0xFF4D4D4D) else Color(0xFFB3B3B3))
                        )
                    }
                }
                // Keep the last row's boxes the same size as the others
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * The letter square on the right edge, Windows Phone style: it rides down the list while it
 * scrolls, showing the letter at the top, and fades a second after scrolling stops. Hold it and drag
 * to run through the list; a small tick marks each new letter.
 */
@Composable
private fun BoxScope.LetterScroller(listState: LazyListState, headerIndex: Map<String, Int>, rounded: Boolean) {
    val p = LocalPalette.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableStateOf(false) }
    val scrolling = listState.isScrollInProgress
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) shown = true else { delay(1200); shown = false }
    }
    val current by remember(headerIndex) {
        derivedStateOf {
            val first = listState.firstVisibleItemIndex
            headerIndex.entries.lastOrNull { it.value <= first }?.key ?: headerIndex.keys.firstOrNull().orEmpty()
        }
    }
    // How far down the list: the first item shown, out of the items that can be first. The number of rows
    // on screen changes by one as short letter rows pass, which made the square jump: the most seen is kept.
    val fits = remember { intArrayOf(0) }
    val progress by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (info.totalItemsCount == 0 || visible.isEmpty()) 0f else {
                if (visible.size > fits[0]) fits[0] = visible.size
                val pos = listState.firstVisibleItemIndex + listState.firstVisibleItemScrollOffset / visible.first().size.coerceAtLeast(1).toFloat()
                (pos / (info.totalItemsCount - fits[0]).coerceAtLeast(1)).coerceIn(0f, 1f)
            }
        }
    }
    LaunchedEffect(current) { if (dragging) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    BoxWithConstraints(Modifier.matchParentSize()) {
        val thumb = 48.dp
        val pad = with(density) { 8.dp.toPx() }
        val track = (constraints.maxHeight - with(density) { thumb.toPx() } - 2 * pad).coerceAtLeast(1f)
        val y = if (dragging) dragY else progress * track
        AnimatedVisibility(shown, modifier = Modifier.align(Alignment.TopEnd), enter = fadeIn(tween(150)), exit = fadeOut(tween(250))) {
            val scale by animateFloatAsState(if (dragging) 1.18f else 1f, tween(150), label = "letterScale")
            Box(
                Modifier
                    .offset { IntOffset(0, (pad + y).roundToInt()) }
                    .padding(end = 12.dp)
                    .size(thumb)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .background(p.accent, shapeOf(rounded))
                    .semantics { contentDescription = tr("Letter {0}, drag to scroll", current) }
                    .pointerInput(track) {
                        detectVerticalDragGestures(
                            onDragStart = { dragY = progress * track; dragging = true },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                            onVerticalDrag = { change, dy ->
                                change.consume()
                                dragY = (dragY + dy).coerceIn(0f, track)
                                val info = listState.layoutInfo
                                val total = info.totalItemsCount
                                if (total > 0) {
                                    val frac = dragY / track
                                    val last = (total - info.visibleItemsInfo.size).coerceAtLeast(0)
                                    val target = if (frac >= 0.999f) total - 1 else (frac * last).roundToInt().coerceIn(0, total - 1)
                                    scope.launch { listState.scrollToItem(target) }
                                }
                            }
                        )
                    }
                    .padding(start = 8.dp, bottom = 2.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                BasicText(current.lowercase(), style = textStyle(26, FontWeight.Light, Color.White))
            }
        }
    }
}

// The swing-in on return to All apps: rows turn in from the left edge one after another, top first, as on
// Windows Phone 8.1. Every list row goes through these, so each one gets the same hinge.
private const val LIST_ROW_DP = 56f
private const val LIST_ROW_STEP_MS = 19.8f
private const val LIST_IN_MS = 288f
private const val LIST_MAX_ROWS = 16f
internal const val LIST_IN_TOTAL_MS = LIST_MAX_ROWS * LIST_ROW_STEP_MS + LIST_IN_MS

private fun LazyListScope.swingItem(state: LauncherState, key: Any, content: @Composable LazyItemScope.() -> Unit) =
    item(key = key) { val scope = this; Box(Modifier.listSwing(state).heldBack(state.heldRow != null, state.animations)) { scope.content() } }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun LazyListScope.swingSticky(state: LauncherState, key: Any, content: @Composable LazyItemScope.() -> Unit) =
    stickyHeader(key = key) { val scope = this; Box(Modifier.listSwing(state)) { scope.content() } }

private fun <T : Any> LazyListScope.swingItems(state: LauncherState, list: List<T>, key: (T) -> Any, content: @Composable LazyItemScope.(T) -> Unit) =
    items(list, key = key) { t -> val scope = this; Box(Modifier.listSwing(state).heldBack(state.heldRow.let { it != null && it != key(t) }, state.animations)) { scope.content(t) } }

private fun Modifier.listSwing(state: LauncherState): Modifier = composed {
    val d = LocalDensity.current.density
    // Where the row is on screen, kept without state: read only when the layer is drawn
    val top = remember { floatArrayOf(0f) }
    this
        .onPlaced { top[0] = it.positionInRoot().y }
        .graphicsLayer {
            if (!state.swingList || state.phase != com.winlauncher.app.data.Phase.In) return@graphicsLayer
            val delay = (top[0] / d / LIST_ROW_DP).coerceIn(0f, LIST_MAX_ROWS) * LIST_ROW_STEP_MS
            val local = ((state.turnstile.value - delay) / LIST_IN_MS).coerceIn(0f, 1f)
            val prog = (1f - local) * (1f - local) * (1f - local)
            if (prog <= 0f) return@graphicsLayer
            // Hinge on the screen's left edge (the list has 16 dp of padding)
            transformOrigin = TransformOrigin(if (size.width > 0f) -16f * d / size.width else 0f, 0.5f)
            rotationY = -80f * prog
            cameraDistance = 14f * d
            // Still waiting to swing: hidden, so no sliver shows at the edge
            if (prog >= 0.999f) alpha = 0f
        }
}

/** Marks an app list row that is one of Win Launcher's own apps; its key is the tile key ("w:calc"). */
internal const val BUILT_IN_CLASS = "winlauncher.builtin"

internal val AppItem.isBuiltIn: Boolean get() = className == BUILT_IN_CLASS

/**
 * Win Launcher's own apps that can also be listed in the app list, in this order. The photos hub only when it is the
 * photos app picked, notes only when turned on (the others open something either way).
 */
internal fun listableBuiltIns(state: LauncherState): List<String> = listOf(
    com.winlauncher.app.data.WEATHER_TILE, com.winlauncher.app.data.CLOCK_TILE, com.winlauncher.app.data.CALC_TILE,
    com.winlauncher.app.data.MUSIC_TILE, com.winlauncher.app.data.PHOTOS_TILE, com.winlauncher.app.data.PEOPLE_TILE,
    com.winlauncher.app.data.NOTES_TILE, com.winlauncher.app.data.BATTERY_TILE, com.winlauncher.app.data.STEPS_TILE,
    com.winlauncher.app.data.STORAGE_TILE, com.winlauncher.app.data.DATA_TILE
).filter { key ->
    when (key) {
        com.winlauncher.app.data.PHOTOS_TILE -> state.photosApp == com.winlauncher.app.data.PHOTOS_BUILTIN
        com.winlauncher.app.data.NOTES_TILE -> state.isOn(com.winlauncher.app.data.InnerApp.Notes)
        else -> true
    }
}

/** The line icon of one of the launcher's own apps, as on its tile. */
internal fun builtInGlyph(key: String): androidx.compose.ui.graphics.vector.ImageVector? = when (key) {
    com.winlauncher.app.data.WEATHER_TILE -> Glyphs.cloud
    com.winlauncher.app.data.CLOCK_TILE -> Glyphs.clock
    com.winlauncher.app.data.CALC_TILE -> Glyphs.calculator
    com.winlauncher.app.data.MUSIC_TILE -> Glyphs.music
    com.winlauncher.app.data.PHOTOS_TILE -> Glyphs.photo
    com.winlauncher.app.data.PEOPLE_TILE -> Glyphs.people
    com.winlauncher.app.data.NOTES_TILE -> Glyphs.note
    com.winlauncher.app.data.BATTERY_TILE -> Glyphs.battery
    com.winlauncher.app.data.STEPS_TILE -> Glyphs.steps
    com.winlauncher.app.data.STORAGE_TILE -> Glyphs.storage
    com.winlauncher.app.data.DATA_TILE -> Glyphs.signal
    else -> null
}

/** The size a built-in tile gets when pinned: wide for clock, weather and music, small for the calculator. */
internal fun builtInTileSize(key: String): TileSize = when (key) {
    com.winlauncher.app.data.CLOCK_TILE, com.winlauncher.app.data.WEATHER_TILE, com.winlauncher.app.data.MUSIC_TILE -> TileSize.Wide
    com.winlauncher.app.data.SETTINGS_TILE, com.winlauncher.app.data.CALC_TILE -> TileSize.Small
    else -> TileSize.Medium
}

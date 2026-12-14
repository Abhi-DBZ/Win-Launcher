package com.winlauncher.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.winlauncher.app.core.AppItem
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.CallEntry
import com.winlauncher.app.core.ContactDetails
import com.winlauncher.app.core.ContactGroup
import com.winlauncher.app.core.HubContact
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.Person
import com.winlauncher.app.data.TileSize
import com.winlauncher.app.data.contactKey
import com.winlauncher.app.data.parseContact
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.launch

private const val DAY_MS = 24L * 60 * 60 * 1000

// ================================================================ games

/**
 * The games hub: every game on the phone in one place. Games are found by themselves (the category
 * an app gives itself); + adds any other app, and "remove from games" takes one out. Pivots: the
 * games played lately, the whole collection A to Z, and new ones from the last two weeks.
 */
@Composable
fun GamesScreen(state: LauncherState, repo: AppRepository, apps: List<AppItem>, actions: LauncherActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    var adding by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    val games = remember(apps, state.gamesAdded, state.gamesRemoved, state.hidden) {
        apps.filter { state.isGame(it) && it.key !in state.hidden }
    }
    val now = remember(state.resumeSignal) { System.currentTimeMillis() }
    val opened = state.lastOpened
    val played = games.filter { opened[it.key] != null }.sortedByDescending { opened[it.key] }
    val fresh = games.filter { it.installedAt > 0 && now - it.installedAt < 14 * DAY_MS }.sortedByDescending { it.installedAt }
    // Behind the headers: the last game played (else the first one), its own icon in its own colours, blurred
    val backGame = played.firstOrNull() ?: games.firstOrNull()
    val backIcon by produceState<ImageBitmap?>(null, backGame?.key) { value = backGame?.let { repo.icon(it, white = false, sizePx = 256) } }
    val backdrop: @Composable (() -> Float) -> Unit = { pos -> PageBackdrop(backIcon, state.animations, pos, soft = true) }

    Box(Modifier.fillMaxSize()) {
        MetroPage(
            app = "games",
            pivots = listOf("played", "collection", "new"),
            onBack = onClose,
            actions = listOf(BarAction(Glyphs.plus, "add a game") { menuFor = null; adding = true }),
            turnstile = state.animations,
            startPivot = if (played.isEmpty()) 1 else 0,
            backdrop = backdrop.takeIf { state.photosBackdrop && backIcon != null }
        ) { page ->
            val list = when (page) { 0 -> played; 1 -> games; else -> fresh }
            if (list.isEmpty()) {
                Hint(
                    when (page) {
                        0 -> "The games you open from Win Launcher show here, the last one played first."
                        1 -> "No games found on this phone. Tap + to add an app as a game."
                        else -> "Games installed in the last two weeks show here."
                    }
                )
            }
            // "played" starts with a big banner for the last game played; every page then shows games as tiles
            val first = if (page == 0) list.firstOrNull() else null
            val rest = if (first != null) list.drop(1) else list
            fun nameOf(app: AppItem) = state.customs[app.key]?.label?.takeIf { it.isNotBlank() } ?: app.label
            fun subOf(app: AppItem) = when (page) {
                2 -> agoText("installed", app.installedAt, now)
                else -> opened[app.key]?.let { agoText("played", it, now) }
            }
            val menu: @Composable (AppItem) -> Unit = { app ->
                GameMenu(
                    name = nameOf(app),
                    pinned = state.isOnStart(app.key),
                    canUninstall = app.isMainUser,
                    onPin = { if (state.isOnStart(app.key)) state.unpinTile(app.key) else state.pin(app.key); menuFor = null },
                    onRemove = { state.setGame(app.key, false); menuFor = null },
                    onInfo = { menuFor = null; repo.openAppInfo(app) },
                    onUninstall = { menuFor = null; repo.uninstall(app) }
                )
            }
            fun tap(app: AppItem) { if (menuFor != null) menuFor = null else actions.openApp(app) }
            fun hold(app: AppItem) { menuFor = if (menuFor == app.key) null else app.key }
            Column {
                first?.let { app ->
                    ContinueBanner(app, nameOf(app), subOf(app), state, repo, onTap = { tap(app) }, onHold = { hold(app) })
                    AnimatedVisibility(menuFor == app.key, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { menu(app) }
                    if (rest.isNotEmpty()) {
                        Spacer(Modifier.height(18.dp))
                        BasicText("more games", style = textStyle(15, FontWeight.SemiBold, p.muted))
                        Spacer(Modifier.height(8.dp))
                    }
                }
                rest.chunked(GAME_COLUMNS).forEach { row ->
                    key(row.first().key) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { app ->
                                GameTile(
                                    app, nameOf(app), if (page == 0) null else subOf(app), state, repo,
                                    Modifier.weight(1f), onTap = { tap(app) }, onHold = { hold(app) }
                                )
                            }
                            repeat(GAME_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        // The held game's menu unfolds under its row of tiles
                        val held = row.firstOrNull { it.key == menuFor }
                        AnimatedVisibility(held != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                            held?.let { menu(it) }
                        }
                    }
                }
            }
        }
        // Registered after the page's own, so back folds an open menu away first
        BackHandler(enabled = menuFor != null && !adding) { menuFor = null }
        AnimatedVisibility(adding, enter = slideInVertically { it / 10 } + fadeIn(), exit = fadeOut(tween(150))) {
            AddGamePicker(state, repo, apps, onPick = { state.setGame(it.key, true); adding = false }, onClose = { adding = false })
        }
    }
}

/** "played today", "played yesterday", "played 5 days ago". */
private fun agoText(verb: String, time: Long, now: Long): String {
    val zone = ZoneId.systemDefault()
    val days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(time).atZone(zone).toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
    return when {
        days <= 0L -> "$verb today"
        days == 1L -> "$verb yesterday"
        else -> "$verb $days days ago"
    }
}

private const val GAME_COLUMNS = 3

/**
 * The last game played, as a wide banner: the tile colour with the game's own icon (in its own colours) and,
 * big and faint, the same icon running off the right edge. Tap plays it, hold unfolds the menu under it.
 */
@Composable
private fun ContinueBanner(
    app: AppItem,
    name: String,
    sub: String?,
    state: LauncherState,
    repo: AppRepository,
    onTap: () -> Unit,
    onHold: () -> Unit
) {
    val p = LocalPalette.current
    val colour = state.customs[app.key]?.tileColor?.let { Color(it) } ?: p.accent
    val icon by produceState<ImageBitmap?>(null, app.key) { value = repo.icon(app, white = false, sizePx = 256) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(156.dp)
            .clip(shapeOf(state.rounded))
            .background(colour)
            .semantics {
                contentDescription = "Continue playing $name"
                role = Role.Button
                onClick { onTap(); true }
                onLongClick(label = "Options") { onHold(); true }
            }
            .pointerInput(app.key) { detectTapGestures(onTap = { onTap() }, onLongPress = { onHold() }) }
    ) {
        icon?.let {
            Image(
                it, contentDescription = null,
                modifier = Modifier
                    .size(190.dp)
                    .align(Alignment.CenterEnd)
                    .offset(x = 46.dp)
                    .alpha(0.22f)
            )
        }
        Row(Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.Bottom) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(68.dp)) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                BasicText("CONTINUE PLAYING", style = textStyle(12, FontWeight.SemiBold, Color.White.copy(alpha = 0.8f)))
                BasicText(name, style = textStyle(26, FontWeight.Light, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub != null) BasicText(sub, style = textStyle(13, color = Color.White.copy(alpha = 0.8f)), maxLines = 1)
            }
        }
    }
}

/** A game as a square tile: its icon as set in Win Settings, its name at the bottom, and [sub] under the tile. */
@Composable
private fun GameTile(
    app: AppItem,
    name: String,
    sub: String?,
    state: LauncherState,
    repo: AppRepository,
    modifier: Modifier,
    onTap: () -> Unit,
    onHold: () -> Unit
) {
    val p = LocalPalette.current
    val custom = state.customs[app.key]
    val white = state.whiteIcons
    val pack = state.iconPack
    val spec = custom?.icon
    val icon by produceState<ImageBitmap?>(null, app.key, white, pack, spec) { value = repo.icon(app, white, 160, pack, spec) }
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shapeOf(state.rounded))
                .background(custom?.tileColor?.let { Color(it) } ?: p.accent)
                .semantics {
                    contentDescription = name
                    role = Role.Button
                    onClick { onTap(); true }
                    onLongClick(label = "Options") { onHold(); true }
                }
                .pointerInput(app.key) { detectTapGestures(onTap = { onTap() }, onLongPress = { onHold() }) }
        ) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(0.46f).align(Alignment.Center)) }
            BasicText(
                name, style = textStyle(12, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 7.dp, end = 7.dp, bottom = 5.dp)
            )
        }
        if (sub != null) BasicText(sub, style = textStyle(12, color = p.accentText), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
    }
}

/** The dark menu that unfolds under a held game (its banner, or its row of tiles). */
@Composable
private fun GameMenu(
    name: String,
    pinned: Boolean,
    canUninstall: Boolean,
    onPin: () -> Unit,
    onRemove: () -> Unit,
    onInfo: () -> Unit,
    onUninstall: () -> Unit
) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp, bottom = 10.dp)) {
        BasicText(name, style = textStyle(14, FontWeight.SemiBold, p.accentText), maxLines = 1, overflow = TextOverflow.Ellipsis)
        HubMenuItem(if (pinned) "unpin from Start" else "pin to Start", onPin)
        HubMenuItem("remove from games", onRemove)
        HubMenuItem("app info", onInfo)
        if (canUninstall) HubMenuItem("uninstall", onUninstall)
    }
}

/**
 * An app as a square tile, the same as in the app list: the tile colour (the accent, or the app's own colour
 * set on its edit page) with its icon as set in Win Settings (white or original colours, icon pack, picked icon).
 */
@Composable
private fun AppSquare(app: AppItem, size: Dp, state: LauncherState, repo: AppRepository) {
    val p = LocalPalette.current
    val white = state.whiteIcons
    val pack = state.iconPack
    val custom = state.customs[app.key]
    val spec = custom?.icon
    val icon by produceState<ImageBitmap?>(null, app.key, white, pack, spec) { value = repo.icon(app, white, 128, pack, spec) }
    Box(
        Modifier.size(size).background(custom?.tileColor?.let { Color(it) } ?: p.accent, shapeOf(state.rounded)),
        contentAlignment = Alignment.Center
    ) {
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(size * 2 / 3)) }
    }
}

@Composable
private fun HubMenuItem(text: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    BasicText(text, style = textStyle(17, color = p.fg), modifier = Modifier.fillMaxWidth().plainClick(text, onClick).padding(vertical = 10.dp))
}

/** A back arrow and a big light title, for full-screen pages that are not pivots. */
@Composable
private fun HubHeader(title: String, onBack: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).plainClick("Back", onBack), contentAlignment = Alignment.Center) { Glyph(Glyphs.back, p.fg, 22.dp) }
        BasicText(title, style = textStyle(32, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Puts any app in the games hub: tap one. */
@Composable
private fun AddGamePicker(state: LauncherState, repo: AppRepository, apps: List<AppItem>, onPick: (AppItem) -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    BackHandler(onBack = onClose)
    val others = remember(apps, state.gamesAdded, state.gamesRemoved, state.hidden) {
        apps.filter { !state.isGame(it) && it.key !in state.hidden }
    }
    Column(Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) { detectTapGestures { } }) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        HubHeader("add a game", onClose)
        Box(Modifier.padding(horizontal = 20.dp)) { Hint("Tap an app to put it in games.") }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            items(others, key = { it.key }) { app ->
                Row(
                    Modifier.fillMaxWidth().plainClick("Add ${app.label} to games") { onPick(app) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppSquare(app, 48.dp, state, repo)
                    Spacer(Modifier.width(14.dp))
                    BasicText(app.label, style = textStyle(20, SemiLight, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            item(key = "end") { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
        }
    }
}

// ================================================================ people

/**
 * The people hub: everyone A to Z (with search), favourites (starred), groups, recent calls and the
 * people on the people tile. Tapping someone opens their contact card.
 */
@Composable
fun PeopleHub(state: LauncherState, repo: AppRepository, actions: LauncherActions, onClose: () -> Unit) {
    val tick = state.resumeSignal
    val allowed = remember(tick) { repo.hasContactsPermission() }
    val callsAllowed = remember(tick) { repo.hasCallLogPermission() }
    val contacts by produceState<List<HubContact>?>(null, allowed, tick) { value = repo.allContacts() }
    val groups by produceState<List<ContactGroup>?>(null, allowed, tick) { value = repo.contactGroups() }
    val calls by produceState(emptyList<CallEntry>(), callsAllowed, tick) { value = repo.recentCalls() }
    var tileMenu by remember { mutableStateOf<Person?>(null) }
    val open: (Person) -> Unit = { state.personCard = it }
    // The letter grid: tap a letter box in "all" to jump to a letter, as in the app list
    var jumpOpen by remember { mutableStateOf(false) }
    var letterIndex by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    val allList = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val askContacts = { actions.requestPermission(Manifest.permission.READ_CONTACTS) }
    // Behind the headers: the photo of a favourite (else someone on the people tile)
    val backPhoto by produceState<ImageBitmap?>(null, contacts, state.people) {
        val lookups = (contacts.orEmpty().filter { it.starred }.map { it.lookup } + state.people.map { it.lookup }).distinct().take(12)
        value = lookups.firstNotNullOfOrNull { repo.contactPhoto(it, sizePx = 720) }
    }
    val backdrop: @Composable (() -> Float) -> Unit = { pos -> PageBackdrop(backPhoto, state.animations, pos) }

    Box(Modifier.fillMaxSize()) {
        MetroPage(
            app = "people",
            pivots = listOf("all", "favorites", "groups", "recent", "tile"),
            onBack = onClose,
            covered = state.personCard != null,
            actions = listOf(
                BarAction(Glyphs.plus, "new contact") {
                    actions.startIntent(Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI))
                }
            ),
            turnstile = state.animations,
            fill = true,
            backdrop = backdrop.takeIf { state.photosBackdrop && backPhoto != null }
        ) { page ->
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    page == 4 -> TilePeople(state, repo, open, onAdd = actions::pickPerson, onHold = { tileMenu = it })
                    !allowed -> Column(Modifier.padding(horizontal = 20.dp)) {
                        ActionRow("Allow contacts", "Your people, their photos, favourites and groups show here. Nothing leaves your phone.", askContacts)
                    }
                    page == 0 -> AllPeople(contacts, state, repo, open, allList, onLetters = { jumpOpen = true }, onIndex = { letterIndex = it })
                    page == 1 -> FavoritePeople(contacts, state, repo, open)
                    page == 2 -> GroupList(groups, state, repo, open)
                    else -> RecentPeople(calls, callsAllowed, state, repo, open, actions)
                }
            }
        }
        BackHandler(enabled = tileMenu != null) { tileMenu = null }
        BackHandler(enabled = jumpOpen) { jumpOpen = false }
        AnimatedVisibility(
            jumpOpen,
            enter = fadeIn(tween(if (state.animations) 90 else 0)),
            exit = if (state.animations) fadeOut(tween(160)) + androidx.compose.animation.scaleOut(tween(160), targetScale = 1.06f) else fadeOut(tween(0))
        ) {
            JumpGrid(
                animate = state.animations,
                present = letterIndex.keys,
                rounded = state.rounded,
                onPick = { letter ->
                    jumpOpen = false
                    letterIndex[letter]?.let { at -> scope.launch { allList.scrollToItem(at) } }
                },
                onDismiss = { jumpOpen = false }
            )
        }
        tileMenu?.let { person ->
            BottomMenu(
                person.name,
                listOf(
                    "remove from people tile" to { state.removePerson(person.lookup); tileMenu = null },
                    "pin to Start as own tile" to { state.pin(contactKey(person.lookup, person.name), TileSize.Medium); tileMenu = null },
                    "cancel" to { tileMenu = null }
                ),
                onDismiss = { tileMenu = null }
            )
        }
    }
}

/** A contact's photo in a square (the list thumbnail, or the full photo when [big]), or their initials on the accent. */
@Composable
internal fun PersonThumb(lookup: String, name: String, size: Dp, state: LauncherState, repo: AppRepository, big: Boolean = false) {
    val p = LocalPalette.current
    val photo by produceState<ImageBitmap?>(null, lookup, state.resumeSignal) { value = repo.contactPhoto(lookup, small = !big) }
    Box(Modifier.size(size).clip(shapeOf(state.rounded)).background(p.accent), contentAlignment = Alignment.Center) {
        val ph = photo
        if (ph != null) {
            Image(ph, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            BasicText(initialsOf(name), style = textStyle((size.value * 0.38f).toInt().coerceAtLeast(12), FontWeight.Light, Color.White))
        }
    }
}

internal fun initialsOf(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" }

private fun letterOfName(name: String): String {
    val ch = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
    return if (ch != null && ch in 'A'..'Z') ch.toString() else "#"
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AllPeople(
    contacts: List<HubContact>?,
    state: LauncherState,
    repo: AppRepository,
    onOpen: (Person) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onLetters: () -> Unit,
    onIndex: (Map<String, Int>) -> Unit
) {
    val p = LocalPalette.current
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val groups = remember(contacts, q) {
        contacts.orEmpty()
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
            .groupBy { letterOfName(it.name) }
            .toSortedMap(compareBy { if (it == "#") "" else it })
    }
    // Where each letter box sits in the list, for the letter grid
    LaunchedEffect(groups) {
        var i = 0
        onIndex(groups.entries.associate { (letter, list) -> (letter to i).also { i += 1 + list.size } })
    }
    Column(Modifier.fillMaxSize()) {
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = textStyle(16, color = p.fg),
            cursorBrush = SolidColor(p.accent),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics { contentDescription = "Search people" },
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().height(44.dp).border(2.dp, p.outline, shapeOf(state.rounded)).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Glyph(Glyphs.search, p.fg, 20.dp)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) BasicText("Search people", style = textStyle(16, color = Color(0xFF8A8A8A)))
                        inner()
                    }
                }
            }
        )
        Spacer(Modifier.height(6.dp))
        when {
            contacts == null -> Unit
            groups.isEmpty() -> Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                BasicText(if (q.isEmpty()) "nobody here yet" else "nobody matches", style = textStyle(22, FontWeight.Light, p.muted))
            }
            else -> LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 20.dp, end = 12.dp, bottom = 12.dp)) {
                groups.forEach { (letter, list) ->
                    stickyHeader(key = "h:$letter") {
                        Box(Modifier.fillMaxWidth().background(p.bg).padding(top = 8.dp, bottom = 4.dp)) {
                            Box(
                                Modifier.size(44.dp).border(2.dp, p.accent, shapeOf(state.rounded))
                                    .plainClick("Jump to a letter") { if (q.isEmpty()) onLetters() }
                                    .padding(start = 7.dp, bottom = 1.dp),
                                contentAlignment = Alignment.BottomStart
                            ) { BasicText(letter.lowercase(), style = textStyle(24, FontWeight.Light, p.fg)) }
                        }
                    }
                    items(list, key = { it.lookup }) { c ->
                        Row(
                            Modifier.fillMaxWidth().plainClick(c.name) { onOpen(c.person) }.padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PersonThumb(c.lookup, c.name, 48.dp, state, repo)
                            Spacer(Modifier.width(14.dp))
                            BasicText(c.name, style = textStyle(22, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** Starred contacts as photo squares, three to a row. */
@Composable
private fun FavoritePeople(contacts: List<HubContact>?, state: LauncherState, repo: AppRepository, onOpen: (Person) -> Unit) {
    val p = LocalPalette.current
    val starred = contacts.orEmpty().filter { it.starred }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (contacts != null && starred.isEmpty()) Hint("Star people in your contacts app and they show here.")
        starred.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c ->
                    Column(Modifier.weight(1f).plainClick(c.name) { onOpen(c.person) }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                                PersonThumb(c.lookup, c.name, maxWidth, state, repo, big = true)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        BasicText(c.name, style = textStyle(13, color = p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Contact groups with how many are in each and their faces; tap unfolds the people. */
@Composable
private fun GroupList(groups: List<ContactGroup>?, state: LauncherState, repo: AppRepository, onOpen: (Person) -> Unit) {
    val p = LocalPalette.current
    var openId by remember { mutableStateOf<Long?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (groups != null && groups.isEmpty()) Hint("No groups yet. Make groups (family, work...) in your contacts app and they show here.")
        groups.orEmpty().forEach { g ->
            val open = openId == g.id
            Column(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().plainClick(g.title) { openId = if (open) null else g.id }) {
                    BasicText(g.title.lowercase(Locale.getDefault()), style = textStyle(26, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(if (g.members.size == 1) "1 person" else "${g.members.size} people", style = textStyle(14, color = p.accentText))
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        g.members.take(6).forEach { m -> key(m.lookup) { PersonThumb(m.lookup, m.name, 40.dp, state, repo) } }
                    }
                }
                AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Column(Modifier.padding(top = 8.dp)) {
                        g.members.forEach { m ->
                            BasicText(
                                m.name,
                                style = textStyle(20, FontWeight.Light, p.fg),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().plainClick(m.name) { onOpen(m) }.padding(vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** The newest calls, one row per person or number. Saved people open their card; other numbers are called. */
@Composable
private fun RecentPeople(
    calls: List<CallEntry>,
    allowed: Boolean,
    state: LauncherState,
    repo: AppRepository,
    onOpen: (Person) -> Unit,
    actions: LauncherActions
) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val recent = remember(calls) { calls.distinctBy { it.lookup ?: tailOf(it.number) }.take(40) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!allowed) ActionRow("Allow call history", "The people you talked to lately show here.") { actions.requestPermission(Manifest.permission.READ_CALL_LOG) }
        else if (recent.isEmpty()) Hint("Nobody yet: the people you call show here.")
        recent.forEach { c ->
            val name = c.name ?: c.number
            Row(
                Modifier.fillMaxWidth().plainClick(name) {
                    val lookup = c.lookup
                    if (lookup != null) onOpen(Person(lookup, name)) else actions.callNumber(c.number)
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                val lookup = c.lookup
                if (lookup != null) PersonThumb(lookup, name, 48.dp, state, repo)
                else Box(Modifier.size(48.dp).clip(shapeOf(state.rounded)).background(p.fg.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.people, p.fg, 22.dp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(name, style = textStyle(22, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(
                        "${callKind(c.type)}, ${whenText(ctx, c.time)}",
                        style = textStyle(14, color = if (c.type == CallLog.Calls.MISSED_TYPE) p.accentText else p.muted),
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** The people on the people tile: tap for their card, hold to remove them or give them their own tile. */
@Composable
private fun TilePeople(state: LauncherState, repo: AppRepository, onOpen: (Person) -> Unit, onAdd: () -> Unit, onHold: (Person) -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Hint("The people on your people tile. Tap someone for their card, hold to remove them.")
        val cells: List<Person?> = state.people.toList() + listOf(null)
        cells.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { person ->
                    if (person == null) {
                        Column(Modifier.weight(1f).plainClick("Add someone", onAdd)) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(1f).background(p.fg.copy(alpha = 0.08f), shapeOf(state.rounded)),
                                contentAlignment = Alignment.Center
                            ) { BasicText("+", style = textStyle(40, FontWeight.Light, p.fg)) }
                            Spacer(Modifier.height(4.dp))
                            BasicText("add", style = textStyle(13, color = p.muted))
                        }
                    } else {
                        Column(
                            Modifier.weight(1f).pointerInput(person.lookup) {
                                detectTapGestures(onTap = { onOpen(person) }, onLongPress = { onHold(person) })
                            }
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                                    PersonThumb(person.lookup, person.name, maxWidth, state, repo, big = true)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            BasicText(person.name, style = textStyle(13, color = p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

private fun tailOf(number: String) = number.filter(Char::isDigit).takeLast(9)

private fun callKind(type: Int): String = when (type) {
    CallLog.Calls.INCOMING_TYPE -> "incoming"
    CallLog.Calls.OUTGOING_TYPE -> "outgoing"
    CallLog.Calls.MISSED_TYPE -> "missed"
    CallLog.Calls.REJECTED_TYPE -> "declined"
    CallLog.Calls.BLOCKED_TYPE -> "blocked"
    CallLog.Calls.VOICEMAIL_TYPE -> "voicemail"
    else -> "call"
}

/** "14:05" today, "yesterday 14:05", else "3 Dec 14:05" (with the year when it is not this year). */
private fun whenText(ctx: android.content.Context, time: Long): String {
    val zone = ZoneId.systemDefault()
    val at = Instant.ofEpochMilli(time).atZone(zone)
    val today = java.time.LocalDate.now(zone)
    val clock = java.time.format.DateTimeFormatter.ofPattern(if (android.text.format.DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm a", Locale.getDefault())
    val day = at.toLocalDate()
    return when {
        day == today -> at.format(clock)
        day == today.minusDays(1) -> "yesterday " + at.format(clock)
        day.year == today.year -> at.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())) + " " + at.format(clock)
        else -> at.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
    }
}

/** "14 May 1990", or "14 May" when saved without a year; anything else as saved. */
private fun birthdayText(raw: String): String {
    val m = Regex("""^(?:(\d{4})|-)-(\d{1,2})-(\d{1,2})""").find(raw.trim()) ?: return raw
    val month = m.groupValues[2].toIntOrNull()?.takeIf { it in 1..12 } ?: return raw
    val day = m.groupValues[3].toIntOrNull() ?: return raw
    val name = java.time.Month.of(month).getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())
    return "$day $name" + m.groupValues[1].let { if (it.isNotEmpty()) " $it" else "" }
}

// ================================================================ contact card

/**
 * One person's card: profile (photo, call or text each number, WhatsApp, email, birthday) and
 * history (the calls with them). The app bar pins them to Start, puts them on the people tile or
 * edits them in the phone's contacts app.
 */
@Composable
fun ContactCard(person: Person, state: LauncherState, repo: AppRepository, actions: LauncherActions, onClose: () -> Unit) {
    val tick = state.resumeSignal
    val allowed = remember(tick) { repo.hasContactsPermission() }
    val callsAllowed = remember(tick) { repo.hasCallLogPermission() }
    // null = still reading; the Pair's second is null when the contact is gone
    val loaded by produceState<Pair<Boolean, ContactDetails?>?>(null, person.lookup, allowed, tick) {
        value = true to repo.contactDetails(person.lookup)
    }
    val details = loaded?.second
    val name = details?.name?.ifBlank { null } ?: person.name
    val calls by produceState(emptyList<CallEntry>(), details, callsAllowed) {
        val tails = details?.numbers?.map { tailOf(it.second) }?.toSet().orEmpty()
        value = if (tails.isEmpty()) emptyList() else repo.recentCalls().filter { it.lookup == person.lookup || tailOf(it.number) in tails }
    }
    val whatsApp by produceState<Intent?>(null, details) {
        value = details?.numbers?.firstOrNull()?.let { repo.whatsAppIntent(person.lookup, it.second) }
    }
    val pinned = state.tiles.firstOrNull { parseContact(it.key)?.lookup == person.lookup }
    val onTile = state.people.any { it.lookup == person.lookup }
    val ctx = LocalContext.current
    // Their photo, dimmed behind the name and headers (none when they have no photo)
    val photo by produceState<ImageBitmap?>(null, person.lookup, allowed, tick) { value = repo.contactPhoto(person.lookup, sizePx = 720) }
    val backdrop: @Composable (() -> Float) -> Unit = { pos -> PageBackdrop(photo, state.animations, pos) }

    MetroPage(
        app = name,
        pivots = listOf("profile", "history"),
        onBack = onClose,
        turnstile = state.animations,
        enterDelayMs = if (state.peopleOpen) 135 else 0,
        backdrop = backdrop.takeIf { state.photosBackdrop && photo != null },
        actions = listOf(
            BarAction(Glyphs.pin, if (pinned != null) "unpin" else "pin to Start") {
                if (pinned != null) state.unpinKey(pinned.key) else state.pin(contactKey(person.lookup, name), TileSize.Medium)
            },
            BarAction(Glyphs.people, if (onTile) "off people tile" else "on people tile") {
                if (onTile) state.removePerson(person.lookup) else state.addPerson(Person(person.lookup, name))
            },
            BarAction(Glyphs.pencil, "edit") {
                val uri = details?.uri
                if (uri == null || !actions.startIntent(Intent(Intent.ACTION_EDIT, Uri.parse(uri)))) actions.openPerson(person)
            }
        )
    ) { page ->
        if (page == 0) {
            Profile(person, name, details, loaded != null, allowed, whatsApp, state, repo, actions)
        } else {
            CallHistory(calls, callsAllowed, name, ctx, actions)
        }
    }
}

@Composable
private fun ColumnScope.Profile(
    person: Person,
    name: String,
    details: ContactDetails?,
    loaded: Boolean,
    allowed: Boolean,
    whatsApp: Intent?,
    state: LauncherState,
    repo: AppRepository,
    actions: LauncherActions
) {
    val p = LocalPalette.current
    fun text(number: String) {
        if (state.isOn(com.winlauncher.app.data.InnerApp.Messages)) state.openMessages(number)
        else actions.startIntent(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))))
    }
    fun mail(email: String) { actions.startIntent(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(email)))) }
    // Their photo across the top (their initials on the accent when they have none)
    Box(Modifier.fillMaxWidth().height(210.dp)) {
        PersonHero(person.lookup, name, state, repo)
        if (details?.starred == true) {
            BasicText(
                "★ favourite", style = textStyle(13, FontWeight.SemiBold, Color.White),
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.45f), shapeOf(state.rounded)).padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
    when {
        !allowed -> ActionRow("Allow contacts", "Their numbers, email and birthday show here.") { actions.requestPermission(Manifest.permission.READ_CONTACTS) }
        loaded && details == null -> Hint("This contact is no longer on the phone.")
    }
    details?.let { d ->
        // The four ways to reach them, as round buttons under the photo
        val number = d.numbers.firstOrNull()?.second
        val email = d.emails.firstOrNull()?.second
        if (number != null || email != null || whatsApp != null) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                number?.let { n ->
                    CardAction(Glyphs.phone, "call") { actions.callNumber(n) }
                    CardAction(Glyphs.message, "text") { text(n) }
                }
                whatsApp?.let { wa -> CardAction(Glyphs.chat, "whatsapp") { actions.startIntent(wa) } }
                email?.let { e -> CardAction(Glyphs.mail, "email") { mail(e) } }
            }
        }
        // Every number and email: tap the line to call or write, the small round button to text
        d.numbers.forEach { (label, n) ->
            DetailLine(label.lowercase(Locale.getDefault()), n, "Call $n", { actions.callNumber(n) }) {
                Box(Modifier.size(40.dp).border(2.dp, p.fg, androidx.compose.foundation.shape.CircleShape).plainClick("Text $n") { text(n) }, contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.message, p.fg, 18.dp)
                }
            }
        }
        d.emails.forEach { (label, e) -> DetailLine("email ${label.lowercase(Locale.getDefault())}", e, "Email $e", { mail(e) }) {} }
        d.birthday?.let { b ->
            Column {
                BasicText("birthday", style = textStyle(22, FontWeight.Light, p.fg))
                BasicText(birthdayText(b), style = textStyle(14, color = p.accentText))
            }
        }
    }
    MetroItem("open in contacts", "the phone's own contact page") { actions.openPerson(person) }
}

/** A contact's photo filling the box, or their initials big on the accent. */
@Composable
private fun PersonHero(lookup: String, name: String, state: LauncherState, repo: AppRepository) {
    val photo by produceState<ImageBitmap?>(null, lookup, state.resumeSignal) { value = repo.contactPhoto(lookup, sizePx = 720) }
    Box(Modifier.fillMaxSize().clip(shapeOf(state.rounded)).background(LocalPalette.current.accent), contentAlignment = Alignment.Center) {
        val ph = photo
        if (ph != null) Image(ph, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else BasicText(initialsOf(name), style = textStyle(72, FontWeight.Light, Color.White))
    }
}

/** A round button with its word under it (call, text, whatsapp, email). */
@Composable
private fun CardAction(glyph: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.plainClick(label, onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).border(2.dp, p.fg, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            Glyph(glyph, p.fg, 24.dp)
        }
        Spacer(Modifier.height(5.dp))
        BasicText(label, style = textStyle(13, color = p.fg))
    }
}

/** One number or email: its label over the value (in the accent), tappable; [end] sits on the right. */
@Composable
private fun DetailLine(label: String, value: String, describe: String, onClick: () -> Unit, end: @Composable () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).plainClick(describe, onClick).padding(vertical = 2.dp)) {
            BasicText(label, style = textStyle(20, FontWeight.Light, p.fg), maxLines = 1)
            BasicText(value, style = textStyle(15, color = p.accentText), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
}

@Composable
private fun ColumnScope.CallHistory(calls: List<CallEntry>, allowed: Boolean, name: String, ctx: android.content.Context, actions: LauncherActions) {
    val p = LocalPalette.current
    if (!allowed) {
        ActionRow("Allow call history", "Your calls with ${name.substringBefore(' ')} show here.") { actions.requestPermission(Manifest.permission.READ_CALL_LOG) }
        return
    }
    if (calls.isEmpty()) Hint("No calls with ${name.substringBefore(' ')} yet.")
    calls.take(60).forEach { c ->
        Column(Modifier.fillMaxWidth().plainClick("Call ${c.number}") { actions.callNumber(c.number) }) {
            BasicText(
                callKind(c.type),
                style = textStyle(22, FontWeight.Light, if (c.type == CallLog.Calls.MISSED_TYPE) p.accentText else p.fg)
            )
            val length = if (c.seconds > 0) "%d:%02d".format(c.seconds / 60, c.seconds % 60) else null
            BasicText(
                listOfNotNull(c.label?.lowercase(Locale.getDefault()), c.number, whenText(ctx, c.time), length).joinToString(", "),
                style = textStyle(14, color = p.muted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

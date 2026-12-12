package com.winlauncher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.sp
import com.winlauncher.app.data.TileSize
import java.text.Collator
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.winlauncher.app.core.AppItem
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.Person
import java.util.Locale

/** Header shared by the folder and people pages: back arrow, big light title, optional pencil. */
@Composable
private fun OverlayHeader(title: String, onBack: () -> Unit, onEdit: (() -> Unit)? = null) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.offset(x = (-8).dp).size(44.dp).plainClick("Back", onBack), contentAlignment = Alignment.Center) {
            Glyph(Glyphs.back, p.fg, 24.dp)
        }
        BasicText(
            title.lowercase(Locale.getDefault()),
            style = textStyle(32, FontWeight.Light, p.fg),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onEdit != null) {
            Box(Modifier.size(44.dp).plainClick("Rename or recolour", onEdit), contentAlignment = Alignment.Center) {
                Glyph(Glyphs.pencil, p.fg, 22.dp)
            }
        }
    }
}

/** A small menu along the bottom of the screen. */
@Composable
private fun BottomMenu(title: String, items: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    ) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(p.bg)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BasicText(title, style = textStyle(20, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            items.forEach { (label, action) ->
                BasicText(
                    label,
                    style = textStyle(17, color = p.fg),
                    modifier = Modifier.fillMaxWidth().plainClick(label, action).padding(vertical = 12.dp)
                )
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** Win Settings, add a tile: the picker makes a new folder instead of changing one. */
const val NEW_FOLDER = "new"

/**
 * Ticks apps for a folder, full screen: the + in an open folder (apps already inside start ticked),
 * or a new folder from Win Settings (with a name and a tile size on top). Done or add to Start
 * saves; cancel and back leave things as they were.
 */
@Composable
fun FolderPicker(
    state: LauncherState,
    repo: AppRepository,
    folderKey: String,
    apps: List<AppItem>,
    onClose: () -> Unit
) {
    val p = LocalPalette.current
    val isNew = folderKey == NEW_FOLDER
    var picked by remember(folderKey) { mutableStateOf<Set<String>>(if (isNew) emptySet() else state.folders[folderKey].orEmpty().toSet()) }
    var name by remember(folderKey) { mutableStateOf("") }
    var size by remember(folderKey) { mutableStateOf(TileSize.Medium) }
    val focus = LocalFocusManager.current
    BackHandler { onClose() }
    fun labelOf(a: AppItem) = state.customs[a.key]?.label?.takeIf { it.isNotBlank() } ?: a.label
    val collator = remember { Collator.getInstance() }
    // Hidden apps are left out, unless already in this folder
    val list = remember(apps, state.hidden, folderKey) {
        apps.filter { it.key !in state.hidden || it.key in picked }.sortedWith { x, y -> collator.compare(labelOf(x), labelOf(y)) }
    }
    val folderName = state.customs[folderKey]?.label?.takeIf { it.isNotBlank() } ?: "folder"

    Box(Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp)) {
                BasicText(
                    if (isNew) "WIN SETTINGS" else "ADD APPS TO ${folderName.uppercase(Locale.getDefault())}",
                    style = textStyle(13, FontWeight.SemiBold, p.fg).copy(letterSpacing = 1.sp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (isNew) BasicText("new folder", style = textStyle(40, FontWeight.Light, p.fg))
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)
            ) {
                if (isNew) {
                    item(key = "name") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BasicText("name", style = textStyle(14, color = p.muted))
                            NameField(name, "folder") { name = it }
                            Spacer(Modifier.height(8.dp))
                            BasicText("tile size", style = textStyle(14, color = p.muted))
                            ChipRow(listOf("small" to TileSize.Small, "medium" to TileSize.Medium, "wide" to TileSize.Wide), size, state.rounded) { size = it }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
                item(key = "count") {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (isNew) BasicText("apps", style = textStyle(14, color = p.muted), modifier = Modifier.weight(1f))
                        BasicText(
                            if (picked.isEmpty()) "tick the apps for this folder" else "${picked.size} in the folder",
                            style = textStyle(15, FontWeight.SemiBold, p.accentText)
                        )
                    }
                }
                listItems(list, key = { it.key }) { app ->
                    val on = app.key in picked
                    TickRow(app, labelOf(app), on, state, repo) { picked = if (on) picked - app.key else picked + app.key }
                }
            }
            // App bar, Windows Phone style
            Row(
                Modifier.fillMaxWidth().background(if (p.dark) Color(0xFF1F1F1F) else Color(0xFFDDDDDD)).padding(top = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                if (isNew) {
                    RoundAction(Glyphs.check, "add to Start", "Add the folder to Start", enabled = picked.isNotEmpty()) {
                        val keys = list.map { it.key }.filter { it in picked }
                        state.addFolder(name, size, keys)
                        onClose()
                        state.settingsOpen = false
                    }
                } else {
                    RoundAction(Glyphs.check, "done", "Done") {
                        state.setFolderApps(folderKey, list.map { it.key }.filter { it in picked })
                        onClose()
                    }
                }
                RoundAction(Glyphs.close, "cancel", "Cancel", onClick = onClose)
            }
            Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars).background(if (p.dark) Color(0xFF1F1F1F) else Color(0xFFDDDDDD)))
        }
    }
}

/** One app with a tick box, its icon square and its name; tap anywhere on the row to tick. */
@Composable
private fun TickRow(app: AppItem, name: String, on: Boolean, state: LauncherState, repo: AppRepository, onFlip: () -> Unit) {
    val p = LocalPalette.current
    val custom = state.customs[app.key]
    val white = state.whiteIcons
    val pack = state.iconPack
    val icon by produceState<ImageBitmap?>(null, app.key, white, pack, custom?.icon) {
        value = repo.icon(app, white, 128, pack, custom?.icon)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, interactionSource = null, indication = null, role = Role.Checkbox) { onFlip() }
            .semantics { contentDescription = name }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MetroCheckBox(on, state.rounded)
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(48.dp).background(custom?.tileColor?.let { Color(it) } ?: p.accent, shapeOf(state.rounded)), contentAlignment = Alignment.Center) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(32.dp)) }
        }
        Spacer(Modifier.width(14.dp))
        BasicText(name, style = textStyle(20, SemiLight, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A white text box with an accent edge while typing, as on Windows Phone. */
@Composable
private fun NameField(value: String, placeholder: String, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = { onChange(it.take(40)) },
        singleLine = true,
        textStyle = textStyle(18, color = Color(0xFF111111)),
        cursorBrush = SolidColor(p.accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = "Folder name" },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .border(2.dp, if (focused) p.accent else Color.White)
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                if (value.isEmpty()) BasicText(placeholder, style = textStyle(18, color = Color(0xFF767676)))
                inner()
            }
        }
    )
}

/**
 * The people tile opened: favourite contacts. Tap opens their contact card (call, message,
 * WhatsApp...), hold removes them, the last square adds someone.
 */
@Composable
fun PeopleScreen(
    state: LauncherState,
    repo: AppRepository,
    onOpenPerson: (Person) -> Unit,
    onAdd: () -> Unit,
    onAllowPhotos: () -> Unit,
    onClose: () -> Unit
) {
    val p = LocalPalette.current
    var menuFor by remember { mutableStateOf<Person?>(null) }
    BackHandler { if (menuFor != null) menuFor = null else onClose() }
    @Suppress("UNUSED_VARIABLE") val permissionTick = state.resumeSignal
    val photosAllowed = repo.hasContactsPermission()

    Box(Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            OverlayHeader("people", onClose)
            if (!photosAllowed && state.people.isNotEmpty()) {
                ActionRow("Show their photos", "Tap to allow contacts access. It is only used for the photos here.", onAllowPhotos)
                Spacer(Modifier.height(8.dp))
            }
            Hint("Tap someone for their contact card. Hold to remove them.")
            Spacer(Modifier.height(12.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.people.toList(), key = { it.lookup }) { person ->
                    Column(
                        Modifier.pointerInput(person.lookup) {
                            detectTapGestures(onTap = { onOpenPerson(person) }, onLongPress = { menuFor = person })
                        }
                    ) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(p.accent, shapeOf(state.rounded))) {
                            PersonSquare(person, Color.White, state, repo)
                        }
                        Spacer(Modifier.height(4.dp))
                        BasicText(person.name, style = textStyle(13, color = p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                item(key = "add") {
                    Column(Modifier.plainClick("Add someone", onAdd)) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f).background(p.fg.copy(alpha = 0.08f), shapeOf(state.rounded)),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText("+", style = textStyle(40, FontWeight.Light, p.fg))
                        }
                        Spacer(Modifier.height(4.dp))
                        BasicText("add", style = textStyle(13, color = p.muted))
                    }
                }
            }
        }
        menuFor?.let { person ->
            BottomMenu(
                person.name,
                listOf(
                    "remove from people" to { state.removePerson(person.lookup); menuFor = null },
                    "pin to Start as own tile" to { state.pin(com.winlauncher.app.data.contactKey(person.lookup, person.name), TileSize.Medium); menuFor = null },
                    "cancel" to { menuFor = null }
                ),
                onDismiss = { menuFor = null }
            )
        }
    }
}

/** A strip at the bottom after a tile is unpinned: undo puts it back. It goes by itself after 5 seconds. */
@Composable
fun UndoBar(state: LauncherState) {
    val p = LocalPalette.current
    val u = state.lastUnpinned
    androidx.compose.runtime.LaunchedEffect(u) {
        if (u != null) { kotlinx.coroutines.delay(5000); if (state.lastUnpinned === u) state.lastUnpinned = null }
    }
    val last = remember { arrayOfNulls<com.winlauncher.app.data.Unpinned>(1) }
    if (u != null) last[0] = u
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        androidx.compose.animation.AnimatedVisibility(
            visible = u != null,
            enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut()
        ) {
            val shown = u ?: last[0]
            Column(Modifier.fillMaxWidth().background(if (p.dark) Color(0xFF1F1F1F) else Color(0xFFDDDDDD)).pointerInput(Unit) { detectTapGestures { } }) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        "unpinned " + (shown?.label?.ifBlank { null }?.lowercase(Locale.getDefault()) ?: "tile"),
                        style = textStyle(16, color = p.fg),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    BasicText(
                        "undo",
                        style = textStyle(16, FontWeight.SemiBold, p.accentText),
                        modifier = Modifier.plainClick("Undo unpin") { state.undoUnpin() }.padding(horizontal = 20.dp, vertical = 16.dp)
                    )
                }
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}

/** A contact tile's menu: call and message (with a number), WhatsApp when it is installed, their card. */
@Composable
fun ContactMenu(person: Person, state: LauncherState, repo: AppRepository, actions: LauncherActions) {
    val number by produceState<String?>(null, person.lookup) { value = repo.contactNumber(person.lookup) }
    val whatsApp by produceState<android.content.Intent?>(null, number) { value = number?.let { repo.whatsAppIntent(person.lookup, it) } }
    val close = { state.contactMenu = null }
    BackHandler { close() }
    val items = buildList<Pair<String, () -> Unit>> {
        number?.let { n ->
            add("call" to { actions.callNumber(n); close() })
            add("message" to { actions.startIntent(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + android.net.Uri.encode(n)))); close() })
            whatsApp?.let { wa -> add("whatsapp" to { actions.startIntent(wa); close() }) }
        }
        add("contact card" to { actions.openPerson(person); close() })
        if (number == null && !repo.hasContactsPermission()) {
            add("allow contacts (for call and message)" to { actions.requestPermission(android.Manifest.permission.READ_CONTACTS); close() })
        }
        add("cancel" to close)
    }
    BottomMenu(person.name, items, onDismiss = close)
}

/**
 * A new version of Win Launcher, as a Windows Phone reminder: a band at the top with the version, "later"
 * and "download" (or "install" once it is downloaded). Tapping the band opens the updates page with the
 * full release notes. Each pop-up shows once; "later" or any button puts it away.
 */
@Composable
fun UpdateBanner(state: LauncherState, actions: LauncherActions) {
    val p = LocalPalette.current
    val st by actions.updater.state.collectAsState()
    val s = st
    val release = when (s) {
        is com.winlauncher.app.core.UpdateState.Available -> s.release
        is com.winlauncher.app.core.UpdateState.Downloaded -> s.release
        else -> null
    }
    val ready = s is com.winlauncher.app.core.UpdateState.Downloaded
    val key = release?.let { it.version + if (ready) ":install" else ":new" }
    val show = key != null && key != state.updateSeen && state.onboarded && !state.settingsOpen &&
        !state.actionCenterOpen && state.innerApp == null && state.editKey == null
    androidx.compose.animation.AnimatedVisibility(
        visible = show,
        enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(260)) { -it },
        exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(200)) { -it }
    ) {
        val r = release ?: return@AnimatedVisibility
        fun seen() { if (key != null) state.updateSeen = key }
        Column(
            Modifier
                .fillMaxWidth()
                .background(if (p.dark) androidx.compose.ui.graphics.Color(0xFF1F1F1F) else androidx.compose.ui.graphics.Color(0xFFE6E6E6))
                .plainClick("Win Launcher ${r.version}: see what is new") {
                    seen()
                    state.settingsPage = "updates"
                    state.settingsOpen = true
                }
        ) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(36.dp).background(p.accent, CircleShape), contentAlignment = Alignment.Center) {
                    Glyph(if (ready) Glyphs.check else Glyphs.download, androidx.compose.ui.graphics.Color.White, 18.dp)
                }
                BasicText(
                    if (ready) "Win Launcher ${r.version} is ready to install" else "Win Launcher ${r.version} is here",
                    style = textStyle(20, color = p.accentText)
                )
                BasicText(
                    if (ready) "Downloaded. Tap here to see what's new." else "A new version. Tap here to see what's new.",
                    style = textStyle(14, color = p.fg)
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BannerButton("later", Modifier.weight(1f)) { seen() }
                    BannerButton(if (ready) "install" else "download", Modifier.weight(1f)) {
                        seen()
                        if (ready) actions.updater.install(r) else actions.updater.download(r)
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier.height(40.dp).border(2.dp, p.fg).plainClick(text, onClick),
        contentAlignment = Alignment.Center
    ) {
        BasicText(text, style = textStyle(15, FontWeight.SemiBold, p.fg))
    }
}

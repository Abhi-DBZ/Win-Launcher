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

/**
 * An open folder: its apps as tiles. Tap opens, hold offers to take the app out. The pencil
 * renames or recolours the folder (the usual edit page).
 */
@Composable
fun FolderScreen(
    state: LauncherState,
    repo: AppRepository,
    folderKey: String,
    apps: List<AppItem>,
    onOpenApp: (AppItem) -> Unit,
    onClose: () -> Unit
) {
    val p = LocalPalette.current
    val inside = state.folders[folderKey].orEmpty().mapNotNull { k -> apps.firstOrNull { it.key == k } }
    val name = state.customs[folderKey]?.label?.takeIf { it.isNotBlank() } ?: "folder"
    var menuFor by remember { mutableStateOf<AppItem?>(null) }
    BackHandler { if (menuFor != null) menuFor = null else onClose() }

    Box(Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            OverlayHeader(name, onClose) { state.editKey = folderKey }
            Hint("Hold an app to take it out of the folder.")
            Spacer(Modifier.height(12.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(inside, key = { it.key }) { app ->
                    AppCell(app, state, repo, onTap = { onOpenApp(app) }, onHold = { menuFor = app })
                }
            }
        }
        menuFor?.let { app ->
            val label = state.customs[app.key]?.label?.takeIf { it.isNotBlank() } ?: app.label
            BottomMenu(
                label,
                listOf(
                    "take out of folder" to { state.takeOutOfFolder(folderKey, app.key); menuFor = null },
                    "cancel" to { menuFor = null }
                ),
                onDismiss = { menuFor = null }
            )
        }
    }
}

/** One app as a square tile with its name, in the user's colours. */
@Composable
private fun AppCell(app: AppItem, state: LauncherState, repo: AppRepository, onTap: () -> Unit, onHold: () -> Unit) {
    val p = LocalPalette.current
    val custom = state.customs[app.key]
    val white = state.whiteIcons
    val pack = state.iconPack
    val icon by produceState<ImageBitmap?>(null, app.key, white, pack, custom?.icon) {
        value = repo.icon(app, white, 128, pack, custom?.icon)
    }
    val bg = custom?.tileColor?.let { Color(it) } ?: p.accent
    val ink = custom?.labelColor?.let { Color(it) } ?: Color.White
    Box(
        Modifier
            .aspectRatio(1f)
            .background(bg, shapeOf(state.rounded))
            .pointerInput(app.key) { detectTapGestures(onTap = { onTap() }, onLongPress = { onHold() }) }
    ) {
        icon?.let {
            Image(it, contentDescription = null, modifier = Modifier.size(40.dp * (custom?.iconScale ?: 1f)).align(Alignment.Center))
        }
        BasicText(
            custom?.label?.takeIf { it.isNotBlank() } ?: app.label,
            style = textStyle(12, SemiLight, ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 7.dp, end = 7.dp, bottom = 5.dp)
        )
    }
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
                    "cancel" to { menuFor = null }
                ),
                onDismiss = { menuFor = null }
            )
        }
    }
}

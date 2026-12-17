package com.winlauncher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.winlauncher.app.core.MusicLibrary
import com.winlauncher.app.core.tr
import com.winlauncher.app.data.LauncherState
import kotlinx.coroutines.launch

/** How many items each section shows on the library's first page before "more". */
private const val SECTION_SHOWN = 6

/**
 * The music page's library: what a music app that shares its library offers (Prism's home, mixes, recents and
 * library), section by section, a search box, and a folder page when one is opened ([stack], Back closes it).
 * Tapping a song asks that app to play it.
 */
@Composable
fun ColumnScope.MusicLibraryPage(
    state: LauncherState,
    lib: MusicLibrary,
    stack: SnapshotStateList<MusicLibrary.Entry>,
    actions: LauncherActions,
    onPlayed: () -> Unit
) {
    val p = LocalPalette.current
    LaunchedEffect(state.musicLibrary) { lib.connect(state.musicLibrary) }
    val src = lib.source
    when {
        src == null -> {
            Hint(tr("No music app here shares its library yet. Install one that does, such as Prism, sign in there once, and your playlists show here."))
            Spacer(Modifier.height(12.dp))
            MetroButton(tr("get Prism"), state.rounded) { actions.openUrl(MusicLibrary.PRISM_URL) }
            Spacer(Modifier.height(18.dp))
            Hint(tr("Spotify and YouTube Music keep working as now: what plays shows under now playing, with play, pause and skip."))
            return
        }
        lib.status == MusicLibrary.Status.Refused -> {
            Hint(tr("{0} lets only Android Auto see its library. Pick another app in Win Settings > music.", src.label))
            return
        }
        lib.status != MusicLibrary.Status.Ready -> { Hint(tr("Opening {0}...", src.label)); return }
    }
    fun play(e: MusicLibrary.Entry) { if (lib.play(e)) onPlayed() }
    val open = stack.lastOrNull()
    if (open != null) {
        BackHandler { stack.removeAt(stack.lastIndex) }
        FolderPage(state, lib, open, onOpen = { stack.add(it) }, onPlay = ::play)
        return
    }
    BasicText(
        tr("from {0}##music library", src.label),
        style = textStyle(13, color = p.muted),
        modifier = Modifier.padding(bottom = 10.dp)
    )
    // Search: results show above the sections until the box is cleared
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MusicLibrary.Entry>?>(null) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    BasicTextField(
        value = query,
        onValueChange = { query = it; if (it.isBlank()) results = null },
        singleLine = true,
        textStyle = textStyle(15, color = p.fg),
        cursorBrush = SolidColor(p.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            val q = query.trim()
            if (q.isNotEmpty()) {
                focus.clearFocus()
                searching = true
                scope.launch { results = lib.search(q); searching = false }
            }
        }),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().border(2.dp, p.muted, shapeOf(state.rounded)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                if (query.isEmpty()) BasicText(tr("search songs, artists, albums"), style = textStyle(15, color = p.muted))
                inner()
            }
        }
    )
    Spacer(Modifier.height(10.dp))
    if (searching) Hint(tr("loading..."))
    results?.let { list ->
        LibraryHeader(tr("results"))
        if (list.isEmpty()) Hint(tr("Nothing found."))
        list.take(40).forEach { e -> LibraryRow(e, lib, state.rounded) { if (e.folder) stack.add(e) else play(e) } }
        Spacer(Modifier.height(8.dp))
    }
    // The app's own sections (Prism: home, made for you, recents, library), each with its first few items
    val sections by produceState<List<MusicLibrary.Entry>?>(null, lib.root) {
        value = lib.root?.let { lib.children(it) } ?: emptyList()
    }
    val list = sections
    if (list == null) { Hint(tr("loading...")); return }
    if (list.isEmpty()) Hint(tr("Nothing found."))
    list.forEach { section ->
        androidx.compose.runtime.key(section.id) {
            if (section.folder) SectionBlock(state, lib, section, onOpen = { stack.add(it) }, onPlay = ::play)
            else LibraryRow(section, lib, state.rounded) { play(section) }
        }
    }
}

/** One of the app's sections on the library's first page: its first few items, then "more". */
@Composable
private fun SectionBlock(
    state: LauncherState,
    lib: MusicLibrary,
    section: MusicLibrary.Entry,
    onOpen: (MusicLibrary.Entry) -> Unit,
    onPlay: (MusicLibrary.Entry) -> Unit
) {
    val p = LocalPalette.current
    val inside by produceState<List<MusicLibrary.Entry>?>(null, section.id) { value = lib.children(section.id) }
    Column {
        LibraryHeader(section.title)
        val items = inside
        when {
            items == null -> Hint(tr("loading..."))
            items.isEmpty() -> Hint(tr("Nothing here yet."))
            else -> {
                items.take(SECTION_SHOWN).forEach { e -> LibraryRow(e, lib, state.rounded) { if (e.folder) onOpen(e) else onPlay(e) } }
                if (items.size > SECTION_SHOWN) {
                    BasicText(
                        tr("more"),
                        style = textStyle(15, color = p.accentText),
                        modifier = Modifier.padding(vertical = 6.dp).plainClick(tr("more")) { onOpen(section) }
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun ColumnScope.FolderPage(
    state: LauncherState,
    lib: MusicLibrary,
    folder: MusicLibrary.Entry,
    onOpen: (MusicLibrary.Entry) -> Unit,
    onPlay: (MusicLibrary.Entry) -> Unit
) {
    val p = LocalPalette.current
    val items by produceState<List<MusicLibrary.Entry>?>(null, folder.id) { value = lib.children(folder.id) }
    BasicText(folder.title, style = textStyle(32, FontWeight.Light, p.fg), maxLines = 2, overflow = TextOverflow.Ellipsis)
    val list = items
    val songs = list?.filter { !it.folder && it.playable }.orEmpty()
    Row(Modifier.padding(top = 2.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (folder.subtitle.isNotBlank()) BasicText(folder.subtitle + "  ", style = textStyle(13, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (songs.isNotEmpty()) {
            BasicText(
                tr("play all"),
                style = textStyle(14, color = p.accentText),
                modifier = Modifier.plainClick(tr("play all")) { onPlay(if (folder.playable) folder else songs.first()) }
            )
        }
    }
    when {
        list == null -> Hint(tr("loading..."))
        list.isEmpty() -> Hint(tr("Nothing here yet."))
        else -> list.take(500).forEach { e -> LibraryRow(e, lib, state.rounded) { if (e.folder) onOpen(e) else onPlay(e) } }
    }
}

@Composable
private fun LibraryHeader(text: String) {
    val p = LocalPalette.current
    BasicText(text.lowercase(), style = textStyle(14, color = p.accentText), modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
}

/** A folder with its cover (or a coloured square), or a song as plain text, as Xbox Music lists them. */
@Composable
private fun LibraryRow(e: MusicLibrary.Entry, lib: MusicLibrary, rounded: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).plainClick(e.title, onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (e.folder) {
            val art by produceState<ImageBitmap?>(null, e.art) { value = e.art?.let { lib.art(it, 160) } }
            Box(Modifier.size(50.dp).clip(shapeOf(rounded)).background(p.accent), contentAlignment = Alignment.Center) {
                val a = art
                if (a != null) Image(a, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Glyph(Glyphs.music, Color.White, 22.dp)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            BasicText(e.title.ifBlank { tr("untitled") }, style = textStyle(19, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (e.subtitle.isNotBlank()) BasicText(e.subtitle, style = textStyle(13, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

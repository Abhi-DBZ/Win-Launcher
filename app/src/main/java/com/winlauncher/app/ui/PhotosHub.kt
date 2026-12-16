package com.winlauncher.app.ui

import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.winlauncher.app.core.MediaAlbum
import com.winlauncher.app.core.MediaItem
import com.winlauncher.app.core.MediaLibrary
import com.winlauncher.app.data.LauncherState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.winlauncher.app.core.tr

/** A photo open full screen: the list it belongs to, which one, and the grid square it grew from (window coordinates). */
private data class ViewerAt(val items: List<MediaItem>, val index: Int, val from: Rect?, val instant: Boolean = false)

/**
 * The launcher's own photos hub, as on Windows Phone 8.1: collection (by day, the first picture of each
 * day big), albums (the phone's folders) and favorites (hearted here). A photo opens full screen,
 * growing out of its square; swipe for the next, pinch or double-tap to zoom.
 */
@Composable
fun PhotosHub(state: LauncherState, actions: LauncherActions, onClose: () -> Unit) {
    val context = LocalContext.current
    val lib = remember { MediaLibrary(context.applicationContext) }
    val allowed = remember(state.resumeSignal) { lib.canRead() }
    val partial = remember(state.resumeSignal) { lib.partial() }
    var reload by remember { mutableIntStateOf(0) }
    val loaded by produceState<List<MediaItem>?>(null, allowed, state.resumeSignal, reload) {
        value = if (!allowed) emptyList() else withContext(Dispatchers.IO) { lib.all() }
    }
    val list = loaded.orEmpty()
    var favs by remember { mutableStateOf(lib.favourites()) }
    var album by remember { mutableStateOf<MediaAlbum?>(null) }
    var viewer by remember { mutableStateOf<ViewerAt?>(null) }
    var viewerGen by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<MediaItem?>(null) }
    val albums = remember(list) { lib.albums(list) }
    val favItems = remember(list, favs) { list.filter { it.id in favs } }
    // The picture behind the headers: a favourite, else the newest photo
    val backItem = remember(list, favs) { favItems.firstOrNull { !it.video } ?: list.firstOrNull { !it.video } }
    fun open(items: List<MediaItem>, i: Int, from: Rect?) { viewer = ViewerAt(items, i, from) }
    val backdrop: @Composable (() -> Float) -> Unit = { pos -> backItem?.let { Backdrop(lib, it, state.animations, pos) } }
    // Select mode: hold a picture, then tap more; share or delete them all at once
    val pick = remember { PhotoPick() }
    val byId = remember(list) { list.associateBy { it.id } }
    val chosen = pick.ids.mapNotNull { byId[it] }
    fun shareChosen() {
        if (chosen.isEmpty()) return
        val uris = ArrayList(chosen.map { it.uri })
        val type = when {
            chosen.all { !it.video } -> "image/*"
            chosen.all { it.video } -> "video/*"
            else -> "*/*"
        }
        val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        send.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        actions.startIntent(Intent.createChooser(send, null))
        pick.clear()
    }

    Box(Modifier.fillMaxSize()) {
        MetroPage(
            app = if (pick.on) tr("{0} selected", pick.ids.size) else tr("photos"),
            pivots = listOf(tr("collection"), tr("albums"), tr("favorites")),
            onBack = onClose,
            turnstile = state.animations,
            fill = true,
            covered = album != null,
            actions = if (pick.on) listOfNotNull(
                BarAction(Glyphs.share, tr("share")) { shareChosen() },
                if (Build.VERSION.SDK_INT >= 30) BarAction(Glyphs.trash, tr("delete")) {
                    actions.deleteMedia(chosen.map { it.uri }) { ok -> if (ok) { pick.clear(); reload++ } }
                } else null,
                BarAction(Glyphs.close, tr("cancel")) { pick.clear() }
            ) else listOf(
                BarAction(Glyphs.camera, tr("camera")) { actions.startIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) },
                BarAction(Glyphs.select, tr("select")) { pick.on = true },
                BarAction(Glyphs.open, tr("gallery app")) {
                    actions.startIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY))
                }
            ),
            backdrop = backdrop.takeIf { state.photosBackdrop && backItem != null }
        ) { page ->
            androidx.compose.runtime.CompositionLocalProvider(LocalPick provides pick) { when {
                !allowed -> Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Hint(tr("Win Launcher needs access to your photos and videos to show them here. They stay on your phone."))
                    MetroButton(tr("allow"), state.rounded) { actions.requestPermissions(lib.permissions()) }
                    Hint(tr("Rather use another gallery? Win Settings > photos: pick the app the photos tile opens."))
                }
                loaded == null -> Box(Modifier.padding(horizontal = 20.dp)) { MetroLoading(tr("Reading your photos...")) }
                list.isEmpty() -> Box(Modifier.padding(horizontal = 20.dp)) { Hint(tr("No photos or videos on this phone yet.")) }
                page == 0 -> CollectionGrid(
                    list, favs, lib, partial, state.rounded,
                    onAllowAll = { actions.requestPermissions(lib.permissions()) }
                ) { i, r -> open(list, i, r) }
                page == 1 -> AlbumList(albums, lib) { album = it }
                else -> if (favItems.isEmpty()) {
                    Box(Modifier.padding(horizontal = 20.dp)) { Hint(tr("Open a photo and tap the heart to keep it here.")) }
                } else FavouritesMosaic(favItems, lib) { i, r -> open(favItems, i, r) }
            } }
        }
        BackHandler(enabled = pick.on && album == null && viewer == null) { pick.clear() }
        album?.let { picked ->
            // The album as the phone has it now (after a delete it is read again)
            val a = albums.firstOrNull { it.id == picked.id } ?: picked
            key(a.id) {
                AlbumPage(state, a, lib, favs, onBack = { album = null }) { i, r -> open(a.items, i, r) }
            }
        }
        viewer?.let { v ->
            key(viewerGen) {
                PhotoViewer(
                    at = v,
                    lib = lib,
                    favs = favs,
                    animate = state.animations && !v.instant,
                    actions = actions,
                    onFavourite = { item, on ->
                        // A rising tap with the heart; a light one taking it away
                        com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Pop.takeIf { on } ?: com.winlauncher.app.core.Feel.Tick, com.winlauncher.app.core.HapticArea.Photos)
                        favs = lib.setFavourite(item.id, on)
                    },
                    onDeleted = { gone, at ->
                        reload++
                        album = album?.let { a -> a.copy(items = a.items - gone).takeIf { it.items.isNotEmpty() } }
                        val left = v.items - gone
                        viewer = if (left.isEmpty()) null else ViewerAt(left, at.coerceAtMost(left.size - 1), null, instant = true)
                        viewerGen++
                    },
                    onEdit = { editing = it },
                    onClose = { viewer = null }
                )
            }
        }
        // The editor, over the photo; a saved edit is a new photo, so the list is read again
        editing?.let { e -> key(e.id) { PhotoEditor(e, lib, actions, onSaved = { reload++ }) { editing = null } } }
    }
}

// ---------------------------------------------------------------- grids

/** The collection's lines: a day's title, then its first five (one big and four small), then four to a line. */
private sealed interface PhotoRow { val key: String }
private data class PhotoDay(val title: String, val count: Int, override val key: String) : PhotoRow
private data class PhotoBig(val at: List<Int>, override val key: String) : PhotoRow
private data class PhotoLine(val at: List<Int>, override val key: String) : PhotoRow

private fun dayTitle(ms: Long, today: LocalDate): String {
    val d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    val days = ChronoUnit.DAYS.between(d, today)
    return when {
        days <= 0L -> tr("today")
        days == 1L -> tr("yesterday")
        days < 7L -> d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()).lowercase()
        else -> d.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())).lowercase()
    }
}

private fun collectionLines(list: List<MediaItem>): List<PhotoRow> {
    val today = LocalDate.now()
    val out = ArrayList<PhotoRow>()
    var i = 0
    while (i < list.size) {
        val title = dayTitle(list[i].takenMs, today)
        var j = i
        while (j < list.size && dayTitle(list[j].takenMs, today) == title) j++
        val group = (i until j).toList()
        out += PhotoDay(title, group.size, "t${list[i].id}")
        val rest = if (group.size >= 5) { out += PhotoBig(group.take(5), "b${list[i].id}"); group.drop(5) } else group
        rest.chunked(4).forEach { out += PhotoLine(it, "l${list[it.first()].id}") }
        i = j
    }
    return out
}

@Composable
private fun CollectionGrid(
    list: List<MediaItem>,
    favs: Set<Long>,
    lib: MediaLibrary,
    partial: Boolean,
    rounded: Boolean,
    onAllowAll: () -> Unit,
    onOpen: (Int, Rect?) -> Unit
) {
    val p = LocalPalette.current
    val lines = remember(list) { collectionLines(list) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Android 14+: only some photos were allowed
        if (partial) item(key = "partial") {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Hint(tr("Only the photos you picked are shown."))
                MetroButton(tr("allow all"), rounded, onClick = onAllowAll)
            }
        }
        items(lines, key = { it.key }) { line ->
            when (line) {
                is PhotoDay -> Row(Modifier.padding(start = 2.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
                    BasicText(line.title, style = textStyle(24, FontWeight.Light, p.fg))
                    Spacer(Modifier.width(8.dp))
                    BasicText("${line.count}", style = textStyle(14, color = p.accentText), modifier = Modifier.padding(bottom = 3.dp))
                }
                is PhotoBig -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    val big = list[line.at[0]]
                    Thumb(big, lib, big.id in favs, Modifier.weight(2f).aspectRatio(1f), px = 512) { r -> onOpen(line.at[0], r) }
                    Column(Modifier.weight(2f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        line.at.drop(1).chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                pair.forEach { k -> Thumb(list[k], lib, list[k].id in favs, Modifier.weight(1f).aspectRatio(1f)) { r -> onOpen(k, r) } }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                is PhotoLine -> ThumbLine(line.at, list, favs, lib, onOpen)
            }
        }
    }
}

@Composable
private fun ThumbLine(at: List<Int>, list: List<MediaItem>, favs: Set<Long>, lib: MediaLibrary, onOpen: (Int, Rect?) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        at.forEach { k -> Thumb(list[k], lib, list[k].id in favs, Modifier.weight(1f).aspectRatio(1f)) { r -> onOpen(k, r) } }
        repeat(4 - at.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun AlbumList(albums: List<MediaAlbum>, lib: MediaLibrary, onOpen: (MediaAlbum) -> Unit) {
    val p = LocalPalette.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items(albums.chunked(2), key = { it.first().id }) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { a ->
                    Column(Modifier.weight(1f)) {
                        // The cover, with the album's second picture peeking out behind it, like a small stack
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(top = 6.dp, end = 6.dp)) {
                            a.items.getOrNull(1)?.let { second ->
                                Box(Modifier.matchParentSize().offset(6.dp, (-6).dp)) {
                                    Thumb(second, lib, false, Modifier.fillMaxSize(), px = 384, selectable = false) { onOpen(a) }
                                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
                                }
                            }
                            Thumb(a.items.first(), lib, false, Modifier.matchParentSize(), px = 384, selectable = false) { onOpen(a) }
                        }
                        Spacer(Modifier.height(8.dp))
                        BasicText(a.name, style = textStyle(18, FontWeight.Light, p.fg), maxLines = 1)
                        BasicText("${a.items.size}", style = textStyle(13, color = p.muted))
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Favourites as a mosaic of square and wide pictures, three across. */
@Composable
private fun FavouritesMosaic(list: List<MediaItem>, lib: MediaLibrary, onOpen: (Int, Rect?) -> Unit) {
    // Line shapes that repeat: wide + square, three squares, square + wide (spans out of 3)
    val rows = remember(list) {
        val shapes = listOf(listOf(2, 1), listOf(1, 1, 1), listOf(1, 2))
        val out = ArrayList<List<Pair<Int, Int>>>()
        var i = 0
        var s = 0
        while (i < list.size) {
            val shape = shapes[s % shapes.size]
            val row = shape.take(list.size - i).mapIndexed { k, span -> (i + k) to span }
            out += row
            i += row.size
            s++
        }
        out
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val unit = (maxWidth - 24.dp - 6.dp) / 3
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items(rows, key = { list[it.first().first].id }) { row ->
                Row(Modifier.fillMaxWidth().height(unit), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.forEach { (k, span) ->
                        Thumb(list[k], lib, false, Modifier.weight(span.toFloat()).fillMaxHeight(), px = if (span > 1) 512 else 256) { r -> onOpen(k, r) }
                    }
                    val used = row.sumOf { it.second }
                    if (used < 3) Spacer(Modifier.weight((3 - used).toFloat()))
                }
            }
        }
    }
}

/** One picture in a grid: loads its thumbnail a few at a time, tilts in a little when pressed. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Thumb(
    item: MediaItem,
    lib: MediaLibrary,
    fav: Boolean,
    modifier: Modifier,
    px: Int = 256,
    selectable: Boolean = true,
    onOpen: (Rect?) -> Unit
) {
    val p = LocalPalette.current
    val pick = if (selectable) LocalPick.current else null
    val chosen = pick != null && item.id in pick.ids
    val cacheKey = if (px > 300) -item.id else item.id
    val bmp by produceState<ImageBitmap?>(MediaLibrary.thumbs.get(cacheKey) ?: MediaLibrary.thumbs.get(-cacheKey), item.id, px) {
        val cached = MediaLibrary.thumbs.get(cacheKey)
        if (cached != null) { value = cached; return@produceState }
        value = MediaLibrary.thumbs.get(-cacheKey)
        withContext(MediaLibrary.loader) { lib.thumbnail(item, px) }?.let { b ->
            val img = b.asImageBitmap()
            MediaLibrary.thumbs.put(cacheKey, img)
            value = img
        }
    }
    val where = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    Box(
        modifier
            .onGloballyPositioned { where[0] = it }
            .graphicsLayer { val s = if (pressed) 0.94f else if (chosen) 0.88f else 1f; scaleX = s; scaleY = s }
            .background(p.fg.copy(alpha = 0.08f))
            .combinedClickable(
                interactionSource = press,
                indication = null,
                onLongClick = pick?.let { pk -> { if (!pk.on) com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Thud, com.winlauncher.app.core.HapticArea.Photos); pk.on = true; pk.toggle(item.id) } },
                onClick = {
                    if (pick?.on == true) pick.toggle(item.id)
                    else onOpen(where[0]?.takeIf { it.isAttached }?.boundsInWindow())
                }
            )
    ) {
        bmp?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        val shadow = Shadow(Color.Black.copy(alpha = 0.8f), blurRadius = 4f)
        if (item.video) {
            BasicText(
                "▶ " + clockText(item.durationMs),
                style = textStyle(11, FontWeight.SemiBold, Color.White).copy(shadow = shadow),
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
            )
        }
        if (fav) Glyph(Glyphs.heartSolid, Color.White, 12.dp, Modifier.align(Alignment.BottomStart).padding(4.dp))
        // Select mode: an empty ring on every picture, the accent tick on the chosen ones
        if (pick?.on == true) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp)
                    .then(if (chosen) Modifier.background(p.accent, CircleShape) else Modifier.border(2.dp, Color.White, CircleShape)),
                contentAlignment = Alignment.Center
            ) { if (chosen) Glyph(Glyphs.check, Color.White, 13.dp) }
        }
    }
}

/** Which pictures are ticked in select mode. Only the hub's own pages provide it (see [LocalPick]). */
private class PhotoPick {
    var on by mutableStateOf(false)
    var ids by mutableStateOf(setOf<Long>())
    fun toggle(id: Long) {
        ids = if (id in ids) ids - id else ids + id
    }
    fun clear() { on = false; ids = emptySet() }
}

/** The hub's selection; null in an album and on album covers, where a hold does nothing. */
private val LocalPick = androidx.compose.runtime.compositionLocalOf<PhotoPick?> { null }

internal fun clockText(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

// ---------------------------------------------------------------- album and backdrop

@Composable
private fun AlbumPage(
    state: LauncherState,
    album: MediaAlbum,
    lib: MediaLibrary,
    favs: Set<Long>,
    onBack: () -> Unit,
    onOpen: (Int, Rect?) -> Unit
) {
    MetroPage(
        app = tr("photos"),
        pivots = listOf(album.name.lowercase()),
        onBack = onBack,
        turnstile = state.animations,
        fill = true,
        enterDelayMs = if (state.animations) 135 else 0
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items(album.items.indices.chunked(4), key = { album.items[it.first()].id }) { at ->
                ThumbLine(at, album.items, favs, lib, onOpen)
            }
        }
    }
}

/** A photo dimmed behind the title and headers, moving slower than the pages when they are swiped. */
@Composable
private fun Backdrop(lib: MediaLibrary, item: MediaItem, animate: Boolean, pos: () -> Float) {
    val bmp by produceState<ImageBitmap?>(null, item.id) {
        value = withContext(Dispatchers.IO) { lib.full(item, 1280) }?.asImageBitmap()
    }
    PageBackdrop(bmp, animate, pos, bright = true)
}

// ---------------------------------------------------------------- the photo, full screen

@Composable
private fun PhotoViewer(
    at: ViewerAt,
    lib: MediaLibrary,
    favs: Set<Long>,
    animate: Boolean,
    actions: LauncherActions,
    onFavourite: (MediaItem, Boolean) -> Unit,
    onDeleted: (MediaItem, Int) -> Unit,
    onEdit: (MediaItem) -> Unit,
    onClose: () -> Unit
) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val open = remember { Animatable(if (animate) 0f else 1f) }
    var closing by remember { mutableStateOf(false) }
    val pager = rememberPagerState(initialPage = at.index.coerceIn(0, (at.items.size - 1).coerceAtLeast(0))) { at.items.size }
    var chrome by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    var rootAt by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // The heart that pops in the middle when a photo becomes a favourite
    val pop = remember { Animatable(0f) }
    // The video playing in the launcher's own player, over the viewer
    var playing by remember { mutableStateOf<MediaItem?>(null) }
    // The frame the viewer shows for that video, for the player to open on (no black flash)
    var poster by remember { mutableStateOf<ImageBitmap?>(null) }
    val first = at.items.getOrNull(at.index)
    val flightThumb = first?.let { MediaLibrary.thumbs.get(-it.id) ?: MediaLibrary.thumbs.get(it.id) }
    LaunchedEffect(Unit) { if (animate) open.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            if (animate) open.animateTo(0f, tween(260, easing = FastOutLinearInEasing))
            onClose()
        }
    }
    BackHandler(enabled = playing == null) { close() }
    val current = at.items.getOrNull(pager.currentPage)
    // Grows out of (and back into) its grid square when that square is known; else it fades
    val flight = at.from != null && flightThumb != null && pager.currentPage == at.index
    val dark = p.copy(bg = Color.Black, fg = Color.White, muted = Color(0xFFA6A6A6), dark = true)

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootAt = it.positionInWindow(); size = it.size }
            .drawBehind { drawRect(Color.Black, alpha = open.value) }
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        val moving = open.value < 1f
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val t = open.value
                if (t < 1f) {
                    if (flight) alpha = 0f else {
                        alpha = t
                        scaleX = 0.9f + 0.1f * t
                        scaleY = 0.9f + 0.1f * t
                    }
                }
            },
            userScrollEnabled = !zoomed,
            beyondViewportPageCount = 1,
            key = { at.items[it].id }
        ) { page ->
            val item = at.items[page]
            ZoomPage(
                item = item,
                lib = lib,
                onTap = { chrome = !chrome },
                onZoom = { z -> if (page == pager.currentPage) zoomed = z },
                onPlay = { frame -> poster = frame; playing = item }
            )
        }
        // In flight: the grid picture moving between its square and the full screen
        if (moving && flight && first != null && flightThumb != null && size.width > 0) {
            val target = fitRect(first, size)
            val from = at.from!!.translate(-rootAt.x, -rootAt.y)
            val r = lerp(from, target, open.value)
            val density = LocalDensity.current
            Image(
                flightThumb, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier
                    .offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }
                    .size(with(density) { r.width.toDp() }, with(density) { r.height.toDp() })
            )
        }
        // The big heart
        if (pop.value > 0f) {
            Glyph(
                Glyphs.heartSolid, Color.White, 96.dp,
                Modifier.align(Alignment.Center).graphicsLayer {
                    val t = pop.value
                    val s = 0.6f + 0.6f * t
                    scaleX = s; scaleY = s
                    alpha = if (t < 0.5f) t * 2f else (1f - t) * 2f
                }
            )
        }
        if (current != null) {
            val show = chrome && !moving
            val bar = remember { Animatable(1f) }
            LaunchedEffect(show) { bar.animateTo(if (show) 1f else 0f, tween(220)) }
            // The date and album at the top
            Column(Modifier.fillMaxWidth().graphicsLayer { alpha = bar.value }) {
                Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                BasicText(
                    SimpleDateFormat("d MMMM yyyy · HH:mm", Locale.getDefault()).format(Date(current.takenMs)) + " · " + current.album,
                    style = textStyle(13, color = Color(0xFFCCCCCC)).copy(shadow = Shadow(Color.Black, blurRadius = 4f)),
                    modifier = Modifier.padding(start = 20.dp, top = 12.dp)
                )
            }
            val fav = current.id in favs
            CompositionLocalProvider(LocalPalette provides dark) {
                Box(
                    Modifier.align(Alignment.BottomCenter).graphicsLayer {
                        translationY = (1f - bar.value) * 120.dp.toPx()
                        alpha = bar.value
                    }
                ) {
                    MetroAppBar(buildList {
                        add(BarAction(Glyphs.share, tr("share")) {
                            actions.startIntent(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).setType(current.mime).putExtra(Intent.EXTRA_STREAM, current.uri)
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                    null
                                )
                            )
                        })
                        add(BarAction(if (fav) Glyphs.heartSolid else Glyphs.heart, if (fav) tr("unfavorite") else tr("favorite")) {
                            onFavourite(current, !fav)
                            if (!fav) scope.launch { pop.snapTo(0f); pop.animateTo(1f, tween(520, easing = LinearOutSlowInEasing)); pop.snapTo(0f) }
                        })
                        if (!current.video) add(BarAction(Glyphs.pencil, tr("edit")) { onEdit(current) })
                        if (Build.VERSION.SDK_INT >= 30) add(BarAction(Glyphs.trash, tr("delete")) {
                            val at2 = pager.currentPage
                            actions.deleteMedia(listOf(current.uri)) { ok -> if (ok) onDeleted(current, at2) }
                        })
                    })
                }
            }
        }
        playing?.let { v -> key(v.id) { VideoPlayer(v, poster, actions) { playing = null; poster = null } } }
    }
}

/** Where a picture sits when it fills the screen without cropping. */
private fun fitRect(item: MediaItem, box: IntSize): Rect {
    val aspect = if (item.width > 0 && item.height > 0) item.width.toFloat() / item.height else 0.75f
    val w = box.width.toFloat()
    val h = box.height.toFloat()
    return if (w / h > aspect) {
        val iw = h * aspect
        Rect((w - iw) / 2f, 0f, (w + iw) / 2f, h)
    } else {
        val ih = w / aspect
        Rect(0f, (h - ih) / 2f, w, (h + ih) / 2f)
    }
}

/** One picture full screen: two fingers (or a double tap) zoom, one finger then moves it; a tap shows or hides the bar. */
@Composable
private fun ZoomPage(item: MediaItem, lib: MediaLibrary, onTap: () -> Unit, onZoom: (Boolean) -> Unit, onPlay: (ImageBitmap?) -> Unit) {
    val full by produceState<ImageBitmap?>(MediaLibrary.thumbs.get(-item.id) ?: MediaLibrary.thumbs.get(item.id), item.id) {
        withContext(Dispatchers.IO) { lib.full(item, 2048) }?.let { value = it.asImageBitmap() }
    }
    val scope = rememberCoroutineScope()
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val isZoomed = scale > 1.01f
    LaunchedEffect(isZoomed) { onZoom(isZoomed) }
    fun clamp(o: Offset, s: Float = scale): Offset {
        val mx = box.width * (s - 1f) / 2f
        val my = box.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    fun zoomTo(s: Float, o: Offset) {
        val s0 = scale
        val o0 = offset
        scope.launch {
            animate(0f, 1f, animationSpec = tween(260, easing = FastOutSlowInEasing)) { v, _ ->
                scale = s0 + (s - s0) * v
                offset = o0 + (o - o0) * v
            }
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(item.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        // One finger at normal size is left to the pager (next / previous photo)
                        if (fingers >= 2 || scale > 1.01f) {
                            val z = event.calculateZoom()
                            val pan = event.calculatePan()
                            val before = scale
                            scale = (scale * z).coerceIn(1f, 5f)
                            // A heavy tap on reaching the largest size, a light one back at the smallest
                            if (scale >= 5f && before < 5f) com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Thud, com.winlauncher.app.core.HapticArea.Photos)
                            if (scale <= 1f && before > 1f) com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Tick, com.winlauncher.app.core.HapticArea.Photos)
                            offset = if (scale <= 1.01f) Offset.Zero else clamp(offset + pan)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(item.id) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (item.video) return@detectTapGestures
                        if (scale > 1.01f) zoomTo(1f, Offset.Zero)
                        else zoomTo(2.5f, clamp(Offset((box.width / 2f - tap.x) * 1.5f, (box.height / 2f - tap.y) * 1.5f), 2.5f))
                    },
                    onTap = { if (item.video) onPlay(full) else onTap() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        full?.let {
            Image(
                it, contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
            )
        }
        if (item.video) {
            Box(
                Modifier.size(76.dp).background(Color.Black.copy(alpha = 0.35f), androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center
            ) { Glyph(Glyphs.playSolid, Color.White, 34.dp) }
        }
    }
}

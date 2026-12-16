package com.winlauncher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.winlauncher.app.core.AppItem
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.IconPackInfo
import com.winlauncher.app.data.BATTERY_TILE
import com.winlauncher.app.data.CLOCK_TILE
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.PEOPLE_TILE
import com.winlauncher.app.data.SETTINGS_TILE
import com.winlauncher.app.data.isFolderKey
import com.winlauncher.app.data.PHOTOS_TILE
import com.winlauncher.app.data.STEPS_TILE
import com.winlauncher.app.data.STORAGE_TILE
import com.winlauncher.app.data.WEATHER_TILE
import java.util.Locale

/** Default names of the built-in tiles. */
fun builtInName(key: String): String? = when (key) {
    CLOCK_TILE -> "Clock"
    BATTERY_TILE -> "Battery"
    WEATHER_TILE -> "Weather"
    STEPS_TILE -> "Steps"
    STORAGE_TILE -> "Storage"
    PHOTOS_TILE -> "Photos"
    PEOPLE_TILE -> "People"
    SETTINGS_TILE -> "Win Settings"
    com.winlauncher.app.data.MUSIC_TILE -> "Music"
    com.winlauncher.app.data.ME_TILE -> "Notifications"
    com.winlauncher.app.data.QUICK_TILE -> "Quick settings"
    com.winlauncher.app.data.NOTES_TILE -> "Notes"
    com.winlauncher.app.data.CALC_TILE -> "Calculator"
    com.winlauncher.app.data.GAMES_TILE -> "Games"
    else -> if (isFolderKey(key)) "Folder" else if (com.winlauncher.app.data.parseWidget(key) != null) "Widget"
        else com.winlauncher.app.data.parseShortcut(key)?.label ?: com.winlauncher.app.data.parseContact(key)?.name
}

/** Icon sizes offered on the edit page; 1.0 is stored as "no change". */
private val IconSizes = listOf(
    "Tiny (60%)" to 0.6f, "Small (80%)" to 0.8f, "Normal" to 1f, "Large (120%)" to 1.2f, "Larger (140%)" to 1.4f,
    "Big (160%)" to 1.6f, "Bigger (180%)" to 1.8f, "Huge (200%)" to 2f, "Huger (225%)" to 2.25f, "Largest (250%)" to 2.5f
)

private val LabelColours: List<Pair<String, Int>> =
    listOf("White" to 0xFFFFFFFF.toInt(), "Black" to 0xFF000000.toInt()) + Accents

/**
 * Name, icon, tile colour and name colour for one app or built-in tile. Changes apply at once,
 * on Start and in the app list.
 */
@Composable
fun EditAppScreen(
    state: LauncherState,
    repo: AppRepository,
    live: com.winlauncher.app.core.LiveInfo,
    weather: com.winlauncher.app.core.WeatherRepository,
    actions: LauncherActions,
    key: String,
    app: AppItem?,
    onClose: () -> Unit
) {
    val p = LocalPalette.current
    val original = app?.label ?: builtInName(key) ?: key
    val custom = state.customs[key]
    var name by remember(key) { mutableStateOf(custom?.label.orEmpty()) }
    var pickerOpen by remember { mutableStateOf(false) }
    // The gallery picture being cut to the tile's square
    var cropUri by remember { mutableStateOf<android.net.Uri?>(null) }
    BackHandler { if (cropUri != null) cropUri = null else if (pickerOpen) pickerOpen = false else onClose() }

    val folder = isFolderKey(key)
    val scale = custom?.iconScale ?: 1f
    val tileColor = custom?.tileColor?.let { Color(it) } ?: p.accent
    val inkColor = custom?.labelColor?.let { Color(it) } ?: Color.White
    val white = state.whiteIcons
    val pack = state.iconPack
    val fills = custom?.fillsTile == true
    val iconPx = if (fills) 360 else 160
    val icon by produceState<ImageBitmap?>(null, key, white, pack, custom?.icon, iconPx) {
        value = when {
            app != null -> repo.icon(app, white, iconPx, pack, custom?.icon)
            custom?.icon != null -> repo.specIcon(custom.icon, iconPx)
            else -> null
        }
    }

    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.offset(x = (-10).dp).size(44.dp).plainClick("Done", onClose), contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.back, p.fg, 24.dp)
                }
                BasicText("EDIT TILE", style = textStyle(13, FontWeight.SemiBold, p.muted).copy(letterSpacing = 1.sp))
            }

            // Live preview
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(132.dp).background(tileColor, shapeOf(state.rounded))) {
                    when {
                        icon != null && fills -> SquareIcon(icon!!, true, 46.dp, state.rounded)
                        icon != null -> Image(icon!!, contentDescription = null, modifier = Modifier.size(46.dp * scale).align(Alignment.Center))
                        folder -> Glyph(Glyphs.folder, inkColor, 46.dp * scale, Modifier.align(Alignment.Center))
                        key == PEOPLE_TILE -> Glyph(Glyphs.people, inkColor, 46.dp * scale, Modifier.align(Alignment.Center))
                        else -> Glyph(Glyphs.photo, inkColor, 46.dp * scale, Modifier.align(Alignment.Center))
                    }
                    BasicText(
                        name.ifBlank { original },
                        style = textStyle(13, SemiLight, inkColor),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = 9.dp, bottom = 6.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                BasicText(
                    name.ifBlank { original }.lowercase(Locale.getDefault()),
                    style = textStyle(32, FontWeight.Light, p.fg),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // The tile's own options, as on its Win Settings page, so they need no trip to Settings
            val ownPage = tileSettingsPage(key, repo)
            if (ownPage != null || folder) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Tile settings")
                    if (folder) ActionRow("Apps in this folder", "Tick the apps to keep in it.") { state.pickFolder = key }
                    else androidx.compose.runtime.CompositionLocalProvider(LocalInEditPage provides true) {
                        SettingsPageContent(ownPage!!, state, repo, live, weather, actions)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Name")
                BasicTextField(
                    value = name,
                    onValueChange = { v ->
                        name = v
                        state.editCustom(key) { it.copy(label = v.takeIf { s -> s.isNotBlank() }) }
                    },
                    singleLine = true,
                    textStyle = textStyle(16, color = p.fg),
                    cursorBrush = SolidColor(p.accent),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Name" },
                    decorationBox = { inner ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .border(2.dp, p.outline, shapeOf(state.rounded))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (name.isEmpty()) BasicText(original, style = textStyle(16, color = Color(0xFF8A8A8A)))
                            inner()
                        }
                    }
                )
                Hint("Leave it empty to use \"$original\".")
            }

            if (!folder) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val picture = com.winlauncher.app.core.IconPictures.isPicture(custom?.icon)
                    SectionTitle("Icon", if (picture) "your picture" else if (custom?.icon != null) "from icon pack" else "default")
                    ChoiceRow(
                        listOf("Default" to 0, "Icon pack" to 1, "Gallery" to 2),
                        if (picture) 2 else if (custom?.icon != null) 1 else 0, state.rounded
                    ) { v ->
                        when (v) {
                            0 -> state.editCustom(key) { it.copy(icon = null, pictureFill = null) }
                            1 -> pickerOpen = true
                            else -> actions.pickIconPicture { cropUri = it }
                        }
                    }
                    if (picture) {
                        ChoiceRow(listOf("Fill the tile" to true, "Icon size" to false), fills, state.rounded) { v ->
                            state.editCustom(key) { it.copy(pictureFill = if (v) null else false) }
                        }
                        Hint("Tap gallery again for another picture. It is always cut to a square.")
                    }
                }
            }

            if (!fills) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Icon size", IconSizes.firstOrNull { it.second == scale }?.first)
                ListPicker(IconSizes, IconSizes.firstOrNull { it.second == scale }?.second ?: 1f, state.rounded) { v ->
                    state.editCustom(key) { it.copy(iconScale = v.takeIf { s -> s != 1f }) }
                }
                Hint("On Start, and at the top of the open folder.")
            }

            SwitchRow(
                "Live tile",
                if (folder) "Show the apps inside on the tile. Off shows a plain folder icon." else if (key == PEOPLE_TILE) "Show their photos on the tile. Off shows a plain icon." else "Flip to show notifications, events or info. Off keeps this tile still.",
                custom?.live != false,
                state.rounded
            ) { on -> state.editCustom(key) { it.copy(live = if (on) null else false) } }

            // When the tile animates: with something new (notifications, events, info), with nothing new
            // (it turns over to its name; the people tile swaps faces), or both
            val widget = com.winlauncher.app.data.parseWidget(key) != null
            val contact = com.winlauncher.app.data.parseContact(key) != null
            val canNews = !folder && !widget && !contact && key != PEOPLE_TILE && key != com.winlauncher.app.data.PHOTOS_TILE
            val canIdle = !folder && !widget && key != com.winlauncher.app.data.PHOTOS_TILE
            if (custom?.live != false && (canNews || canIdle)) {
                if (canNews) SwitchRow(
                    "Animate with news",
                    "Turns over to show notifications, events or info.",
                    custom?.news ?: state.newsTiles,
                    state.rounded
                ) { on -> state.editCustom(key) { it.copy(news = if (on == state.newsTiles) null else on) } }
                if (canIdle) SwitchRow(
                    "Animate with nothing new",
                    if (key == PEOPLE_TILE) "Swaps a few faces now and then." else "Turns over to its name when there are no notifications.",
                    custom?.idle ?: state.idleTiles,
                    state.rounded
                ) { on -> state.editCustom(key) { it.copy(idle = if (on == state.idleTiles) null else on) } }
            }

            if (!folder && key != com.winlauncher.app.data.PHOTOS_TILE && key != PEOPLE_TILE && com.winlauncher.app.data.parseWidget(key) == null && custom?.live != false) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Live tile motion")
                    val motion = custom?.anim ?: state.tileMotion
                    ChoiceRow(listOf("Flip" to "flip", "Slide up" to "slide", "Peek" to "peek"), motion, state.rounded) { v ->
                        state.editCustom(key) { it.copy(anim = if (v == state.tileMotion) null else v) }
                    }
                    Hint(
                        when (motion) {
                            "slide" -> "The other side slides up from below and stays until the next turn."
                            "peek" -> "The other side slides up for a moment, then the tile slides back."
                            else -> "The tile turns over, Windows Phone style."
                        }
                    )
                }
            }

            if (app != null || folder) {
                SwitchRow("Unread count", "The number of unread messages beside the icon.", custom?.badge != false, state.rounded) { on ->
                    state.editCustom(key) { it.copy(badge = if (on) null else false) }
                }
            }

            if (app != null) {
                val isHidden = key in state.hidden
                SwitchRow("Hide from the app list", "It stays on Start if pinned, and search still finds it.", isHidden, state.rounded) { hide ->
                    state.setHidden(key, hide)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Tile colour", if (custom?.tileColor == null) "accent" else Accents.firstOrNull { it.second == custom.tileColor }?.first)
                var ownColour by remember { mutableStateOf(false) }
                ChoiceRow(listOf("Use accent" to 0, "My own colour" to 1), if (ownColour) 1 else if (custom?.tileColor == null) 0 else -1, state.rounded) { v ->
                    if (v == 0) { ownColour = false; state.editCustom(key) { it.copy(tileColor = null) } } else ownColour = !ownColour
                }
                Unfold(ownColour) {
                    ColourPicker(custom?.tileColor ?: p.accent.toArgb(), state.rounded) { c ->
                        state.editCustom(key) { it.copy(tileColor = c) }
                        ownColour = false
                    }
                }
                SwatchGrid(Accents, custom?.tileColor, state.rounded) { c -> state.editCustom(key) { it.copy(tileColor = c) } }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Name colour", LabelColours.firstOrNull { it.second == (custom?.labelColor ?: 0xFFFFFFFF.toInt()) }?.first)
                SwatchGrid(LabelColours, custom?.labelColor ?: 0xFFFFFFFF.toInt(), state.rounded) { c ->
                    state.editCustom(key) { it.copy(labelColor = c.takeIf { v -> v != 0xFFFFFFFF.toInt() }) }
                }
                Hint("Also used for the text on live tiles.")
            }

            ActionRow("Reset this tile", "Back to the default name, icon and colours.") {
                name = ""
                state.setCustom(key, null)
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }

        if (pickerOpen) {
            IconPicker(state, repo, app, onPick = { spec ->
                state.editCustom(key) { it.copy(icon = spec, pictureFill = null) }
                pickerOpen = false
            }, onClose = { pickerOpen = false })
        }
        cropUri?.let { uri ->
            IconCropper(uri, tileColor, state.rounded, onSaved = { spec ->
                state.editCustom(key) { it.copy(icon = spec) }
                cropUri = null
            }, onClose = { cropUri = null })
        }
    }
}

@Composable
private fun IconPicker(
    state: LauncherState,
    repo: AppRepository,
    app: AppItem?,
    onPick: (String) -> Unit,
    onClose: () -> Unit
) {
    val p = LocalPalette.current
    val packs by produceState<List<IconPackInfo>?>(null) { value = repo.installedPacks() }
    var pack by remember { mutableStateOf("") }
    LaunchedEffect(packs) {
        val list = packs ?: return@LaunchedEffect
        if (pack.isBlank()) pack = list.firstOrNull { it.packageName == state.iconPack }?.packageName ?: list.firstOrNull()?.packageName.orEmpty()
    }
    val names by produceState<List<String>?>(null, pack) { value = if (pack.isBlank()) emptyList() else repo.packIconNames(pack, app) }
    var query by remember { mutableStateOf("") }
    val shown = remember(names, query) {
        val q = query.trim().lowercase(Locale.getDefault()).replace(' ', '_')
        names.orEmpty().let { list -> if (q.isEmpty()) list else list.filter { it.lowercase(Locale.getDefault()).contains(q) } }
    }

    Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = 16.dp)) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.offset(x = (-8).dp).size(44.dp).plainClick("Close", onClose), contentAlignment = Alignment.Center) {
                Glyph(Glyphs.back, p.fg, 24.dp)
            }
            BasicText("choose an icon", style = textStyle(28, FontWeight.Light, p.fg))
        }
        when {
            packs == null -> MetroLoading("Looking for icon packs...")
            packs!!.isEmpty() -> Hint(
                "No icon pack is installed. Install one from the Play Store: any icon pack made for Nova, ADW or Lawnchair works."
            )
            else -> {
                if (packs!!.size > 1) {
                    ChoiceRow(packs!!.map { it.label to it.packageName }, pack, state.rounded) { pack = it; query = "" }
                    Spacer(Modifier.height(12.dp))
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = textStyle(16, color = p.fg),
                    cursorBrush = SolidColor(p.accent),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search icons" },
                    decorationBox = { inner ->
                        Row(
                            Modifier.fillMaxWidth().height(44.dp).border(2.dp, p.outline, shapeOf(state.rounded)).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Glyph(Glyphs.search, p.fg, 20.dp)
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f)) {
                                if (query.isEmpty()) BasicText("Search icons", style = textStyle(16, color = Color(0xFF8A8A8A)))
                                inner()
                            }
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                if (names == null) MetroLoading("Reading the icon pack...")
                else Hint("${shown.size} icons" + if (app != null && query.isEmpty()) ". The pack's own icon for this app comes first." else "")
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(68.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shown, key = { it }) { iconName ->
                        val bmp by produceState<ImageBitmap?>(null, pack, iconName) { value = repo.packIcon(pack, iconName) }
                        Box(
                            Modifier
                                .aspectRatio(1f)
                                .background(p.accent.copy(alpha = 0.85f), shapeOf(state.rounded))
                                .plainClick(iconName.replace('_', ' ')) { onPick("pack:$pack/$iconName") },
                            contentAlignment = Alignment.Center
                        ) {
                            bmp?.let { Image(it, contentDescription = null, modifier = Modifier.size(44.dp)) }
                        }
                    }
                }
            }
        }
    }
}

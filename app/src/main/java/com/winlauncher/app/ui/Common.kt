package com.winlauncher.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.winlauncher.app.core.tr

/** A click with no ripple (Metro has none); [label] is read out by TalkBack. */
fun Modifier.plainClick(label: String? = null, onClick: () -> Unit): Modifier =
    this
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
        .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)

fun shapeOf(rounded: Boolean, radius: Int = 10): Shape =
    if (rounded) RoundedCornerShape(radius.dp) else RectangleShape

@Composable
fun SectionTitle(text: String, trailing: String? = null) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        BasicText(text, style = textStyle(16, FontWeight.SemiBold, p.fg), modifier = Modifier.weight(1f))
        if (trailing != null) BasicText(trailing, style = textStyle(14, color = p.muted))
    }
}

@Composable
fun Hint(text: String) {
    val p = LocalPalette.current
    BasicText(text, style = textStyle(13, color = p.muted).copy(lineHeight = textStyle(13, color = p.muted).fontSize * 1.4f))
}

/** Choice chips that wrap onto a second line instead of scrolling sideways. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipRow(options: List<Pair<String, T>>, selected: T, rounded: Boolean, onPick: (T) -> Unit) {
    val p = LocalPalette.current
    val shape = shapeOf(rounded)
    val area = LocalHapticArea.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (label, value) ->
            val on = value == selected
            Box(
                Modifier
                    .height(44.dp)
                    .border(2.dp, if (on) p.accent else p.outline, shape)
                    .background(if (on) p.accent else Color.Transparent, shape)
                    .plainClick { com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, area); onPick(value) }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(label, style = textStyle(15, color = if (on) Color.White else p.fg))
            }
        }
    }
}

/** A settings choice: up to three as buttons in a row, more as a drop-down list (keeps the page compact). */
@Composable
fun <T> ChoiceRow(options: List<Pair<String, T>>, selected: T, rounded: Boolean, onPick: (T) -> Unit) {
    if (options.size > 3) ListPicker(options, selected, rounded, onPick) else ChipRow(options, selected, rounded, onPick)
}

/**
 * Taps anywhere on a page, passed to whoever listens (an open drop-down closes on a tap outside itself).
 * Positions are in window coordinates.
 */
class OutsideTaps {
    private val listeners = ArrayList<(androidx.compose.ui.geometry.Offset) -> Unit>()
    fun add(l: (androidx.compose.ui.geometry.Offset) -> Unit) { listeners.add(l) }
    fun remove(l: (androidx.compose.ui.geometry.Offset) -> Unit) { listeners.remove(l) }
    fun fire(at: androidx.compose.ui.geometry.Offset) { listeners.toList().forEach { it(at) } }
}

/** A Windows Phone text box: white, with a grey frame on a light page so it does not vanish into it. */
fun Modifier.inputBox(rounded: Boolean, dark: Boolean): Modifier =
    this.background(Color.White, shapeOf(rounded, 4))
        .then(if (dark) Modifier else Modifier.border(1.5.dp, Color(0xFF8A8A8A), shapeOf(rounded, 4)))

val LocalOutsideTaps = androidx.compose.runtime.staticCompositionLocalOf<OutsideTaps?> { null }

/** Whose haptics the shared switches, choices and buttons play (Win Settings by default; a built-in app sets its own). */
val LocalHapticArea = androidx.compose.runtime.staticCompositionLocalOf { com.winlauncher.app.core.HapticArea.Settings }

@Composable
fun SwitchRow(title: String, sub: String, on: Boolean, rounded: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val knob by animateDpAsState(if (on) 29.dp else 5.dp, label = "knob")
    val track = shapeOf(rounded, 13)
    val area = LocalHapticArea.current
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, interactionSource = null, indication = null, role = Role.Switch, onValueChange = {
                // A firm click turning on, a lighter tick turning off
                com.winlauncher.app.core.Haptics.play(if (it) com.winlauncher.app.core.Feel.Click else com.winlauncher.app.core.Feel.Tick, area)
                onChange(it)
            })
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(title, style = textStyle(16, FontWeight.SemiBold, p.fg))
            Hint(sub)
        }
        Spacer(Modifier.width(16.dp))
        Box(
            Modifier
                .size(50.dp, 26.dp)
                .border(2.dp, if (on) p.accent else p.fg, track)
                .background(if (on) p.accent else Color.Transparent, track)
        ) {
            Box(
                Modifier
                    .offset(x = knob, y = 5.dp)
                    .size(16.dp)
                    .background(if (on) Color.White else p.fg, shapeOf(rounded, 8))
            )
        }
    }
}

/** The Windows Phone check box: an outlined square, filled with the accent and ticked when on. */
@Composable
fun MetroCheckBox(on: Boolean, rounded: Boolean) {
    val p = LocalPalette.current
    Box(
        Modifier
            .size(26.dp)
            .border(2.dp, if (on) p.accent else p.fg, shapeOf(rounded, 4))
            .background(if (on) p.accent else Color.Transparent, shapeOf(rounded, 4)),
        contentAlignment = Alignment.Center
    ) {
        if (on) Glyph(Glyphs.check, Color.White, 18.dp)
    }
}

/** A row that opens something: a bold title and a grey line under it. */
@Composable
fun ActionRow(title: String, sub: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .plainClick(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        BasicText(title, style = textStyle(16, FontWeight.SemiBold, p.fg))
        Hint(sub)
    }
}

/**
 * Shows [content] by unfolding it downwards (and folds it back up), instead of popping it in:
 * every "more" and expanding part of the settings uses it.
 */
@Composable
fun Unfold(visible: Boolean, spacing: androidx.compose.ui.unit.Dp = 12.dp, content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(260), expandFrom = Alignment.Top) +
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260)),
        exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(200), shrinkTowards = Alignment.Top) +
            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150))
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) { content() }
    }
}

/**
 * An app's icon inside its coloured square, [size] wide; a gallery picture set to fill ([fills]) covers the
 * whole square instead. [radius]: the square's corners when the tiles are rounded.
 */
@Composable
internal fun SquareIcon(icon: androidx.compose.ui.graphics.ImageBitmap, fills: Boolean, size: androidx.compose.ui.unit.Dp, rounded: Boolean, radius: Int = 10) {
    androidx.compose.foundation.Image(
        icon, contentDescription = null,
        contentScale = if (fills) androidx.compose.ui.layout.ContentScale.Crop else androidx.compose.ui.layout.ContentScale.Fit,
        modifier = if (fills) Modifier.fillMaxSize().clip(shapeOf(rounded, radius)) else Modifier.size(size)
    )
}

/** A grid of colour squares, five to a row; [selected] gets a ring. */
@Composable
fun SwatchGrid(colours: List<Pair<String, Int>>, selected: Int?, rounded: Boolean, rows: Int = 2, onPick: (Int) -> Unit) {
    // Only the first [rows] rows until "more colours" is tapped; the rest unfold under them
    val fold = rows * 5
    var more by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val first = if (colours.size <= fold) colours else {
        val head = colours.take(fold)
        val inUse = colours.firstOrNull { it.second == selected }
        if (inUse != null && inUse !in head) head.dropLast(1) + inUse else head
    }
    val rest = colours.filter { it !in first }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SwatchRows(first, selected, rounded, onPick)
        if (rest.isNotEmpty()) {
            Unfold(more) { SwatchRows(rest, selected, rounded, onPick) }
            MoreToggle(more, if (more) tr("fewer colours") else tr("{0} more colours", rest.size)) { more = !more }
        }
    }
}

@Composable
private fun SwatchRows(shown: List<Pair<String, Int>>, selected: Int?, rounded: Boolean, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        shown.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (name, colour) ->
                    val on = colour == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .then(if (on) Modifier.border(3.dp, p.fg, shapeOf(rounded)) else Modifier)
                            .padding(if (on) 6.dp else 0.dp)
                            .background(Color(colour), shapeOf(rounded))
                            .then(if (colour == 0xFF000000.toInt() && p.dark) Modifier.border(1.dp, p.outline, shapeOf(rounded)) else Modifier)
                            .plainClick(tr(name)) { onPick(colour) }
                    )
                }
                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** "more" / "fewer" under a list cut short, so long settings stay compact. */
@Composable
fun MoreToggle(open: Boolean, text: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.plainClick(text, onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(text, style = textStyle(15, FontWeight.SemiBold, p.accentText))
        BasicText(if (open) "  \u25B4" else "  \u25BE", style = textStyle(15, FontWeight.SemiBold, p.accentText))
    }
}

/** Long text (release notes) cut to a few lines, with "more" to read the rest. */
@Composable
fun FoldText(text: String, lines: Int = 6) {
    var open by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableStateOf(false) }
    val long = text.lines().size > lines || text.length > lines * 60
    if (!long) { Hint(text); return }
    Column(Modifier.animateContentSize(androidx.compose.animation.core.tween(250))) {
        Hint(if (open) text else text.lines().take(lines).joinToString("\n").take(lines * 60).trimEnd() + "...")
    }
    MoreToggle(open, if (open) tr("less") else tr("more")) { open = !open }
}

/** One change in the release notes: its bold name (if any) and what it does. */
data class NoteItem(val title: String?, val body: String)

/** GitHub release notes (markdown bullets, "**Name**: text", lines wrapped) as a list of changes. */
fun parseReleaseNotes(text: String): List<NoteItem> {
    val raw = ArrayList<StringBuilder>()
    for (line in text.lines()) {
        val t = line.trim()
        if (t.isEmpty() || t.startsWith("#") || t.startsWith("Co-Authored-By", ignoreCase = true)) continue
        if (t.startsWith("- ") || t.startsWith("* ")) raw.add(StringBuilder(t.drop(2).trim()))
        else if (raw.isEmpty()) raw.add(StringBuilder(t))
        else raw.last().append(' ').append(t)
    }
    val bold = Regex("""^\*\*(.+?)\*\*:?\s*(.*)$""")
    return raw.map { sb ->
        val s = sb.toString()
        val m = bold.find(s)
        if (m != null) NoteItem(m.groupValues[1].trim().trimEnd(':'), m.groupValues[2].replace("**", "").trim())
        else NoteItem(null, s.replace("**", ""))
    }
}

/** Release notes as bullet points: the first few, the rest unfolding under "more changes". */
@Composable
fun ReleaseNotes(text: String, shown: Int = 4) {
    val items = androidx.compose.runtime.remember(text) { parseReleaseNotes(text) }
    var open by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.take(shown).forEach { NoteBullet(it) }
        if (items.size > shown) {
            Unfold(open, 8.dp) { items.drop(shown).forEach { NoteBullet(it) } }
            MoreToggle(open, if (open) tr("fewer") else tr("{0} more changes", items.size - shown)) { open = !open }
        }
    }
}

@Composable
private fun NoteBullet(n: NoteItem) {
    val p = LocalPalette.current
    Row {
        BasicText("\u2022", style = textStyle(15, FontWeight.Bold, p.accentText), modifier = Modifier.width(16.dp))
        val body = textStyle(14, color = p.fg.copy(alpha = 0.8f))
        BasicText(
            androidx.compose.ui.text.buildAnnotatedString {
                if (n.title != null) {
                    pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = p.fg))
                    append(n.title)
                    pop()
                    if (n.body.isNotEmpty()) append(": ")
                }
                append(n.body)
            },
            style = body.copy(lineHeight = body.fontSize * 1.4f)
        )
    }
}

/**
 * A Windows Phone list picker: shows the chosen option in a box; tapped, it opens in place into the
 * whole list, and picking one closes it again.
 */
@Composable
fun <T> ListPicker(options: List<Pair<String, T>>, selected: T, rounded: Boolean, onPick: (T) -> Unit) {
    val p = LocalPalette.current
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val current = options.firstOrNull { it.second == selected }?.first ?: ""
    val area = LocalHapticArea.current
    // Open: back, the arrow row at the top, or a tap anywhere outside the list folds it up again
    val bounds = androidx.compose.runtime.remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    val taps = LocalOutsideTaps.current
    if (open) {
        androidx.activity.compose.BackHandler { open = false }
        if (taps != null) androidx.compose.runtime.DisposableEffect(taps) {
            val listener: (androidx.compose.ui.geometry.Offset) -> Unit = { at -> if (bounds[0]?.contains(at) != true) open = false }
            taps.add(listener)
            onDispose { taps.remove(listener) }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { bounds[0] = it.boundsInWindow() }
            .animateContentSize(androidx.compose.animation.core.tween(220))
            .border(2.dp, if (open) p.accent else p.outline, shapeOf(rounded))
    ) {
        Row(
            Modifier.fillMaxWidth().plainClick(if (open) tr("Close the list") else tr("{0}, tap to change", current)) { com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Tick, area); open = !open }
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(current, style = textStyle(16, color = if (open) p.muted else p.fg), modifier = Modifier.weight(1f))
            BasicText(if (open) "\u25B4" else "\u25BE", style = textStyle(16, color = p.fg))
        }
        if (open) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(p.outline))
            options.forEach { (label, value) ->
                val on = value == selected
                BasicText(
                    label,
                    style = textStyle(16, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) p.accentText else p.fg),
                    modifier = Modifier.fillMaxWidth().plainClick(label) { com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, area); onPick(value); open = false }.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}

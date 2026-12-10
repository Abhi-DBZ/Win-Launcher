package com.winlauncher.app.ui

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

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
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (label, value) ->
            val on = value == selected
            Box(
                Modifier
                    .height(44.dp)
                    .border(2.dp, if (on) p.accent else p.outline, shape)
                    .background(if (on) p.accent else Color.Transparent, shape)
                    .plainClick { onPick(value) }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(label, style = textStyle(15, color = if (on) Color.White else p.fg))
            }
        }
    }
}

@Composable
fun SwitchRow(title: String, sub: String, on: Boolean, rounded: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val knob by animateDpAsState(if (on) 29.dp else 5.dp, label = "knob")
    val track = shapeOf(rounded, 13)
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, interactionSource = null, indication = null, role = Role.Switch, onValueChange = onChange)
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

/** A grid of colour squares, five to a row; [selected] gets a ring. */
@Composable
fun SwatchGrid(colours: List<Pair<String, Int>>, selected: Int?, rounded: Boolean, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        colours.chunked(5).forEach { row ->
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
                            .plainClick(name) { onPick(colour) }
                    )
                }
                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

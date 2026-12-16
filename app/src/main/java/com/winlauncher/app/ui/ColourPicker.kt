package com.winlauncher.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.winlauncher.app.core.tr

private fun hsvToInt(h: Float, s: Float, v: Float): Int = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))

private fun hex(c: Int) = "#%06X".format(c and 0xFFFFFF)

/**
 * Any colour of your own: a saturation/brightness square, a hue bar, and the hex code. Nothing is
 * applied while you drag; "use this colour" hands it over once.
 */
@Composable
fun ColourPicker(initial: Int, rounded: Boolean, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var value by remember { mutableFloatStateOf(start[2]) }
    val colour = hsvToInt(hue, sat, value)
    var text by remember { mutableStateOf(hex(initial)) }
    fun fromHsv() { text = hex(hsvToInt(hue, sat, value)) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Saturation left to right, brightness top to bottom
        val pureHue = Color(hsvToInt(hue, 1f, 1f))
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.7f)
                .pointerInput(Unit) {
                    fun set(o: Offset) {
                        sat = (o.x / size.width).coerceIn(0f, 1f)
                        value = 1f - (o.y / size.height).coerceIn(0f, 1f)
                        fromHsv()
                    }
                    detectTapGestures { set(it) }
                }
                .pointerInput(Unit) {
                    detectDragGestures(onDragStart = { o ->
                        sat = (o.x / size.width).coerceIn(0f, 1f)
                        value = 1f - (o.y / size.height).coerceIn(0f, 1f)
                        fromHsv()
                    }) { change, _ ->
                        change.consume()
                        sat = (change.position.x / size.width).coerceIn(0f, 1f)
                        value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                        fromHsv()
                    }
                }
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, pureHue)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val c = Offset(sat * size.width, (1f - value) * size.height)
            drawCircle(Color.Black, 11.dp.toPx(), c, style = Stroke(4.dp.toPx()))
            drawCircle(Color.White, 11.dp.toPx(), c, style = Stroke(2.dp.toPx()))
        }
        // Hue
        val hues = remember { (0..6).map { Color(hsvToInt(it * 60f, 1f, 1f)) } }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .pointerInput(Unit) {
                    detectTapGestures { o -> hue = (o.x / size.width).coerceIn(0f, 1f) * 360f; fromHsv() }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        hue = (change.position.x / size.width).coerceIn(0f, 1f) * 360f
                        fromHsv()
                    }
                }
        ) {
            drawRect(Brush.horizontalGradient(hues))
            val x = hue / 360f * size.width
            drawRect(Color.White, Offset(x - 3.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(6.dp.toPx(), size.height), style = Stroke(2.dp.toPx()))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).background(Color(colour), shapeOf(rounded)))
            Spacer(Modifier.width(12.dp))
            BasicTextField(
                value = text,
                onValueChange = { v ->
                    text = v.take(7)
                    val clean = v.removePrefix("#")
                    if (clean.length == 6) clean.toLongOrNull(16)?.let { n ->
                        val hsv = FloatArray(3)
                        android.graphics.Color.colorToHSV((0xFF000000 or n).toInt(), hsv)
                        hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                    }
                },
                singleLine = true,
                textStyle = textStyle(18, color = p.fg),
                cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.width(130.dp).semantics { contentDescription = tr("Colour code") },
                decorationBox = { inner ->
                    Box(
                        Modifier.height(46.dp).border(2.dp, p.outline, shapeOf(rounded)).padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) { inner() }
                }
            )
            Spacer(Modifier.weight(1f))
            MetroButton(tr("use"), rounded) { onPick(colour) }
        }
        val bright = (android.graphics.Color.red(colour) * 299 + android.graphics.Color.green(colour) * 587 + android.graphics.Color.blue(colour) * 114) / 1000
        if (bright > 186) Hint(tr("A light colour: white text on tiles may be hard to read."))
    }
}

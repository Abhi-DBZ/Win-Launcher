package com.winlauncher.app.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas as DrawCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.winlauncher.app.core.MediaItem
import com.winlauncher.app.core.MediaLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.winlauncher.app.core.tr

/** The looks a photo can be given in one tap. */
private enum class Look(val label: String) { None("none"), Mono("mono"), Sepia("sepia"), Warm("warm"), Cool("cool"), Vivid("vivid") }

/** Everything done to the photo so far; applied the same way to the preview and, on save, to the full photo. */
private data class Edit(
    val turns: Int = 0,
    val flip: Boolean = false,
    /** The part kept, 0..1 of the turned picture. */
    val crop: Rect = Rect(0f, 0f, 1f, 1f),
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val look: Look = Look.None
) {
    val colourChanged get() = brightness != 0f || contrast != 0f || saturation != 0f || look != Look.None
}

/** The crop shapes offered: name and width / height (null = any shape, 0 = the photo's own). */
private val CROP_SHAPES = listOf("free" to null, "original" to 0f, "square" to 1f, "4:3" to 4f / 3f, "16:9" to 16f / 9f)

/**
 * The photos hub's editor: turn, flip and crop the photo, change brightness, contrast and colour, or give it
 * a look (mono, sepia, warm, cool, vivid). "Save" keeps the original and adds the edited photo as a new one
 * (Pictures/Edited), so nothing is lost. Another editor app is one tap away in the app bar.
 */
@Composable
fun PhotoEditor(item: MediaItem, lib: MediaLibrary, actions: LauncherActions, onSaved: () -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    val dark = p.copy(bg = Color.Black, fg = Color.White, muted = Color(0xFFA6A6A6), dark = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val base by produceState<Bitmap?>(null, item.id) { value = withContext(Dispatchers.IO) { lib.full(item, 1600) } }
    var edit by remember { mutableStateOf(Edit()) }
    var tool by remember { mutableIntStateOf(0) }
    var shape by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    BackHandler { onClose() }

    // The preview: the photo turned and flipped (colours are a filter on top, cheap to change)
    val turned = remember(base, edit.turns, edit.flip) { base?.let { orient(it, edit.turns, edit.flip) } }
    val shown = remember(turned) { turned?.asImageBitmap() }
    val filter = remember(edit.brightness, edit.contrast, edit.saturation, edit.look) {
        if (edit.colourChanged) ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(colourMatrix(edit).array)) else null
    }
    // Width / height of the crop in 0..1 units of the turned picture, for the chosen shape
    fun shapeRatio(i: Int): Float? {
        val t = turned ?: return null
        val want = CROP_SHAPES[i].second ?: return null
        val w = if (want == 0f) t.width.toFloat() / t.height else if (t.height > t.width && want > 1f) 1f / want else want
        return w * t.height / t.width
    }
    fun pickShape(i: Int) {
        shape = i
        edit = edit.copy(crop = shapeRatio(i)?.let { biggest(it) } ?: Rect(0f, 0f, 1f, 1f))
    }
    fun turn(by: Int) { edit = edit.copy(turns = (edit.turns + by + 4) % 4, crop = Rect(0f, 0f, 1f, 1f)); shape = 0 }

    fun save() {
        if (saving) return
        saving = true
        val e = edit
        scope.launch {
            val ok = withContext(Dispatchers.IO) { saveCopy(context, lib, item, e) }
            saving = false
            com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Pop.takeIf { ok } ?: com.winlauncher.app.core.Feel.Double, com.winlauncher.app.core.HapticArea.Photos)
            Toast.makeText(context, if (ok) tr("Saved as a new photo in Edited") else tr("Couldn't save the photo"), Toast.LENGTH_SHORT).show()
            if (ok) { onSaved(); onClose() }
        }
    }

    CompositionLocalProvider(LocalPalette provides dark) {
        Column(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Row(Modifier.padding(start = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).plainClick(tr("Back")) { onClose() }, contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.back, Color.White, 20.dp)
                }
                BasicText(tr("EDIT"), style = textStyle(13, FontWeight.SemiBold, Color.White).copy(letterSpacing = 1.sp))
            }
            // The picture, as large as fits, with the crop frame on top while cropping
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
                val img = shown
                if (img == null) MetroLoading(tr("Opening the photo..."))
                else {
                    val aspect = img.width.toFloat() / img.height
                    val (w, h) = if (maxWidth / maxHeight > aspect) (maxHeight * aspect) to maxHeight else maxWidth to (maxWidth / aspect)
                    Box(Modifier.size(w, h)) {
                        Image(img, contentDescription = null, contentScale = ContentScale.FillBounds, colorFilter = filter, modifier = Modifier.fillMaxSize())
                        if (tool == 0) CropFrame(edit.crop, shapeRatio(shape), p.accent) { edit = edit.copy(crop = it) }
                        else CropShade(edit.crop)
                    }
                }
            }
            // What the selected tool offers
            Box(Modifier.fillMaxWidth().height(116.dp)) {
                when (tool) {
                    0 -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            RoundTool(Glyphs.rotate, tr("turn left"), mirror = true) { turn(-1) }
                            RoundTool(Glyphs.rotate, tr("turn right")) { turn(1) }
                            RoundTool(Glyphs.swap, tr("flip")) { edit = edit.copy(flip = !edit.flip, crop = Rect(1f - edit.crop.right, edit.crop.top, 1f - edit.crop.left, edit.crop.bottom)) }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CROP_SHAPES.forEachIndexed { i, (name, _) ->
                                val on = shape == i
                                Box(
                                    Modifier.border(1.5.dp, if (on) p.accent else Color(0xFF666666)).background(if (on) p.accent else Color.Transparent)
                                        .plainClick(name) { com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, com.winlauncher.app.core.HapticArea.Photos); pickShape(i) }.padding(horizontal = 14.dp, vertical = 6.dp)
                                ) { BasicText(name, style = textStyle(15, color = Color.White)) }
                            }
                        }
                    }
                    1 -> Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        EditSlider(tr("brightness"), edit.brightness, p.accent) { edit = edit.copy(brightness = it) }
                        EditSlider(tr("contrast"), edit.contrast, p.accent) { edit = edit.copy(contrast = it) }
                        EditSlider(tr("colour"), edit.saturation, p.accent) { edit = edit.copy(saturation = it) }
                    }
                    else -> {
                        val small = remember(turned) { turned?.let { scaled(it, 160).asImageBitmap() } }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Look.entries.forEach { look ->
                                val on = edit.look == look
                                val lf = remember(look) {
                                    if (look == Look.None) null
                                    else ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(colourMatrix(Edit(look = look)).array))
                                }
                                Column(Modifier.plainClick(tr(look.label)) { com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, com.winlauncher.app.core.HapticArea.Photos); edit = edit.copy(look = look) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(72.dp).border(if (on) 3.dp else 0.dp, if (on) p.accent else Color.Transparent)) {
                                        small?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = lf, modifier = Modifier.fillMaxSize().padding(if (on) 3.dp else 0.dp)) }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    BasicText(tr(look.label), style = textStyle(13, color = if (on) Color.White else Color(0xFFA6A6A6)))
                                }
                            }
                        }
                    }
                }
            }
            // The tools, as pivot names
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                listOf("crop", "adjust", "looks").forEachIndexed { i, name ->
                    BasicText(
                        name,
                        style = textStyle(26, FontWeight.Light, if (tool == i) Color.White else Color(0xFF6B6B6B)),
                        modifier = Modifier.plainClick(name) { tool = i }
                    )
                }
            }
            MetroAppBar(listOf(
                BarAction(Glyphs.check, if (saving) tr("saving") else tr("save")) { save() },
                BarAction(Glyphs.refresh, tr("undo all")) { edit = Edit(); shape = 0 },
                BarAction(Glyphs.open, tr("other app")) {
                    actions.startIntent(
                        Intent.createChooser(
                            Intent(Intent.ACTION_EDIT).setDataAndType(item.uri, item.mime)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION),
                            null
                        )
                    )
                },
                BarAction(Glyphs.close, tr("cancel")) { onClose() }
            ))
        }
    }
}

/** A round button with its name under it, as in the app bar. */
@Composable
private fun RoundTool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, mirror: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.width(84.dp).plainClick(label) { com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, com.winlauncher.app.core.HapticArea.Photos); onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(40.dp).border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Glyph(icon, Color.White, 18.dp, if (mirror) Modifier.graphicsLayer { scaleX = -1f } else Modifier)
        }
        Spacer(Modifier.height(3.dp))
        BasicText(label, style = textStyle(12, color = Color.White))
    }
}

/** A bar from -100 to +100 with its middle marked; drag or tap. */
@Composable
private fun EditSlider(label: String, value: Float, accent: Color, onChange0: (Float) -> Unit) {
    var width by remember { mutableFloatStateOf(1f) }
    val now by androidx.compose.runtime.rememberUpdatedState(value)
    // A tick as the value reaches or passes the middle (0)
    val onChange: (Float) -> Unit = { v ->
        if ((v == 0f && now != 0f) || (v * now < 0f)) com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Tick, com.winlauncher.app.core.HapticArea.Photos)
        onChange0(v)
    }
    val density = LocalDensity.current
    fun at(x: Float) = ((x / width) * 2f - 1f).coerceIn(-1f, 1f).let { if (kotlin.math.abs(it) < 0.04f) 0f else it }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            BasicText(label, style = textStyle(14, color = Color.White))
            Spacer(Modifier.weight(1f))
            val n = (value * 100).roundToInt()
            BasicText(if (n > 0) "+$n" else "$n", style = textStyle(14, color = if (n == 0) Color(0xFFA6A6A6) else accent))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(22.dp)
                .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onChange(0f) }, onTap = { o -> onChange(at(o.x)) }) }
                .pointerInput(Unit) { detectHorizontalDragGestures { c, _ -> c.consume(); onChange(at(c.position.x)) } },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.3f)))
            // The changed part, from the middle to the value
            val mid = with(density) { (width / 2f).toDp() }
            val span = with(density) { (kotlin.math.abs(value) * width / 2f).toDp() }
            Box(Modifier.offset(x = if (value >= 0f) mid else mid - span).width(span).height(3.dp).background(accent))
            Box(Modifier.offset(x = mid - 1.dp).width(2.dp).height(10.dp).background(Color.White.copy(alpha = 0.6f)))
            val knob = with(density) { ((value + 1f) / 2f * width).toDp() } - 7.dp
            Box(Modifier.offset(x = knob).size(14.dp).background(Color.White, CircleShape))
        }
    }
}

/** Outside the crop, darkened (while another tool is open, so the crop still shows). */
@Composable
private fun CropShade(crop: Rect) {
    if (crop == Rect(0f, 0f, 1f, 1f)) return
    DrawCanvas(Modifier.fillMaxSize()) { shadeOutside(crop, 0.75f) }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.shadeOutside(crop: Rect, alpha: Float) {
    val w = size.width
    val h = size.height
    val c = Color.Black.copy(alpha = alpha)
    drawRect(c, Offset.Zero, Size(w, crop.top * h))
    drawRect(c, Offset(0f, crop.bottom * h), Size(w, h - crop.bottom * h))
    drawRect(c, Offset(0f, crop.top * h), Size(crop.left * w, crop.height * h))
    drawRect(c, Offset(crop.right * w, crop.top * h), Size(w - crop.right * w, crop.height * h))
}

/** The crop frame: drag a corner to resize it (in [ratio]'s shape when one is chosen), or inside it to move it. */
@Composable
private fun CropFrame(crop: Rect, ratio: Float?, accent: Color, onChange: (Rect) -> Unit) {
    val density = LocalDensity.current
    val reach = with(density) { 32.dp.toPx() }
    val current by androidx.compose.runtime.rememberUpdatedState(crop)
    DrawCanvas(
        Modifier
            .fillMaxSize()
            .pointerInput(ratio) {
                var mode = -1
                var live = current
                detectDragGestures(
                    onDragStart = { o ->
                        val r = current
                        live = r
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val corners = listOf(Offset(r.left * w, r.top * h), Offset(r.right * w, r.top * h), Offset(r.left * w, r.bottom * h), Offset(r.right * w, r.bottom * h))
                        val near = corners.indexOfFirst { (it - o).getDistance() < reach }
                        mode = when {
                            near >= 0 -> near + 1
                            o.x in r.left * w..r.right * w && o.y in r.top * h..r.bottom * h -> 0
                            else -> -1
                        }
                    },
                    onDrag = { change, d ->
                        if (mode < 0) return@detectDragGestures
                        change.consume()
                        val before = live
                        live = dragCrop(live, mode, d.x / size.width, d.y / size.height, ratio)
                        fun centred(a: Float) = kotlin.math.abs(a - 0.5f) < 0.006f
                        if ((centred(live.center.x) && !centred(before.center.x)) || (centred(live.center.y) && !centred(before.center.y)))
                            com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Tick, com.winlauncher.app.core.HapticArea.Photos)
                        onChange(live)
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        shadeOutside(crop, 0.6f)
        val l = crop.left * w
        val t = crop.top * h
        val r = crop.right * w
        val b = crop.bottom * h
        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(1.5.dp.toPx()))
        // Thirds, to line things up
        for (k in 1..2) {
            val x = l + (r - l) * k / 3f
            val y = t + (b - t) * k / 3f
            drawLine(Color.White.copy(alpha = 0.35f), Offset(x, t), Offset(x, b), 1f)
            drawLine(Color.White.copy(alpha = 0.35f), Offset(l, y), Offset(r, y), 1f)
        }
        // Corner handles in the accent colour
        val arm = 18.dp.toPx()
        val thick = 4.dp.toPx()
        listOf(Triple(l, t, 1f to 1f), Triple(r, t, -1f to 1f), Triple(l, b, 1f to -1f), Triple(r, b, -1f to -1f)).forEach { (x, y, dir) ->
            drawLine(accent, Offset(x, y), Offset(x + arm * dir.first, y), thick)
            drawLine(accent, Offset(x, y), Offset(x, y + arm * dir.second), thick)
        }
    }
}

private const val MIN_CROP = 0.08f

/** The crop after a drag: [mode] 0 moves it, 1..4 drag the top-left, top-right, bottom-left, bottom-right corner. */
private fun dragCrop(r: Rect, mode: Int, dx: Float, dy: Float, ratio: Float?): Rect {
    if (mode == 0) {
        val mx = dx.coerceIn(-r.left, 1f - r.right)
        val my = dy.coerceIn(-r.top, 1f - r.bottom)
        return r.translate(mx, my)
    }
    // The corner opposite the one dragged stays put
    val right = mode == 2 || mode == 4
    val down = mode == 3 || mode == 4
    val ax = if (right) r.left else r.right
    val ay = if (down) r.top else r.bottom
    val maxW = if (right) 1f - ax else ax
    val maxH = if (down) 1f - ay else ay
    var w = (r.width + if (right) dx else -dx).coerceIn(MIN_CROP, maxW)
    var h = (r.height + if (down) dy else -dy).coerceIn(MIN_CROP, maxH)
    if (ratio != null) {
        h = w / ratio
        if (h > maxH) { h = maxH; w = h * ratio }
        if (h < MIN_CROP) { h = MIN_CROP; w = h * ratio }
    }
    val l = if (right) ax else ax - w
    val t = if (down) ay else ay - h
    return Rect(l, t, l + w, t + h)
}

/** The biggest crop of width / height [ratio] (in 0..1 units), in the middle. */
private fun biggest(ratio: Float): Rect {
    val (w, h) = if (ratio >= 1f) 1f to (1f / ratio) else ratio to 1f
    return Rect((1f - w) / 2f, (1f - h) / 2f, (1f + w) / 2f, (1f + h) / 2f)
}

private fun orient(src: Bitmap, turns: Int, flip: Boolean): Bitmap {
    if (turns == 0 && !flip) return src
    val m = Matrix()
    if (flip) m.postScale(-1f, 1f)
    if (turns != 0) m.postRotate(90f * turns)
    return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
}

private fun scaled(src: Bitmap, maxPx: Int): Bitmap {
    val s = maxPx.toFloat() / maxOf(src.width, src.height)
    if (s >= 1f) return src
    return Bitmap.createScaledBitmap(src, (src.width * s).toInt().coerceAtLeast(1), (src.height * s).toInt().coerceAtLeast(1), true)
}

/** The colour changes as one matrix: brightness, contrast, colour strength, then the look. */
private fun colourMatrix(e: Edit): android.graphics.ColorMatrix {
    val m = android.graphics.ColorMatrix()
    m.setSaturation((1f + e.saturation).coerceAtLeast(0f))
    val c = 1f + e.contrast * 0.6f
    val shift = 128f * (1f - c) + e.brightness * 90f
    m.postConcat(android.graphics.ColorMatrix(floatArrayOf(
        c, 0f, 0f, 0f, shift,
        0f, c, 0f, 0f, shift,
        0f, 0f, c, 0f, shift,
        0f, 0f, 0f, 1f, 0f
    )))
    val look = when (e.look) {
        Look.None -> null
        Look.Mono -> android.graphics.ColorMatrix().apply { setSaturation(0f) }
        Look.Sepia -> android.graphics.ColorMatrix(floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        ))
        Look.Warm -> android.graphics.ColorMatrix().apply { setScale(1.08f, 1.0f, 0.88f, 1f) }
        Look.Cool -> android.graphics.ColorMatrix().apply { setScale(0.9f, 1.0f, 1.1f, 1f) }
        Look.Vivid -> android.graphics.ColorMatrix().apply {
            setSaturation(1.45f)
            postConcat(android.graphics.ColorMatrix(floatArrayOf(
                1.1f, 0f, 0f, 0f, -12f,
                0f, 1.1f, 0f, 0f, -12f,
                0f, 0f, 1.1f, 0f, -12f,
                0f, 0f, 0f, 1f, 0f
            )))
        }
    }
    look?.let { m.postConcat(it) }
    return m
}

/** Applies [e] to the full photo and adds it as a new photo in Pictures/Edited. The original is kept. */
private fun saveCopy(context: Context, lib: MediaLibrary, item: MediaItem, e: Edit): Boolean = runCatching {
    val full = lib.full(item, 4096) ?: return false
    val turned = orient(full, e.turns, e.flip)
    val x = (e.crop.left * turned.width).roundToInt().coerceIn(0, turned.width - 1)
    val y = (e.crop.top * turned.height).roundToInt().coerceIn(0, turned.height - 1)
    val w = (e.crop.width * turned.width).roundToInt().coerceIn(1, turned.width - x)
    val h = (e.crop.height * turned.height).roundToInt().coerceIn(1, turned.height - y)
    val cut = if (x == 0 && y == 0 && w == turned.width && h == turned.height) turned else Bitmap.createBitmap(turned, x, y, w, h)
    val out = if (!e.colourChanged) cut else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { o ->
        Canvas(o).drawBitmap(cut, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(colourMatrix(e)) })
    }
    val now = System.currentTimeMillis()
    val name = "IMG_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now)) + "_edit.jpg"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.DATE_TAKEN, now)
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Edited")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    val written = resolver.openOutputStream(uri)?.use { out.compress(Bitmap.CompressFormat.JPEG, 95, it) } ?: false
    if (!written) { resolver.delete(uri, null, null); return false }
    if (Build.VERSION.SDK_INT >= 29) {
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    }
    true
}.getOrDefault(false)

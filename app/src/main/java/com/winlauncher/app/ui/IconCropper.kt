package com.winlauncher.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.winlauncher.app.core.IconPictures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.winlauncher.app.core.tr

private const val MAX_ZOOM = 6f

/**
 * Cuts a gallery picture to the square of a tile: the square stays put, the picture moves and zooms under it.
 * It starts filling the square; zoomed out, a picture that is not square fits whole, with the tile's colour
 * beside it. [onSaved] gets what to keep as the tile's icon.
 */
@Composable
internal fun IconCropper(uri: Uri, tileColor: Color, rounded: Boolean, onSaved: (String) -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val picture by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { IconPictures.decode(context, uri) }
        failed = value == null
    }
    // Zoom 1 = the picture's short side fills the square; the offset is from the square's middle, in square widths
    var zoom by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }

    Column(
        Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.offset(x = (-8).dp).size(44.dp).plainClick(tr("Close"), onClose), contentAlignment = Alignment.Center) {
                Glyph(Glyphs.back, p.fg, 24.dp)
            }
            BasicText(tr("move and zoom"), style = textStyle(28, FontWeight.Light, p.fg))
        }
        val bmp = picture
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                failed -> Hint(tr("This picture could not be opened. Go back and pick another one."))
                bmp == null -> MetroLoading(tr("Opening the picture..."))
                else -> {
                    val image = remember(bmp) { bmp.asImageBitmap() }
                    val short = min(bmp.width, bmp.height).toFloat()
                    val minZoom = short / max(bmp.width, bmp.height)
                    /** The picture's edges stay outside the square (or the picture stays inside it, when smaller). */
                    fun keepIn(o: Offset, z: Float): Offset {
                        val x = kotlin.math.abs(bmp.width / short * z - 1f) / 2f
                        val y = kotlin.math.abs(bmp.height / short * z - 1f) / 2f
                        return Offset(o.x.coerceIn(-x, x), o.y.coerceIn(-y, y))
                    }
                    Canvas(
                        Modifier
                            .size(min(maxWidth, maxHeight))
                            .clip(shapeOf(rounded))
                            .clipToBounds()
                            .background(tileColor)
                            .border(2.dp, p.outline, shapeOf(rounded))
                            .pointerInput(bmp) {
                                detectTransformGestures { centroid, pan, change, _ ->
                                    val w = size.width.toFloat()
                                    val z = (zoom * change).coerceIn(minZoom, MAX_ZOOM)
                                    // The point between the fingers stays between them
                                    val c = Offset(centroid.x / w - 0.5f, centroid.y / w - 0.5f)
                                    off = keepIn((off - c) * (z / zoom) + c + pan / w, z)
                                    zoom = z
                                }
                            }
                    ) {
                        val k = size.width / short * zoom
                        val w = bmp.width * k
                        val h = bmp.height * k
                        drawImage(
                            image,
                            dstOffset = IntOffset(
                                (size.width / 2f + off.x * size.width - w / 2f).roundToInt(),
                                (size.height / 2f + off.y * size.width - h / 2f).roundToInt()
                            ),
                            dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                            filterQuality = FilterQuality.Medium
                        )
                    }
                }
            }
        }
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Hint(tr("Drag to move the picture, pinch to zoom. What is in the square becomes the tile. A copy is kept in Win Launcher; your photo is not changed."))
            if (bmp != null) MetroButton(if (saving) tr("saving...") else tr("use this picture"), rounded) {
                if (saving) return@MetroButton
                saving = true
                scope.launch {
                    val side = min(bmp.width, bmp.height) / zoom
                    val short = min(bmp.width, bmp.height).toFloat()
                    val left = bmp.width / 2f - off.x * short / zoom - side / 2f
                    val top = bmp.height / 2f - off.y * short / zoom - side / 2f
                    val spec = withContext(Dispatchers.IO) { IconPictures.save(context, bmp, left, top, side) }
                    saving = false
                    if (spec != null) onSaved(spec) else failed = true
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

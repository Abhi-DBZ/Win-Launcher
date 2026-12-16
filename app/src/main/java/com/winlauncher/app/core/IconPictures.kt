package com.winlauncher.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Pictures from the gallery used as an app's (or built-in tile's) icon. Each is cut to a square and kept in the
 * launcher's own storage, so it stays when the photo is moved or deleted. A tile names its picture as
 * "file:<name>" in AppCustom.icon, beside the "pack:..." of icon packs.
 */
object IconPictures {
    const val PREFIX = "file:"
    /** Side of a saved picture: sharp on the largest tile, small enough to keep many. */
    private const val SIDE = 720

    fun isPicture(spec: String?): Boolean = spec?.startsWith(PREFIX) == true

    private fun dir(context: Context) = File(context.filesDir, "icon_pictures")

    private fun file(context: Context, spec: String): File? {
        val name = spec.removePrefix(PREFIX)
        // Only plain names: a restored backup must not point anywhere else
        if (!isPicture(spec) || name.isBlank() || name != File(name).name) return null
        return File(dir(context), name).takeIf { it.isFile }
    }

    /** The saved picture, read at no more than it takes to fill [sizePx]. */
    fun bitmap(context: Context, spec: String, sizePx: Int): Bitmap? {
        val f = file(context, spec) ?: return null
        var sample = 1
        while (SIDE / (sample * 2) >= sizePx) sample *= 2
        return runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) }.getOrNull()
    }

    /** The picked photo, the right way up, at most [maxPx] on its long side. */
    fun decode(context: Context, uri: Uri, maxPx: Int = 2048): Bitmap? = runCatching {
        val cr = context.contentResolver
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { decoder, info, _ ->
                val scale = min(1f, maxPx / max(info.size.width, info.size.height).toFloat())
                decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        }
    }.getOrNull()

    /**
     * Saves the square of [src] that starts at ([left], [top]) and is [side] wide, in the picture's own pixels
     * (parts outside the picture stay see-through). Returns what to keep as the tile's icon, or null.
     */
    fun save(context: Context, src: Bitmap, left: Float, top: Float, side: Float): String? = runCatching {
        val out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val s = SIDE / side
        Canvas(out).drawBitmap(
            src, null,
            RectF(-left * s, -top * s, (src.width - left) * s, (src.height - top) * s),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        )
        dir(context).mkdirs()
        val inside = left > -0.5f && top > -0.5f && left + side < src.width + 0.5f && top + side < src.height + 0.5f
        val photo = !src.hasAlpha() && inside
        val name = "icon_${System.currentTimeMillis()}." + if (photo) "jpg" else "png"
        File(dir(context), name).outputStream().use {
            if (!out.compress(if (photo) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 92, it)) return@runCatching null
        }
        PREFIX + name
    }.getOrNull()

    fun exists(context: Context, spec: String): Boolean = file(context, spec) != null

    /** Deletes saved pictures no tile uses any more ([used]: the specs still in use). */
    fun clean(context: Context, used: Set<String>) {
        runCatching { dir(context).listFiles()?.filter { PREFIX + it.name !in used }?.forEach { it.delete() } }
    }
}

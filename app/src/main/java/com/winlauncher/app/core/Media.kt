package com.winlauncher.app.core

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers

/** One photo or video on the phone. [takenMs]: when it was taken (or added, if the phone does not know). */
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val video: Boolean,
    val mime: String,
    val takenMs: Long,
    val album: String,
    val albumId: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long
)

/** A folder of photos (Camera, Screenshots, WhatsApp Images...), newest first. */
data class MediaAlbum(val id: Long, val name: String, val items: List<MediaItem>)

/**
 * The phone's photos and videos for the launcher's own photos hub: read from Android's media library,
 * never copied or sent anywhere. Favourites are kept by Win Launcher (a list of ids).
 */
class MediaLibrary(private val context: Context) {
    private val prefs = context.getSharedPreferences("photos", Context.MODE_PRIVATE)

    /** The permissions to ask for: photos and videos on Android 13+, storage before. */
    fun permissions(): List<String> =
        if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun granted(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** All photos and videos can be read. */
    fun canReadAll(): Boolean = permissions().all { granted(it) }

    /** Android 14+: only the photos the user picked can be read. */
    fun partial(): Boolean = Build.VERSION.SDK_INT >= 34 && !canReadAll() &&
        granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    fun canRead(): Boolean = canReadAll() || partial()

    /** Every photo and video, newest first. Slow on big libraries: call off the main thread. */
    fun all(limit: Int = 30_000): List<MediaItem> {
        if (!canRead()) return emptyList()
        val files = MediaStore.Files.getContentUri("external")
        val cols = buildList {
            add(MediaStore.Files.FileColumns._ID)
            add(MediaStore.Files.FileColumns.MEDIA_TYPE)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.BUCKET_ID)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            if (Build.VERSION.SDK_INT >= 29) add(MediaStore.MediaColumns.DURATION)
        }.toTypedArray()
        val where = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        val order = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        val out = ArrayList<MediaItem>()
        runCatching {
            context.contentResolver.query(files, cols, where, null, order)?.use { c ->
                val iId = c.getColumnIndexOrThrow(cols[0])
                val iType = c.getColumnIndexOrThrow(cols[1])
                val iMime = c.getColumnIndexOrThrow(cols[2])
                val iTaken = c.getColumnIndexOrThrow(cols[3])
                val iAdded = c.getColumnIndexOrThrow(cols[4])
                val iBucket = c.getColumnIndexOrThrow(cols[5])
                val iBucketId = c.getColumnIndexOrThrow(cols[6])
                val iW = c.getColumnIndexOrThrow(cols[7])
                val iH = c.getColumnIndexOrThrow(cols[8])
                val iDur = if (Build.VERSION.SDK_INT >= 29) c.getColumnIndexOrThrow(cols[9]) else -1
                while (c.moveToNext() && out.size < limit) {
                    val id = c.getLong(iId)
                    val video = c.getInt(iType) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    val taken = c.getLong(iTaken).takeIf { it > 0 } ?: (c.getLong(iAdded) * 1000L)
                    out += MediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(base, id),
                        video = video,
                        mime = c.getString(iMime) ?: if (video) "video/*" else "image/*",
                        takenMs = taken,
                        album = c.getString(iBucket) ?: "Other",
                        albumId = c.getLong(iBucketId),
                        width = c.getInt(iW),
                        height = c.getInt(iH),
                        durationMs = if (iDur >= 0) c.getLong(iDur) else 0L
                    )
                }
            }
        }
        // Sorted by when they were taken (a photo copied later still sits on its own day)
        out.sortByDescending { it.takenMs }
        return out
    }

    /** Folders, the biggest first, Camera always at the top. */
    fun albums(items: List<MediaItem>): List<MediaAlbum> =
        items.groupBy { it.albumId }
            .map { (id, list) -> MediaAlbum(id, list.first().album, list) }
            .sortedWith(compareByDescending<MediaAlbum> { it.name.equals("Camera", true) }.thenByDescending { it.items.size })

    fun favourites(): Set<Long> =
        prefs.getStringSet("favourites", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    fun setFavourite(id: Long, on: Boolean): Set<Long> {
        val now = favourites().let { if (on) it + id else it - id }
        prefs.edit().putStringSet("favourites", now.map { it.toString() }.toSet()).apply()
        return now
    }

    /** A small square picture for the grids (Android keeps these ready, so it is quick). */
    fun thumbnail(item: MediaItem, px: Int): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 29) {
            context.contentResolver.loadThumbnail(item.uri, Size(px, px), null)
        } else if (item.video) {
            @Suppress("DEPRECATION")
            MediaStore.Video.Thumbnails.getThumbnail(context.contentResolver, item.id, MediaStore.Video.Thumbnails.MINI_KIND, null)
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Thumbnails.getThumbnail(context.contentResolver, item.id, MediaStore.Images.Thumbnails.MINI_KIND, null)
        }
    }.getOrNull()

    /** The whole picture, scaled down to about [maxPx] on its long side, the right way up. */
    fun full(item: MediaItem, maxPx: Int): Bitmap? = runCatching {
        if (item.video) return@runCatching thumbnail(item, maxPx)
        if (Build.VERSION.SDK_INT >= 28) {
            val src = ImageDecoder.createSource(context.contentResolver, item.uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                val long = maxOf(info.size.width, info.size.height)
                if (long > maxPx) decoder.setTargetSampleSize(Integer.highestOneBit((long / maxPx).coerceAtLeast(1)))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(item.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val long = maxOf(bounds.outWidth, bounds.outHeight)
            val opts = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((long / maxPx).coerceAtLeast(1)) }
            val bmp = context.contentResolver.openInputStream(item.uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@runCatching null
            val turn = context.contentResolver.openInputStream(item.uri)?.use { s ->
                when (android.media.ExifInterface(s).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
            if (turn == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(turn) }, true)
        }
    }.getOrNull()

    companion object {
        /** Grid pictures already made, so scrolling back does not load them again (about 1/8 of the app's memory). */
        val thumbs = object : LruCache<Long, ImageBitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
            override fun sizeOf(key: Long, value: ImageBitmap) = value.width * value.height * 4 / 1024
        }

        /** Thumbnails load a few at a time, so a fast scroll does not flood the phone. */
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        val loader = Dispatchers.IO.limitedParallelism(4)

        fun toImage(b: Bitmap): ImageBitmap = b.asImageBitmap()
    }
}

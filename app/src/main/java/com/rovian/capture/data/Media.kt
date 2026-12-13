package com.rovian.capture.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One photo or video in the phone's library. */
data class Photo(
    val id: Long,
    val uri: Uri,
    /** When it was taken (ms), or when it was added if the camera didn't say. */
    val taken: Long,
    val width: Int,
    val height: Int,
    val video: Boolean,
    val durationMs: Long,
    val favorite: Boolean,
    val bucketId: Long,
    val bucket: String,
    val name: String,
) {
    val aspect: Float get() = if (width > 0 && height > 0) width.toFloat() / height else 0.75f
    val screenshot: Boolean get() = bucket.contains("screenshot", ignoreCase = true) || name.startsWith("Screenshot", ignoreCase = true)
}

/** A folder of photos, as the phone groups them (Camera, Screenshots, WhatsApp Images…). */
data class Album(
    val id: Long,
    val name: String,
    val items: List<Photo>,
) {
    val count get() = items.size
    val cover get() = items.first()
    val latest get() = items.first().taken
    val videos get() = items.count { it.video }
}

/** Reads the library through MediaStore. Nothing leaves the phone unless you back up to Vale. */
class MediaLibrary(private val context: Context) {

    suspend fun load(): List<Photo> = withContext(Dispatchers.IO) {
        val uri = MediaStore.Files.getContentUri("external")
        val fav = Build.VERSION.SDK_INT >= 30
        val cols = buildList {
            add(MediaStore.Files.FileColumns._ID)
            add(MediaStore.Files.FileColumns.MEDIA_TYPE)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.DURATION)
            add(MediaStore.MediaColumns.BUCKET_ID)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            if (fav) add(MediaStore.MediaColumns.IS_FAVORITE)
        }.toTypedArray()
        val sel = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        val out = ArrayList<Photo>()
        context.contentResolver.query(uri, cols, sel, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
            val iId = c.getColumnIndexOrThrow(cols[0]); val iType = c.getColumnIndexOrThrow(cols[1])
            val iTaken = c.getColumnIndexOrThrow(cols[2]); val iAdded = c.getColumnIndexOrThrow(cols[3])
            val iW = c.getColumnIndexOrThrow(cols[4]); val iH = c.getColumnIndexOrThrow(cols[5]); val iDur = c.getColumnIndexOrThrow(cols[6])
            val iB = c.getColumnIndexOrThrow(cols[7]); val iBn = c.getColumnIndexOrThrow(cols[8]); val iName = c.getColumnIndexOrThrow(cols[9])
            val iFav = if (fav) c.getColumnIndexOrThrow(cols[10]) else -1
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val video = c.getInt(iType) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val taken = c.getLong(iTaken).takeIf { it > 0 } ?: (c.getLong(iAdded) * 1000)
                out += Photo(
                    id = id, uri = ContentUris.withAppendedId(base, id), taken = taken,
                    width = c.getInt(iW), height = c.getInt(iH), video = video, durationMs = c.getLong(iDur),
                    favorite = iFav >= 0 && c.getInt(iFav) == 1,
                    bucketId = c.getLong(iB), bucket = c.getString(iBn) ?: "Other", name = c.getString(iName) ?: "",
                )
            }
        }
        out.sortedByDescending { it.taken }
    }

    companion object {
        fun albums(all: List<Photo>): List<Album> =
            all.groupBy { it.bucketId }.map { (id, items) -> Album(id, items.first().bucket, items.sortedByDescending { it.taken }) }
                .sortedWith(compareByDescending<Album> { it.name.equals("Camera", true) }.thenByDescending { it.latest })
    }
}

// ------------------------------------------------------------------------------------------------ pictures

/** Where screens get pictures from: the phone's library in the app, drawn pictures in the film. */
fun interface PictureSource {
    suspend fun load(photo: Photo, px: Int): ImageBitmap?
}

val LocalPictures = staticCompositionLocalOf { PictureSource { _, _ -> null } }

/** A photo at about [px] pixels on its long side, loaded off the main thread and remembered. */
@Composable
fun rememberPicture(photo: Photo?, px: Int, source: PictureSource = LocalPictures.current): ImageBitmap? {
    val img by produceState<ImageBitmap?>(null, photo?.id, px) { value = photo?.let { source.load(it, px) } }
    return img
}

/** The app's source: thumbnails from MediaStore, bigger pictures decoded to size; a small memory cache. */
class LibraryPictures(private val context: Context) : PictureSource {
    private val cache = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    override suspend fun load(photo: Photo, px: Int): ImageBitmap? {
        val bucket = if (px <= 320) 320 else if (px <= 720) 720 else 1600
        val key = "${photo.id}:$bucket"
        cache.get(key)?.let { return it }
        // A photo kept in Vale (backed up from another device): fetched from your storage, not MediaStore.
        com.rovian.capture.account.CaptureCloud.fileIdOf(photo)?.let { id ->
            return com.rovian.capture.account.CaptureCloud.get(context).picture(id, bucket)?.asImageBitmap()?.also { cache.put(key, it) }
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bmp: Bitmap = if (bucket <= 720 || photo.video) context.contentResolver.loadThumbnail(photo.uri, Size(bucket, bucket), null)
                else decode(photo.uri, bucket)
                bmp.asImageBitmap()
            }.getOrNull()?.also { cache.put(key, it) }
        }
    }

    fun decode(uri: Uri, maxSide: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            val s = info.size
            val k = maxSide.toFloat() / maxOf(s.width, s.height)
            if (k < 1f) d.setTargetSize((s.width * k).toInt().coerceAtLeast(1), (s.height * k).toInt().coerceAtLeast(1))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.isMutableRequired = true
        }
}

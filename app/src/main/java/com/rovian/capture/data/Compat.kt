package com.rovian.capture.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.MediaScannerConnection
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Android 8 and 9 (API 26–28) lack some of the media calls Capture uses on Android 10+: ImageDecoder (28),
 * ContentResolver.loadThumbnail, RELATIVE_PATH and IS_PENDING (29). These helpers use the newer call where it
 * exists and an older one that gives the same result where it doesn't.
 */
object Compat {

    /** A picture from [uri], at most [maxSide] on its long side, upright (EXIF rotation applied). */
    fun decode(cr: ContentResolver, uri: Uri, maxSide: Int, mutable: Boolean = false): Bitmap =
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { d, info, _ ->
                val k = maxSide.toFloat() / maxOf(info.size.width, info.size.height)
                if (k < 1f) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                d.isMutableRequired = mutable
            }
        } else legacy({ cr.openInputStream(uri) ?: error("can't open $uri") }, maxSide, mutable)

    /** The same for a file on this phone. */
    fun decode(file: File, maxSide: Int, mutable: Boolean = false): Bitmap =
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { d, info, _ ->
                val k = maxSide.toFloat() / maxOf(info.size.width, info.size.height)
                if (k < 1f) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                d.isMutableRequired = mutable
            }
        } else legacy({ file.inputStream() }, maxSide, mutable)

    /** A small preview of a photo or video, about [px] square. */
    fun thumbnail(cr: ContentResolver, uri: Uri, id: Long, video: Boolean, px: Int): Bitmap =
        if (Build.VERSION.SDK_INT >= 29) cr.loadThumbnail(uri, Size(px, px), null)
        else if (video) {
            @Suppress("DEPRECATION")
            MediaStore.Video.Thumbnails.getThumbnail(cr, id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                ?.let { ThumbnailUtils.extractThumbnail(it, px, px * it.height / maxOf(1, it.width)) }
                ?: error("no video thumbnail")
        } else decode(cr, uri, px)

    /**
     * Saves a new picture or video into the phone's gallery under [folder] ("Pictures/Capture"). [write] fills it.
     * Android 10+: MediaStore with a relative path. Android 8–9: a file in the public folder, then a media scan.
     */
    fun saveToGallery(ctx: Context, name: String, mime: String, folder: String, write: (OutputStream) -> Unit): Uri? {
        val video = mime.startsWith("video/")
        val into = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(into, values) ?: return null
            return try {
                ctx.contentResolver.openOutputStream(uri)?.use(write) ?: error("can't write")
                ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                uri
            } catch (e: Exception) { ctx.contentResolver.delete(uri, null, null); null }
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStorageDirectory(), folder).apply { mkdirs() }
        var file = File(dir, name)
        var n = 1
        while (file.exists()) file = File(dir, name.substringBeforeLast('.') + " ($n)." + name.substringAfterLast('.', "jpg")).also { n++ }
        return try {
            file.outputStream().use(write)
            MediaScannerConnection.scanFile(ctx, arrayOf(file.absolutePath), arrayOf(mime), null)
            Uri.fromFile(file)
        } catch (e: Exception) { file.delete(); null }
    }

    private fun legacy(open: () -> InputStream, maxSide: Int, mutable: Boolean): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inMutable = mutable; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        var bmp = open().use { BitmapFactory.decodeStream(it, null, opts) } ?: error("can't decode")
        val k = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
        if (k < 1f) bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
        val turn = runCatching {
            open().use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
                }
            }
        }.getOrDefault(0f)
        if (turn != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(turn) }, true)
        return if (mutable && !bmp.isMutable) bmp.copy(Bitmap.Config.ARGB_8888, true) else bmp
    }
}

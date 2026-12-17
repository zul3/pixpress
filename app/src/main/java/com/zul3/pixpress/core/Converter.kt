package com.zul3.pixpress.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaScannerConnection
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.zul3.pixpress.data.Settings
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

sealed class ConvertResult {
    /** Converted, verified, and the original was deleted. */
    data class Done(val output: File, val savedBytes: Long, val category: String?) : ConvertResult()
    /** Left as it is on purpose (for example WebP would be bigger). */
    data class Kept(val reason: String) : ConvertResult()
    data class Failed(val reason: String) : ConvertResult()
}

/**
 * Turns one photo into WebP. The original is deleted only after the new file is written,
 * read back, and checked to be a valid image of the right size.
 */
class Converter(
    private val ctx: Context,
    private val settings: Settings,
    private val categorizer: Categorizer?,
) {
    private val skip = SkipList(ctx)

    fun convert(src: File): ConvertResult {
        val originalSize = src.length()
        val originalTime = src.lastModified()

        // 1. Size without loading the pixels
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            skip.add(src)
            return ConvertResult.Failed("Can't read this image")
        }

        // 2. Rotation and date from the photo's EXIF
        val exif = runCatching { ExifInterface(src.absolutePath) }.getOrNull()
        val rotation = exif?.rotationDegrees ?: 0
        val flipped = exif?.isFlipped ?: false
        val taken = takenAt(exif) ?: originalTime

        // 3. Decode, scaled down if a max size is set or the photo is huge
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, settings.maxEdge)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp: Bitmap = try {
            BitmapFactory.decodeFile(src.absolutePath, opts)
        } catch (e: OutOfMemoryError) {
            null
        } ?: return ConvertResult.Failed("Not enough memory to open this photo")

        try {
            if (settings.maxEdge > 0) {
                val long = maxOf(bmp.width, bmp.height)
                if (long > settings.maxEdge) {
                    val f = settings.maxEdge.toFloat() / long
                    val scaled = Bitmap.createScaledBitmap(
                        bmp, (bmp.width * f).toInt().coerceAtLeast(1), (bmp.height * f).toInt().coerceAtLeast(1), true,
                    )
                    if (scaled !== bmp) { bmp.recycle(); bmp = scaled }
                }
            }
            if (rotation != 0 || flipped) {
                val m = Matrix()
                if (flipped) m.postScale(-1f, 1f)
                if (rotation != 0) m.postRotate(rotation.toFloat())
                val turned = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                if (turned !== bmp) { bmp.recycle(); bmp = turned }
            }
            val expectW = bmp.width
            val expectH = bmp.height

            // 4. Category (only with an AI key and sorting on). Done before we let go of the pixels.
            val category = if (settings.sortByCategory && categorizer != null) categorizer.categorize(bmp) else null

            // 5. Write to a hidden temp file next to the original
            val tmp = File(src.parentFile, ".pixpress-${System.nanoTime()}.webp")
            try {
                FileOutputStream(tmp).use { out ->
                    @Suppress("DEPRECATION")
                    val fmt = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                    if (!bmp.compress(fmt, settings.quality, out)) {
                        throw IllegalStateException("WebP encoder failed")
                    }
                    out.flush()
                    out.fd.sync()
                }
            } catch (e: Exception) {
                tmp.delete()
                return ConvertResult.Failed("Couldn't write WebP: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                bmp.recycle()
            }

            // 6. Verify the WebP before touching the original
            val check = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tmp.absolutePath, check)
            if (tmp.length() <= 0 || check.outWidth != expectW || check.outHeight != expectH) {
                tmp.delete()
                return ConvertResult.Failed("WebP check failed, original kept")
            }

            // 7. Not smaller? Keep the original and remember not to try again
            if (tmp.length() >= originalSize) {
                tmp.delete()
                skip.add(src)
                return ConvertResult.Kept("Already small, WebP would not save space")
            }

            copyExif(exif, tmp)

            // 8. Move into place (same folder, or the organised folder)
            val destDir = Organizer.targetDir(src, settings, taken, category)
            if (!destDir.exists() && !destDir.mkdirs()) {
                tmp.delete()
                return ConvertResult.Failed("Couldn't create folder ${destDir.name}")
            }
            val dest = uniqueFile(destDir, src.nameWithoutExtension, "webp")
            val written = tmp.length()
            if (!tmp.renameTo(dest)) {
                runCatching { tmp.copyTo(dest, overwrite = false) }
                tmp.delete()
            }
            if (!dest.exists() || dest.length() != written) {
                dest.delete()
                return ConvertResult.Failed("Couldn't save WebP, original kept")
            }
            dest.setLastModified(originalTime)

            // 9. Only now delete the original
            if (!src.delete()) {
                skip.add(src)
                scan(listOf(dest))
                return ConvertResult.Failed("WebP saved but the original couldn't be deleted")
            }
            scan(listOf(dest, src))
            return ConvertResult.Done(dest, originalSize - written, category)
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    private fun scan(files: List<File>) {
        runCatching {
            MediaScannerConnection.scanFile(ctx, files.map { it.absolutePath }.toTypedArray(), null, null)
        }
    }

    companion object {
        /** Keeps memory safe: no more than about 48 megapixels are decoded at once. */
        private const val MAX_PIXELS = 48_000_000L

        fun sampleSize(w: Int, h: Int, maxEdge: Int): Int {
            var s = 1
            val long = maxOf(w, h)
            if (maxEdge > 0) while (long / (s * 2) >= maxEdge) s *= 2
            while ((w.toLong() / s) * (h.toLong() / s) > MAX_PIXELS) s *= 2
            return s
        }

        fun uniqueFile(dir: File, base: String, ext: String): File {
            var f = File(dir, "$base.$ext")
            var i = 1
            while (f.exists()) f = File(dir, "${base}_${i++}.$ext")
            return f
        }

        private val EXIF_DATE = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)

        fun takenAt(exif: ExifInterface?): Long? {
            val raw = exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif?.getAttribute(ExifInterface.TAG_DATETIME) ?: return null
            return runCatching { synchronized(EXIF_DATE) { EXIF_DATE.parse(raw)?.time } }.getOrNull()
        }

        private val KEEP_TAGS = listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
            ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
        )

        /** Keeps the date, camera and location in the WebP. Pixels are already upright. */
        fun copyExif(from: ExifInterface?, to: File) {
            if (from == null) return
            runCatching {
                val out = ExifInterface(to.absolutePath)
                var any = false
                for (t in KEEP_TAGS) from.getAttribute(t)?.let { out.setAttribute(t, it); any = true }
                if (any) {
                    out.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                    out.saveAttributes()
                }
            }
        }
    }
}

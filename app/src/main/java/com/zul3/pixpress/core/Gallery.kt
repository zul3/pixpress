package com.zul3.pixpress.core

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Environment
import androidx.exifinterface.media.ExifInterface
import androidx.core.content.FileProvider
import java.io.File

/** One folder that holds pictures. */
data class Collection(
    val dir: File,
    val name: String,
    /** Where it sits, like "Pictures › PixPress › 2026". */
    val path: String,
    val images: List<File>,
    val totalBytes: Long,
    val byPixPress: Boolean,
    /** Photos here that PixPress can still turn into WebP. */
    val toConvert: Int,
    /** True for the top Pictures or DCIM folder itself, which is never removed. */
    val isRoot: Boolean,
) {
    val cover get() = images.firstOrNull()
    val newest get() = images.firstOrNull()?.lastModified() ?: 0L
}

/** Facts about one photo for the Info sheet. */
data class PhotoInfo(
    val name: String,
    val folder: String,
    val bytes: Long,
    val width: Int,
    val height: Int,
    val type: String,
    val taken: Long?,
    val modified: Long,
    val camera: String?,
)

/** Finds every folder with pictures under Pictures and DCIM, and handles share, delete and info. */
object Gallery {
    private val IMAGE_EXT = setOf("webp", "jpg", "jpeg", "png", "heic", "heif", "gif", "bmp")

    fun load(): List<Collection> {
        val roots = buildList {
            add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES))
            add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM))
        }.filter { it.isDirectory }
        val pixRoot = Organizer.root().absolutePath
        val out = mutableListOf<Collection>()
        for (root in roots) {
            root.walkTopDown()
                .onEnter { !it.name.startsWith(".") }
                .filter { it.isDirectory }
                .forEach { dir ->
                    val imgs = dir.listFiles { f ->
                        f.isFile && !f.name.startsWith(".") && f.extension.lowercase() in IMAGE_EXT && f.length() > 0
                    }?.sortedByDescending { it.lastModified() }.orEmpty()
                    if (imgs.isEmpty()) return@forEach
                    val rel = dir.relativeTo(root.parentFile ?: root).path.split(File.separatorChar)
                    out += Collection(
                        dir = dir,
                        name = dir.name,
                        path = rel.dropLast(1).joinToString(" › "),
                        images = imgs,
                        totalBytes = imgs.sumOf { it.length() },
                        byPixPress = dir.absolutePath.startsWith(pixRoot),
                        toConvert = imgs.count { Scanner.canConvert(it) },
                        isRoot = dir == root,
                    )
                }
        }
        return out
    }

    /** Opens Android's share sheet for the given pictures. */
    fun share(ctx: Context, files: List<File>) {
        if (files.isEmpty()) return
        val auth = "${ctx.packageName}.files"
        val uris = files.map { FileProvider.getUriForFile(ctx, auth, it) }
        val type = files.map { mime(it) }.distinct().singleOrNull() ?: "image/*"
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }.apply {
            this.type = type
            clipData = ClipData.newRawUri(null, uris[0]).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val title = if (files.size == 1) "Share photo" else "Share ${files.size} photos"
        ctx.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Where a photo goes back to if Recently deleted lost its old place. */
    fun restoreDir(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Restored")

    /** Other files in the folder that the Gallery doesn't show, like videos. Delete leaves them. */
    fun otherFiles(dir: File): Int =
        dir.listFiles { f -> f.isFile && !f.name.startsWith(".") && f.extension.lowercase() !in IMAGE_EXT }?.size ?: 0

    /** Moves photos to Recently deleted. Returns how many were moved. */
    fun delete(ctx: Context, files: List<File>): Int = Bin.moveIn(ctx, files)

    /**
     * Moves a folder's photos to Recently deleted, then removes the folder if nothing is left in it.
     * The top Pictures and DCIM folders themselves are never removed.
     */
    fun deleteFolder(ctx: Context, c: Collection): Int {
        val n = Bin.moveIn(ctx, c.images)
        if (!c.isRoot) {
            // Hidden leftovers such as .nomedia or thumbnails go too, but only if nothing else is there.
            val left = c.dir.listFiles().orEmpty()
            if (left.all { it.isFile && it.name.startsWith(".") }) {
                left.forEach { it.delete() }
                c.dir.delete()
            }
        }
        return n
    }

    fun info(f: File): PhotoInfo {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(f.absolutePath, b) }
        val exif = runCatching { ExifInterface(f.absolutePath) }.getOrNull()
        val rotated = (exif?.rotationDegrees ?: 0) % 180 != 0
        val make = exif?.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
        val model = exif?.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
        val camera = when {
            model.isEmpty() -> make.ifEmpty { null }
            make.isEmpty() || model.startsWith(make, ignoreCase = true) -> model
            else -> "$make $model"
        }
        return PhotoInfo(
            name = f.name,
            folder = f.parentFile?.absolutePath?.removePrefix(Environment.getExternalStorageDirectory().absolutePath)?.trimStart('/') ?: "",
            bytes = f.length(),
            width = if (rotated) b.outHeight else b.outWidth,
            height = if (rotated) b.outWidth else b.outHeight,
            type = f.extension.uppercase(),
            taken = Converter.takenAt(exif),
            modified = f.lastModified(),
            camera = camera,
        )
    }

    private fun uri(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)

    /** Opens the photo in another app the user picks. */
    fun openWith(ctx: Context, f: File) {
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri(ctx, f), mime(f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { ctx.startActivity(Intent.createChooser(i, "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Use as wallpaper, contact photo and so on. */
    fun setAs(ctx: Context, f: File) {
        val i = Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(uri(ctx, f), mime(f))
            .putExtra("mimeType", mime(f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { ctx.startActivity(Intent.createChooser(i, "Set as").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun mime(f: File) = when (f.extension.lowercase()) {
        "webp" -> "image/webp"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "heic", "heif" -> "image/heic"
        "gif" -> "image/gif"
        else -> "image/*"
    }
}

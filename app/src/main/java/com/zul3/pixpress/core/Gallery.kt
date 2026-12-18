package com.zul3.pixpress.core

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Environment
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
) {
    val cover get() = images.firstOrNull()
    val newest get() = images.firstOrNull()?.lastModified() ?: 0L
}

/** Finds every folder with pictures under the folders PixPress works on. Read only: it moves nothing. */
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

    private fun mime(f: File) = when (f.extension.lowercase()) {
        "webp" -> "image/webp"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "heic", "heif" -> "image/heic"
        "gif" -> "image/gif"
        else -> "image/*"
    }
}

package com.zul3.pixpress.core

import android.content.Context
import android.os.Environment
import com.zul3.pixpress.data.Settings
import java.io.File

/** Finds photos that are not WebP yet. */
object Scanner {
    /** Formats we turn into WebP. GIFs are left alone so animations aren't lost. */
    private val EXTENSIONS = setOf("jpg", "jpeg", "png", "heic", "heif", "bmp")

    /** Files changed in the last minute may still be saving, so wait for the next run. */
    private const val SETTLE_MS = 60_000L

    fun roots(s: Settings): List<File> = buildList {
        add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES))
        if (s.includeCamera) add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM))
    }

    fun rootLabel(s: Settings) = if (s.includeCamera) "Pictures and Camera (DCIM)" else "Pictures"

    /** True when this file is a kind PixPress turns into WebP. */
    fun canConvert(f: File) = f.extension.lowercase() in EXTENSIONS

    /**
     * Photos to convert in the folders and files the user picked in the Gallery.
     * Only the folder itself, not its subfolders. Ignores the Camera setting because the user chose them.
     */
    fun findPicked(ctx: Context, dirs: List<File>, files: List<File>): List<File> {
        val skip = SkipList(ctx)
        val now = System.currentTimeMillis()
        val picked = dirs.flatMap { d -> d.listFiles()?.toList().orEmpty() } + files
        return picked.asSequence()
            .filter { f ->
                f.isFile && !f.name.startsWith(".") && canConvert(f) && f.length() > 0 &&
                    now - f.lastModified() > PICKED_SETTLE_MS && !skip.contains(f)
            }
            .distinctBy { it.absolutePath }
            .sortedBy { it.lastModified() }
            .toList()
    }

    /** A photo saved a few seconds ago may still be writing. */
    private const val PICKED_SETTLE_MS = 5_000L

    fun findPending(ctx: Context, s: Settings): List<File> {
        val skip = SkipList(ctx)
        val now = System.currentTimeMillis()
        val out = mutableListOf<File>()
        for (root in roots(s)) {
            if (!root.isDirectory) continue
            root.walkTopDown()
                .onEnter { dir -> dir == root || !dir.name.startsWith(".") }
                .filter { f ->
                    f.isFile &&
                        !f.name.startsWith(".") &&
                        f.extension.lowercase() in EXTENSIONS &&
                        f.length() > 0 &&
                        now - f.lastModified() > SETTLE_MS &&
                        !skip.contains(f)
                }
                .forEach { out += it }
        }
        return out.sortedBy { it.lastModified() }
    }
}

/**
 * Photos we looked at and chose to keep as they are (for example the WebP came out bigger).
 * Keyed by path, size and time, so a changed file is looked at again.
 */
class SkipList(ctx: Context) {
    private val file = File(ctx.filesDir, "skipped.tsv")
    private val keys: MutableSet<String> =
        runCatching { file.readLines().filter { it.isNotBlank() }.toMutableSet() }.getOrDefault(mutableSetOf())

    private fun key(f: File) = "${f.absolutePath}\t${f.length()}\t${f.lastModified()}"

    fun contains(f: File) = key(f) in keys

    @Synchronized
    fun add(f: File) {
        if (keys.add(key(f))) runCatching { file.appendText(key(f) + "\n") }
    }

    fun clear() {
        keys.clear()
        file.delete()
    }

    val size get() = keys.size
}

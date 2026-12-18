package com.zul3.pixpress.core

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import java.io.File

/** One photo in Recently deleted. */
data class BinItem(val file: File, val originalPath: String, val deletedAt: Long) {
    val name get() = File(originalPath).name
    val daysLeft get() = (Bin.KEEP_DAYS - ((System.currentTimeMillis() - deletedAt) / DAY_MS)).coerceAtLeast(0)

    private companion object { const val DAY_MS = 24L * 60 * 60 * 1000 }
}

/**
 * Recently deleted: photos deleted in the Gallery are moved here first and kept for 30 days,
 * so a wrong tap can be undone. The folder is hidden from other gallery apps (.nomedia).
 */
object Bin {
    const val KEEP_DAYS = 30L
    private const val KEEP_MS = KEEP_DAYS * 24 * 60 * 60 * 1000

    fun dir(): File = File(Environment.getExternalStorageDirectory(), ".PixPressBin")

    private fun index(ctx: Context) = File(ctx.filesDir, "bin.tsv")

    @Synchronized
    private fun readIndex(ctx: Context): MutableMap<String, Pair<String, Long>> {
        val out = linkedMapOf<String, Pair<String, Long>>()
        runCatching {
            index(ctx).readLines().forEach { line ->
                val p = line.split('\t')
                if (p.size == 3) out[p[0]] = p[1] to (p[2].toLongOrNull() ?: 0L)
            }
        }
        return out
    }

    @Synchronized
    private fun writeIndex(ctx: Context, map: Map<String, Pair<String, Long>>) {
        runCatching {
            index(ctx).writeText(map.entries.joinToString("") { "${it.key}\t${it.value.first}\t${it.value.second}\n" })
        }
    }

    private fun ensureDir(): File {
        val d = dir()
        if (!d.exists()) d.mkdirs()
        runCatching { File(d, ".nomedia").let { if (!it.exists()) it.createNewFile() } }
        return d
    }

    /** Moves photos into the bin. Returns how many were moved. */
    fun moveIn(ctx: Context, files: List<File>): Int {
        if (files.isEmpty()) return 0
        val d = ensureDir()
        val map = readIndex(ctx)
        val now = System.currentTimeMillis()
        var moved = 0
        val gone = mutableListOf<String>()
        for (f in files) {
            if (!f.isFile) continue
            val target = File(d, "${now}_${System.nanoTime() % 100000}_${f.name}")
            val ok = f.renameTo(target) || runCatching {
                f.copyTo(target, overwrite = false)
                if (target.length() == f.length()) f.delete() else { target.delete(); false }
            }.getOrDefault(false)
            if (ok && !f.exists()) {
                map[target.name] = f.absolutePath to now
                gone += f.absolutePath
                moved++
            } else if (target.exists() && f.exists()) {
                target.delete()
            }
        }
        writeIndex(ctx, map)
        scan(ctx, gone)
        return moved
    }

    /** Everything in the bin, newest first. Photos older than 30 days are removed first. */
    fun load(ctx: Context): List<BinItem> {
        purgeOld(ctx)
        val map = readIndex(ctx)
        val files = dir().listFiles { f -> f.isFile && !f.name.startsWith(".") }.orEmpty()
        return files.map { f ->
            val (orig, at) = map[f.name] ?: (File(Gallery.restoreDir(), f.name.substringAfter('_').substringAfter('_')).absolutePath to f.lastModified())
            BinItem(f, orig, at)
        }.sortedByDescending { it.deletedAt }
    }

    fun count(): Int = dir().listFiles { f -> f.isFile && !f.name.startsWith(".") }?.size ?: 0

    /** Puts photos back where they were. Returns how many came back. */
    fun restore(ctx: Context, items: List<BinItem>): Int {
        val map = readIndex(ctx)
        var back = 0
        val restored = mutableListOf<String>()
        for (item in items) {
            val orig = File(item.originalPath)
            val parent = orig.parentFile ?: Gallery.restoreDir()
            if (!parent.exists()) parent.mkdirs()
            val dest = if (orig.exists()) Converter.uniqueFile(parent, orig.nameWithoutExtension, orig.extension) else orig
            val ok = item.file.renameTo(dest) || runCatching {
                item.file.copyTo(dest, overwrite = false)
                if (dest.length() == item.file.length()) item.file.delete() else { dest.delete(); false }
            }.getOrDefault(false)
            if (ok) {
                map.remove(item.file.name)
                restored += dest.absolutePath
                back++
            }
        }
        writeIndex(ctx, map)
        scan(ctx, restored)
        return back
    }

    /** Deletes photos from the bin for good. */
    fun deleteForever(ctx: Context, items: List<BinItem>): Int {
        val map = readIndex(ctx)
        var n = 0
        for (item in items) {
            if (item.file.delete() || !item.file.exists()) { map.remove(item.file.name); n++ }
        }
        writeIndex(ctx, map)
        return n
    }

    private fun purgeOld(ctx: Context) {
        val map = readIndex(ctx)
        val now = System.currentTimeMillis()
        var changed = false
        dir().listFiles { f -> f.isFile && !f.name.startsWith(".") }?.forEach { f ->
            val at = map[f.name]?.second ?: f.lastModified()
            if (now - at > KEEP_MS) {
                if (f.delete()) { map.remove(f.name); changed = true }
            }
        }
        // Drop index lines whose file is gone.
        val names = dir().list()?.toSet().orEmpty()
        if (map.keys.retainAll(names)) changed = true
        if (changed) writeIndex(ctx, map)
    }

    private fun scan(ctx: Context, paths: List<String>) {
        if (paths.isEmpty()) return
        runCatching { MediaScannerConnection.scanFile(ctx, paths.toTypedArray(), null, null) }
    }
}

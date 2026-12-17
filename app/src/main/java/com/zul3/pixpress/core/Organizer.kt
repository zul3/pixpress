package com.zul3.pixpress.core

import android.os.Environment
import com.zul3.pixpress.data.Settings
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Where a converted photo goes when "Auto-organise" is on:
 *   Pictures/PixPress/2026/12 December/Receipts/photo.webp
 * Date folders work without AI. Category folders need an AI key.
 */
object Organizer {
    const val FOLDER = "PixPress"

    fun root(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), FOLDER)

    fun targetDir(src: File, s: Settings, takenAt: Long, category: String?): File {
        if (!s.organise) return src.parentFile ?: root()
        var dir = root()
        if (s.organiseByDate) {
            val d = Date(takenAt)
            dir = File(dir, SimpleDateFormat("yyyy", Locale.US).format(d))
            dir = File(dir, SimpleDateFormat("MM MMMM", Locale.ENGLISH).format(d))
        }
        if (s.sortByCategory && category != null) dir = File(dir, category)
        // Organise on, but neither date nor a category: leave it where it was.
        return if (dir == root()) (src.parentFile ?: root()) else dir
    }
}

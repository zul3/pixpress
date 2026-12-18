package com.zul3.pixpress.work

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.text.format.Formatter
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.zul3.pixpress.core.Categorizer
import com.zul3.pixpress.core.ConvertResult
import com.zul3.pixpress.core.Converter
import com.zul3.pixpress.core.Scanner
import com.zul3.pixpress.core.Storage
import com.zul3.pixpress.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ConvertWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = fgInfo(0, 0)

    private fun fgInfo(done: Int, total: Int): ForegroundInfo {
        val n = Notifier.progress(applicationContext, done, total)
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(Notifier.ID_PROGRESS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(Notifier.ID_PROGRESS, n)
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val prefs = Prefs.get(ctx)
        val trigger = inputData.getString(KEY_TRIGGER) ?: TRIGGER_MANUAL
        val night = inputData.getString(KEY_NIGHT)
        val scheduled = trigger == TRIGGER_NIGHT || trigger == TRIGGER_CATCHUP
        val s = prefs.settings.value

        if (!Storage.hasAccess(ctx)) {
            val msg = "PixPress isn't allowed to open your photos. Open PixPress and tap Allow access."
            prefs.recordRun(0, 0, false, msg)
            if (scheduled) {
                Notifier.alert(ctx, "The 3 AM check failed", msg)
                night?.let { prefs.nightWarned = it }
            }
            return@withContext Result.failure()
        }

        runCatching { setForeground(fgInfo(0, 0)) }

        try {
            val files = if (trigger == TRIGGER_PICKED) {
                val dirs = inputData.getStringArray(KEY_DIRS).orEmpty().map { java.io.File(it) }
                val listFile = inputData.getString(KEY_LIST)?.let { java.io.File(it) }
                val picked = listFile?.let { lf -> runCatching { lf.readLines().filter { it.isNotBlank() }.map { java.io.File(it) } }.getOrNull() }.orEmpty()
                listFile?.delete()
                Scanner.findPicked(ctx, dirs, picked)
            } else {
                Scanner.findPending(ctx, s)
            }
            setProgress(workDataOf(P_DONE to 0, P_TOTAL to files.size, P_SAVED to 0L))

            val key = prefs.aiKey()
            val categorizer = if (s.sortByCategory && !key.isNullOrBlank()) Categorizer(s.aiProvider, key, s.model) else null
            val converter = Converter(ctx, s, categorizer)

            var converted = 0
            var kept = 0
            var failed = 0
            var saved = 0L
            var firstError: String? = null

            for ((i, f) in files.withIndex()) {
                if (isStopped) break
                val r = try {
                    converter.convert(f)
                } catch (e: Exception) {
                    ConvertResult.Failed(e.message ?: e.javaClass.simpleName)
                }
                when (r) {
                    is ConvertResult.Done -> { converted++; saved += r.savedBytes }
                    is ConvertResult.Kept -> kept++
                    is ConvertResult.Failed -> {
                        failed++
                        if (firstError == null) firstError = "${f.name}: ${r.reason}"
                    }
                }
                setProgress(workDataOf(P_DONE to i + 1, P_TOTAL to files.size, P_SAVED to saved, P_NAME to f.name))
                if (i % 3 == 0 || i == files.lastIndex) runCatching { setForeground(fgInfo(i + 1, files.size)) }
            }

            val savedText = Formatter.formatShortFileSize(ctx, saved)
            val summary = buildString {
                if (files.isEmpty()) append("Nothing new to convert.")
                else {
                    append("Converted $converted photo${if (converted == 1) "" else "s"}, saved $savedText.")
                    if (kept > 0) append(" $kept already small, left as they are.")
                    if (failed > 0) append(" $failed couldn't be converted.")
                }
                categorizer?.fatalError?.let { append(" AI sorting stopped: $it") }
                if (categorizer != null && categorizer.fatalError == null && categorizer.errors > 0) {
                    append(" ${categorizer.errors} photo(s) couldn't be sorted by AI.")
                }
                if (isStopped) append(" Stopped early.")
            }
            val ok = failed == 0 && categorizer?.fatalError == null && !isStopped
            prefs.recordRun(converted, saved, ok, summary)
            // The night's check did run. Any problem is reported just below.
            if (night != null) prefs.nightDone = night

            when {
                !ok && scheduled -> Notifier.alert(
                    ctx, "The 3 AM check had problems",
                    summary + (firstError?.let { "\nFirst problem: $it" } ?: ""),
                )
                converted > 0 && s.notifyResults -> Notifier.result(
                    ctx, "Saved $savedText",
                    summary,
                )
            }
            Result.success()
        } catch (e: Exception) {
            val msg = "Stopped by an error: ${e.message ?: e.javaClass.simpleName}"
            prefs.recordRun(0, 0, false, msg)
            if (scheduled) {
                Notifier.alert(ctx, "The 3 AM check failed", "$msg\nOpen PixPress and tap Convert now to try again.")
                night?.let { prefs.nightWarned = it }
            }
            Result.failure()
        }
    }

    companion object {
        const val KEY_TRIGGER = "trigger"
        const val KEY_NIGHT = "night"
        const val TRIGGER_NIGHT = "night"
        const val TRIGGER_CATCHUP = "catchup"
        const val TRIGGER_MANUAL = "manual"
        /** Folders or photos picked in the Gallery. */
        const val TRIGGER_PICKED = "picked"
        const val KEY_DIRS = "dirs"
        const val KEY_LIST = "list"

        const val P_DONE = "done"
        const val P_TOTAL = "total"
        const val P_SAVED = "saved"
        const val P_NAME = "name"
    }
}

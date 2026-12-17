package com.zul3.pixpress.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.zul3.pixpress.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Runs every couple of hours. If last night's 3 AM check never finished
 * (phone off, battery saver, app killed), it warns you and runs the check now.
 */
class WatchdogWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        check(applicationContext)
        Scheduler.sync(applicationContext)
        Result.success()
    }

    companion object {
        /** Time we give the 3 AM check to finish before calling it missed. */
        private const val GRACE_MS = 90 * 60 * 1000L

        fun check(ctx: Context) {
            val p = Prefs.get(ctx)
            if (!p.settings.value.nightlyEnabled) return
            val now = System.currentTimeMillis()
            val last = Scheduler.last3am(now)
            if (now - last < GRACE_MS) return
            if (p.nightlySince == 0L || p.nightlySince > last) return
            val key = Scheduler.dayKey(last)
            if (p.nightDone == key || p.nightWarned == key) return

            val running = runCatching {
                WorkManager.getInstance(ctx).getWorkInfosForUniqueWork(Scheduler.WORK_CONVERT).get()
                    .any { it.state == WorkInfo.State.RUNNING }
            }.getOrDefault(false)
            if (running) return

            p.nightWarned = key
            val day = SimpleDateFormat("EEE d MMM", Locale.ENGLISH).format(Date(last))
            Notifier.alert(
                ctx, "The 3 AM check didn't run",
                "PixPress didn't get to check your photos at 3 AM on $day, so it's checking now. " +
                    "If this keeps happening, open PixPress and allow Alarms, and turn off battery saving for PixPress.",
            )
            Scheduler.runNow(ctx, ConvertWorker.TRIGGER_CATCHUP, key)
        }
    }
}

package com.zul3.pixpress.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.zul3.pixpress.data.Prefs
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object Scheduler {
    const val HOUR = 3
    const val WORK_CONVERT = "convert"
    private const val WORK_WATCHDOG = "watchdog"

    /** The next 3:00 AM on this phone's clock. */
    fun next3am(now: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, HOUR); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= now) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /** The most recent 3:00 AM that has already passed. */
    fun last3am(now: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance().apply { timeInMillis = next3am(now) }
        c.add(Calendar.DAY_OF_YEAR, -1)
        return c.timeInMillis
    }

    fun dayKey(t: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(t))

    fun canExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    private fun alarmIntent(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 3, Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Sets (or clears) the 3 AM alarm and the safety watchdog. Safe to call often. */
    fun sync(ctx: Context) {
        val prefs = Prefs.get(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val wm = WorkManager.getInstance(ctx)
        if (!prefs.settings.value.nightlyEnabled) {
            am.cancel(alarmIntent(ctx))
            wm.cancelUniqueWork(WORK_WATCHDOG)
            return
        }
        if (prefs.nightlySince == 0L) prefs.nightlySince = System.currentTimeMillis()
        val at = next3am()
        if (canExact(ctx)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(ctx))
        } else {
            // Without the "Alarms" permission Android may run it a little late.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(ctx))
        }
        wm.enqueueUniquePeriodicWork(
            WORK_WATCHDOG, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WatchdogWorker>(2, TimeUnit.HOURS).build(),
        )
    }

    fun setNightly(ctx: Context, on: Boolean) {
        val prefs = Prefs.get(ctx)
        prefs.update { it.copy(nightlyEnabled = on) }
        prefs.nightlySince = if (on) System.currentTimeMillis() else 0L
        sync(ctx)
    }

    /**
     * Converts the folders and photos picked in the Gallery. If a run is already going,
     * this one waits and starts right after it.
     */
    fun convertPicked(ctx: Context, dirs: List<java.io.File>, files: List<java.io.File> = emptyList()) {
        var listPath: String? = null
        if (files.isNotEmpty()) {
            val list = java.io.File(ctx.cacheDir, "picked-${System.nanoTime()}.txt")
            list.writeText(files.joinToString("\n") { it.absolutePath })
            listPath = list.absolutePath
        }
        val req = OneTimeWorkRequestBuilder<ConvertWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(Constraints.NONE)
            .setInputData(
                Data.Builder()
                    .putString(ConvertWorker.KEY_TRIGGER, ConvertWorker.TRIGGER_PICKED)
                    .putStringArray(ConvertWorker.KEY_DIRS, dirs.map { it.absolutePath }.toTypedArray())
                    .putString(ConvertWorker.KEY_LIST, listPath)
                    .build(),
            )
            .addTag(WORK_CONVERT)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(WORK_CONVERT, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    /** Starts a conversion now. [night] is the day key of the 3 AM check it stands for, if any. */
    fun runNow(ctx: Context, trigger: String, night: String? = null) {
        val req = OneTimeWorkRequestBuilder<ConvertWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(Constraints.NONE)
            .setInputData(
                Data.Builder()
                    .putString(ConvertWorker.KEY_TRIGGER, trigger)
                    .putString(ConvertWorker.KEY_NIGHT, night)
                    .build(),
            )
            .addTag(WORK_CONVERT)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(WORK_CONVERT, ExistingWorkPolicy.KEEP, req)
    }
}

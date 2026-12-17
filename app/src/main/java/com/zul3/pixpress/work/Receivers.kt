package com.zul3.pixpress.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires at 3 AM: starts the check and sets tomorrow's alarm. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ACTION) return
        Scheduler.runNow(ctx, ConvertWorker.TRIGGER_NIGHT, Scheduler.dayKey(System.currentTimeMillis()))
        Scheduler.sync(ctx)
    }

    companion object {
        const val ACTION = "com.zul3.pixpress.NIGHTLY"
    }
}

/** Alarms are cleared on reboot, clock changes and app updates, so set them again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Scheduler.sync(ctx)
    }
}

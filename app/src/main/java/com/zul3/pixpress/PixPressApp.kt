package com.zul3.pixpress

import android.app.Application
import com.zul3.pixpress.work.Notifier
import com.zul3.pixpress.work.Scheduler

class PixPressApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        Scheduler.sync(this)
    }
}

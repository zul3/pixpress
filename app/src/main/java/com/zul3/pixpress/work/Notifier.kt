package com.zul3.pixpress.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zul3.pixpress.R
import com.zul3.pixpress.ui.MainActivity

object Notifier {
    const val CH_PROGRESS = "progress"
    const val CH_RESULTS = "results"
    const val CH_ALERTS = "alerts"

    const val ID_PROGRESS = 1
    const val ID_RESULT = 2
    const val ID_ALERT = 3

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_PROGRESS, "Converting photos", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "Shows while photos are being converted." },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_RESULTS, "Results", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "How much space each run saved." },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERTS, "Problems with the 3 AM check", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Tells you when the nightly check fails or doesn't run." },
        )
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun progress(ctx: Context, done: Int, total: Int) = NotificationCompat.Builder(ctx, CH_PROGRESS)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("Converting photos to WebP")
        .setContentText(if (total > 0) "$done of $total" else "Looking for photos")
        .setProgress(total, done, total == 0)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setContentIntent(openApp(ctx))
        .build()

    fun result(ctx: Context, title: String, text: String) =
        post(ctx, ID_RESULT, CH_RESULTS, title, text)

    fun alert(ctx: Context, title: String, text: String) =
        post(ctx, ID_ALERT, CH_ALERTS, title, text)

    private fun post(ctx: Context, id: Int, channel: String, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .setPriority(if (channel == CH_ALERTS) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}

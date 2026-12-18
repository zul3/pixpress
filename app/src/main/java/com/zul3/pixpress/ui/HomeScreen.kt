package com.zul3.pixpress.ui

import androidx.compose.foundation.layout.offset

import androidx.compose.ui.res.painterResource

import androidx.compose.foundation.Image

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.zul3.pixpress.core.Scanner
import com.zul3.pixpress.core.Storage
import com.zul3.pixpress.data.Prefs
import com.zul3.pixpress.work.ConvertWorker
import com.zul3.pixpress.work.Scheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class Pending(val count: Int, val bytes: Long)

@Composable
fun HomeScreen(pad: PaddingValues, resumeTick: Int, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    val settings by prefs.settings.collectAsState()
    val stats by prefs.stats.collectAsState()

    val infos by remember { WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(Scheduler.WORK_CONVERT) }
        .collectAsState(initial = emptyList())
    val active = infos.firstOrNull { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
    val running = active != null

    var permTick by remember { mutableIntStateOf(0) }
    val hasStorage = remember(resumeTick, permTick) { Storage.hasAccess(ctx) }
    val hasNotif = remember(resumeTick, permTick) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val hasExact = remember(resumeTick, permTick) { Scheduler.canExact(ctx) }

    val storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }

    var pending by remember { mutableStateOf<Pending?>(null) }
    LaunchedEffect(resumeTick, permTick, settings.includeCamera, running, stats.lastRunAt) {
        if (running) return@LaunchedEffect
        pending = if (!hasStorage) null else withContext(Dispatchers.IO) {
            runCatching {
                val files = Scanner.findPending(ctx, settings)
                Pending(files.size, files.sumOf { it.length() })
            }.getOrNull()
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Hero(stats.totalSavedBytes, stats.totalConverted) }

        if (!hasStorage) item {
            PermissionCard(
                Icons.Rounded.Shield, "Allow access to your photos",
                "PixPress needs \"All files access\" to turn photos into WebP and remove the originals. Nothing leaves your phone.",
                "Allow access",
            ) {
                if (Build.VERSION.SDK_INT >= 30) {
                    try { ctx.startActivity(Storage.allFilesIntent(ctx)) }
                    catch (e: ActivityNotFoundException) { ctx.startActivity(Storage.allFilesFallbackIntent()) }
                } else {
                    storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        }
        if (!hasNotif) item {
            PermissionCard(
                Icons.Rounded.Notifications, "Turn on notifications",
                "So PixPress can tell you if the 3 AM check fails.",
                "Turn on",
            ) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        if (settings.nightlyEnabled && !hasExact && Build.VERSION.SDK_INT >= 31) item {
            PermissionCard(
                Icons.Rounded.Alarm, "Allow alarms",
                "Lets the nightly check start right at 3 AM. Without it, Android may start it a bit later.",
                "Allow",
            ) {
                runCatching {
                    ctx.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")),
                    )
                }
            }
        }

        item {
            SectionCard("Waiting to convert", Icons.Rounded.PhotoLibrary) {
                val pi = active?.progress
                if (running) {
                    val done = pi?.getInt(ConvertWorker.P_DONE, 0) ?: 0
                    val total = pi?.getInt(ConvertWorker.P_TOTAL, 0) ?: 0
                    val saved = pi?.getLong(ConvertWorker.P_SAVED, 0L) ?: 0L
                    val name = pi?.getString(ConvertWorker.P_NAME)
                    Text(
                        if (total > 0) "Converting $done of $total" else "Getting ready…",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    )
                    if (total > 0) {
                        LinearProgressIndicator(
                            progress = { done.toFloat() / total },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                        )
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp))
                    }
                    Hint("Saved ${Formatter.formatShortFileSize(ctx, saved)} so far" + (name?.let { " · $it" } ?: ""))
                    OutlinedButton(onClick = { WorkManager.getInstance(ctx).cancelUniqueWork(Scheduler.WORK_CONVERT) }) {
                        Text("Stop")
                    }
                } else {
                    val p = pending
                    Text(
                        when {
                            !hasStorage -> "Allow access first"
                            p == null -> "Counting…"
                            p.count == 0 -> "All done"
                            else -> "${p.count} photo${if (p.count == 1) "" else "s"}"
                        },
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    )
                    Hint(
                        when {
                            p == null || !hasStorage -> "In your ${Scanner.rootLabel(settings)} folder"
                            p.count == 0 -> "Every photo in ${Scanner.rootLabel(settings)} is already WebP."
                            else -> "${Formatter.formatShortFileSize(ctx, p.bytes)} of JPG, PNG and HEIC in ${Scanner.rootLabel(settings)}"
                        },
                    )
                    Button(
                        onClick = { Scheduler.runNow(ctx, ConvertWorker.TRIGGER_MANUAL) },
                        enabled = hasStorage && (p?.count ?: 0) > 0,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Convert now", style = MaterialTheme.typography.titleMedium)
                    }
                    Hint("Each original is deleted only after its WebP is saved and checked.")
                }
            }
        }

        item {
            SectionCard("Nightly check", Icons.Rounded.NightsStay) {
                SwitchRow(
                    "Auto convert at 3 AM",
                    if (settings.nightlyEnabled) "On, next at ${nextRunText(Scheduler.next3am())}"
                    else "Off. Photos are only converted when you tap Convert now.",
                    settings.nightlyEnabled,
                ) { Scheduler.setNightly(ctx, it) }
                if (stats.lastRunAt > 0) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            if (stats.lastRunOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null,
                            tint = if (stats.lastRunOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp).padding(top = 2.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(
                                "Last run " + DateUtils.getRelativeTimeSpanString(stats.lastRunAt).toString().lowercase(),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Hint(stats.lastRunSummary)
                        }
                    }
                }
            }
        }

        item {
            SectionCard("Folders", Icons.Rounded.FolderOpen) {
                Text(
                    if (settings.organise) {
                        val parts = buildList {
                            if (settings.organiseByDate) add("date")
                            if (settings.sortByCategory) add("category")
                        }
                        if (parts.isEmpty()) "Auto-organise is on, but date and category are both off."
                        else "New WebP files go to Pictures/PixPress, sorted by ${parts.joinToString(" and ")}."
                    } else "WebP files stay in the same folder as the original.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (settings.organise && settings.organiseByCategory && !settings.hasAiKey) {
                    Hint("Sorting by category needs an AI key.", MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onOpenSettings, contentPadding = PaddingValues(0.dp)) { Text("Change in Settings") }
            }
        }
    }
}

private fun nextRunText(t: Long): String {
    val time = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(t))
    val today = DateUtils.isToday(t)
    return if (today) "$time today" else "$time tomorrow"
}

@Composable
private fun Hero(saved: Long, count: Long) {
    val ctx = LocalContext.current
    Box(
        Modifier
            .fillMaxWidth()
            .background(BrandGlow, RoundedCornerShape(28.dp))
            .padding(22.dp),
    ) {
        Image(
            painterResource(com.zul3.pixpress.R.drawable.ic_launcher_foreground), null,
            Modifier.size(110.dp).align(Alignment.TopEnd).offset(x = 22.dp, y = (-22).dp),
        )
        Column {
            Text("PixPress", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                Formatter.formatShortFileSize(ctx, saved),
                color = Color.White, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text("saved so far", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.background(AccentGlow, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    "$count photo${if (count == 1L) "" else "s"} converted",
                    color = Color.White, style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    text: String,
    button: String,
    onClick: () -> Unit,
) {
    SectionCard(title, icon, container = MaterialTheme.colorScheme.secondaryContainer) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
        ) { Text(button) }
    }
}


package com.zul3.pixpress.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zul3.pixpress.R
import com.zul3.pixpress.update.Release
import com.zul3.pixpress.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private sealed class UpdState {
    data object Idle : UpdState()
    data object Checking : UpdState()
    data object UpToDate : UpdState()
    data class Available(val r: Release) : UpdState()
    data class Downloading(val r: Release, val progress: Float) : UpdState()
    data class Ready(val r: Release, val apk: File) : UpdState()
    data class Error(val msg: String) : UpdState()
}

@Composable
fun AboutScreen(pad: PaddingValues, onOpenLog: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var st by remember { mutableStateOf<UpdState>(UpdState.Idle) }

    fun install(r: Release, apk: File) {
        if (!Updater.canInstall(ctx)) {
            runCatching { ctx.startActivity(Updater.installPermissionIntent(ctx)) }
            st = UpdState.Ready(r, apk)
        } else {
            runCatching { Updater.install(ctx, apk) }.onFailure { st = UpdState.Error("Couldn't open the installer: ${it.message}") }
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
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(72.dp).background(BrandGlow, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(72.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("PixPress", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Smaller photos, same memories.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Version ${Updater.currentVersion}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        item {
            SectionCard("Updates", Icons.Rounded.SystemUpdate) {
                when (val s = st) {
                    UpdState.Idle -> Hint("Checks GitHub for a newer version.")
                    UpdState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    UpdState.UpToDate -> Text("You have the latest version.")
                    is UpdState.Available -> {
                        Text("Version ${s.r.versionName} is ready", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (s.r.notes.isNotBlank()) Hint(s.r.notes.take(400))
                        Button(onClick = {
                            st = UpdState.Downloading(s.r, 0f)
                            scope.launch {
                                try {
                                    val apk = withContext(Dispatchers.IO) {
                                        Updater.download(ctx, s.r) { p -> st = UpdState.Downloading(s.r, p) }
                                    }
                                    st = UpdState.Ready(s.r, apk)
                                    install(s.r, apk)
                                } catch (e: Exception) {
                                    st = UpdState.Error("Download failed: ${e.message}")
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Update") }
                    }
                    is UpdState.Downloading -> {
                        Text("Downloading ${s.r.versionName}… ${(s.progress * 100).toInt()}%")
                        LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                    }
                    is UpdState.Ready -> {
                        Text("Version ${s.r.versionName} is downloaded.")
                        if (!Updater.canInstall(ctx)) Hint("Allow PixPress to install apps, then come back and tap Install.")
                        Button(onClick = { install(s.r, s.apk) }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Install") }
                    }
                    is UpdState.Error -> Text(s.msg, color = MaterialTheme.colorScheme.error)
                }
                if (st !is UpdState.Downloading && st !is UpdState.Available && st !is UpdState.Ready) {
                    OutlinedButton(
                        enabled = st != UpdState.Checking,
                        onClick = {
                            st = UpdState.Checking
                            scope.launch {
                                st = try {
                                    val r = withContext(Dispatchers.IO) { Updater.fetchLatest() }
                                    if (r.buildNumber > Updater.currentBuild) UpdState.Available(r) else UpdState.UpToDate
                                } catch (e: Exception) {
                                    UpdState.Error(e.message ?: "Couldn't check for updates")
                                }
                            }
                        },
                    ) { Text("Check for update") }
                }
            }
        }

        item {
            SectionCard("Update log", Icons.Rounded.History) {
                val u = UpdateLog.all.first()
                Text("Newest: ${u.title} (${u.version})", style = MaterialTheme.typography.bodyLarge)
                OutlinedButton(onClick = onOpenLog) { Text("See the last ${UpdateLog.SHOWN} updates") }
            }
        }

        item {
            SectionCard("How it works", Icons.Rounded.Lightbulb) {
                listOf(
                    "PixPress looks for JPG, PNG and HEIC photos in your Pictures folder.",
                    "Each one is saved as a smaller WebP with the same date, then checked.",
                    "Only after the check passes is the original deleted.",
                    "Every night at 3 AM it does this for new photos. If that check fails or doesn't run, you get a notification.",
                    "With an AI key, it can also sort photos into folders like Screenshots, People and Receipts.",
                    "Auto-organise only moves the WebP files PixPress makes. Other files are never moved.",
                    "The Gallery tab shows your photos by folder. Press and hold to select and share.",
                ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            }
        }

        item {
            OutlinedButton(
                onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updater.REPO_URL))) } },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null)
                Spacer(Modifier.width(8.dp))
                Text("View on GitHub")
            }
        }
    }
}

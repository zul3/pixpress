package com.zul3.pixpress.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zul3.pixpress.update.Updater

/** One app update. Add new ones at the TOP of [UpdateLog.all]. Only the newest 5 are shown. */
data class AppUpdate(val version: String, val date: String, val title: String, val changes: List<String>)

object UpdateLog {
    const val SHOWN = 5

    val all = listOf(
        AppUpdate(
            "1.0.13", "18 Dec 2026", "New look and Gallery",
            listOf(
                "New logo and a violet, pink and cyan colour theme.",
                "New Gallery tab: your photos by folder, each showing photo count and size in the corner.",
                "Press and hold photos to select them, then tap Share.",
                "Auto-organise only moves the WebP files PixPress makes. Other files stay where they are.",
            ),
        ),
        AppUpdate(
            "1.0.12", "17 Dec 2026", "3 AM switch on Home",
            listOf(
                "New on/off switch for the automatic 3 AM run, right on the Home screen.",
                "Turn it off and photos are only converted when you tap Convert now.",
            ),
        ),
        AppUpdate(
            "1.0", "17 Dec 2026", "First version",
            listOf(
                "Turns JPG, PNG and HEIC photos in your Pictures folder into smaller WebP files.",
                "Deletes each original only after its WebP is saved and checked.",
                "Checks for new photos every night at 3 AM, and tells you if that check fails or doesn't run.",
                "Auto-organise by date, and by category (Screenshots, People, Receipts and more) with your own AI key.",
                "Choose quality, largest size, and whether camera photos are included.",
                "Check for update button that installs new versions from GitHub.",
            ),
        ),
    )

    val latest get() = all.take(SHOWN)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateLogScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                title = {
                    Column {
                        Text("Update log")
                        Text(
                            "You have version ${Updater.currentVersion}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(UpdateLog.latest) { u ->
                val newest = u === UpdateLog.all.first()
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (newest) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Version ${u.version}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (newest) "Newest · ${u.date}" else u.date,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(u.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
                        u.changes.forEach { c ->
                            Text("• $c", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

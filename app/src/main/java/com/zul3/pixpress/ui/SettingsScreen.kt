package com.zul3.pixpress.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.zul3.pixpress.core.Categorizer
import com.zul3.pixpress.core.SkipList
import com.zul3.pixpress.data.AiProvider
import com.zul3.pixpress.data.Prefs
import com.zul3.pixpress.data.SIZE_CHOICES
import com.zul3.pixpress.work.Scheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(pad: PaddingValues) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    val s by prefs.settings.collectAsState()
    val scope = rememberCoroutineScope()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenTitle("Settings") }

        item {
            SectionCard("Nightly check", Icons.Rounded.NightsStay) {
                SwitchRow(
                    "Check every night at 3 AM",
                    "Converts any new photos while you sleep. You get a notification if it fails.",
                    s.nightlyEnabled,
                ) { Scheduler.setNightly(ctx, it) }
                SwitchRow(
                    "Tell me how much space was saved",
                    "A short note after each run that converted photos.",
                    s.notifyResults,
                ) { on -> prefs.update { it.copy(notifyResults = on) } }
            }
        }

        item {
            SectionCard("Quality and size", Icons.Rounded.HighQuality) {
                var q by remember(s.quality) { mutableFloatStateOf(s.quality.toFloat()) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Quality", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text("${q.toInt()}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = q, onValueChange = { q = it },
                    onValueChangeFinished = { prefs.update { it.copy(quality = q.toInt()) } },
                    valueRange = 50f..95f, steps = 8,
                )
                Hint("Lower makes smaller files. 80 looks the same as the original for most photos.")
                Spacer(Modifier.padding(top = 4.dp))
                Text("Largest size", style = MaterialTheme.typography.bodyLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SIZE_CHOICES.forEachIndexed { i, (edge, label) ->
                        SegmentedButton(
                            selected = s.maxEdge == edge,
                            onClick = { prefs.update { it.copy(maxEdge = edge) } },
                            shape = SegmentedButtonDefaults.itemShape(i, SIZE_CHOICES.size),
                        ) { Text(label, maxLines = 1) }
                    }
                }
                Hint(
                    if (s.maxEdge == 0) "Photos keep their full size."
                    else "Bigger photos are shrunk so the long side is ${s.maxEdge} px. Saves much more space.",
                )
                CheckRow(
                    "Also convert camera photos (DCIM)",
                    "Off: only the Pictures folder (screenshots, downloads, app photos).",
                    s.includeCamera,
                ) { on -> prefs.update { it.copy(includeCamera = on) } }
            }
        }

        item {
            SectionCard("Organise", Icons.Rounded.FolderSpecial) {
                CheckRow(
                    "Auto-organise files by date and category",
                    "Moves only the WebP files PixPress makes into Pictures/PixPress. Other files are never moved.",
                    s.organise,
                ) { on -> prefs.update { it.copy(organise = on) } }
                if (s.organise) {
                    Column(Modifier.padding(start = 24.dp)) {
                        CheckRow("By date", "Year and month folders, from when the photo was taken.", s.organiseByDate) { on ->
                            prefs.update { it.copy(organiseByDate = on) }
                        }
                        CheckRow(
                            "By category",
                            if (s.hasAiKey) "Screenshots, People, Receipts, Documents, Food, Pets and more."
                            else "Needs an AI key. Add one below to turn this on.",
                            s.organiseByCategory && s.hasAiKey,
                            enabled = s.hasAiKey,
                        ) { on -> prefs.update { it.copy(organiseByCategory = on) } }
                    }
                    Hint("Example: " + examplePath(s.organiseByDate, s.sortByCategory))
                    Hint("Only photos converted from now on are moved.")
                }
            }
        }

        item { AiCard(prefs, s.aiProvider, s.aiModel, s.hasAiKey, prefs.canStoreKey, scope) }

        item {
            SectionCard("Photos left as they are", Icons.Rounded.Restore) {
                var count by remember { mutableIntStateOf(SkipList(ctx).size) }
                Hint(
                    if (count == 0) "None. Photos that are already small, or that can't be read, show up here."
                    else "$count photo(s) were left alone because WebP would not make them smaller, or they couldn't be read.",
                )
                if (count > 0) TextButton(onClick = { SkipList(ctx).clear(); count = 0 }) { Text("Try them again") }
            }
        }
    }
}

private fun examplePath(byDate: Boolean, byCat: Boolean): String {
    val parts = mutableListOf("Pictures", "PixPress")
    if (byDate) { parts += "2026"; parts += "12 December" }
    if (byCat) parts += "Receipts"
    if (!byDate && !byCat) return "stays in its own folder"
    return parts.joinToString("/") + "/photo.webp"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiCard(
    prefs: Prefs,
    provider: AiProvider,
    model: String,
    hasKey: Boolean,
    canStore: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    var keyInput by remember { mutableStateOf("") }
    var modelInput by remember(provider) { mutableStateOf(model) }
    var testMsg by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    SectionCard("AI sorting (optional)", Icons.Rounded.AutoAwesome) {
        Hint("Add your own AI key to sort photos by category. Without a key, photos are only converted (and sorted by date if you choose).")
        Text("Provider", style = MaterialTheme.typography.bodyLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            AiProvider.entries.forEachIndexed { i, p ->
                SegmentedButton(
                    selected = provider == p,
                    onClick = { prefs.update { it.copy(aiProvider = p, aiModel = "") }; testMsg = null },
                    shape = SegmentedButtonDefaults.itemShape(i, AiProvider.entries.size),
                ) { Text(p.label.substringAfterLast(' '), maxLines = 1) }
            }
        }
        if (!canStore) {
            Hint("This phone can't store keys safely, so AI sorting is not available.", MaterialTheme.colorScheme.error)
            return@SectionCard
        }
        if (hasKey) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Key saved on this phone", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !testing, onClick = {
                    testing = true; testMsg = "Testing…"
                    scope.launch {
                        testMsg = withContext(Dispatchers.IO) { testKey(prefs) }
                        testing = false
                    }
                }) { Text("Test key") }
                OutlinedButton(onClick = { prefs.setAiKey(null); testMsg = "Key removed." }) { Text("Remove key") }
            }
        } else {
            OutlinedTextField(
                value = keyInput, onValueChange = { keyInput = it },
                label = { Text("${provider.label} API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Hint(provider.keyHint)
            Button(enabled = keyInput.isNotBlank(), onClick = {
                prefs.setAiKey(keyInput); keyInput = ""; testMsg = "Saved. Tap Test key to check it."
            }) { Text("Save key") }
        }
        OutlinedTextField(
            value = modelInput,
            onValueChange = { v -> modelInput = v; prefs.update { it.copy(aiModel = v) } },
            label = { Text("Model (optional)") },
            placeholder = { Text(provider.defaultModel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        testMsg?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Hint("Only a small 512 px copy of each photo is sent to ${provider.label} to pick a category. The provider may charge for this. Your key stays on this phone.")
    }
}

/** Sends one tiny made-up picture to check that the key and model work. */
private fun testKey(prefs: Prefs): String {
    val s = prefs.settings.value
    val key = prefs.aiKey() ?: return "No key saved."
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    Canvas(bmp).apply {
        drawColor(AColor.rgb(135, 206, 235))
        drawRect(0f, 170f, 256f, 256f, Paint().apply { color = AColor.rgb(46, 139, 87) })
        drawCircle(190f, 70f, 30f, Paint().apply { color = AColor.rgb(255, 200, 40) })
    }
    return try {
        val cat = Categorizer(s.aiProvider, key, s.model).test(bmp)
        "It works. A test picture was sorted into \"$cat\"."
    } catch (e: Exception) {
        "Didn't work: ${e.message}"
    } finally {
        bmp.recycle()
    }
}

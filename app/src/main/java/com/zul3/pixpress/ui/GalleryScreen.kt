package com.zul3.pixpress.ui

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import coil.compose.AsyncImage
import com.zul3.pixpress.core.Bin
import com.zul3.pixpress.core.BinItem
import com.zul3.pixpress.core.Collection
import com.zul3.pixpress.core.Gallery
import com.zul3.pixpress.core.Organizer
import com.zul3.pixpress.core.Scanner
import com.zul3.pixpress.core.Storage
import com.zul3.pixpress.data.Prefs
import com.zul3.pixpress.work.ConvertWorker
import com.zul3.pixpress.work.Scheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class FolderSort(val label: String) { RECENT("Recent"), LARGEST("Largest"), NAME("Name"), TO_CONVERT("To convert") }
private enum class PhotoSort(val label: String) { NEWEST("Newest first"), OLDEST("Oldest first"), LARGEST("Largest first"), NAME("Name") }

/** Progress of a running conversion, for the banner. */
private data class Progress(val done: Int, val total: Int, val name: String?)

@Composable
fun GalleryScreen(pad: PaddingValues, resumeTick: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var collections by remember { mutableStateOf<List<Collection>?>(null) }
    var binCount by remember { mutableIntStateOf(0) }
    var openPath by rememberSaveable { mutableStateOf<String?>(null) }
    var showBin by rememberSaveable { mutableStateOf(false) }
    val hasAccess = remember(resumeTick) { Storage.hasAccess(ctx) }

    // Conversions started here or on Home: show progress, and reload when they finish.
    val infos by remember { WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(Scheduler.WORK_CONVERT) }
        .collectAsState(initial = emptyList())
    val active = infos.firstOrNull { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
    val progress = active?.let {
        Progress(it.progress.getInt(ConvertWorker.P_DONE, 0), it.progress.getInt(ConvertWorker.P_TOTAL, 0), it.progress.getString(ConvertWorker.P_NAME))
    }
    val isRunning = active != null
    var wasRunning by remember { mutableStateOf(false) }
    LaunchedEffect(isRunning) {
        if (wasRunning && !isRunning) refresh++
        wasRunning = isRunning
    }

    LaunchedEffect(resumeTick, refresh, hasAccess) {
        if (!hasAccess) { collections = emptyList(); return@LaunchedEffect }
        val loaded = withContext(Dispatchers.IO) { runCatching { Gallery.load() }.getOrDefault(emptyList()) }
        collections = loaded
        binCount = withContext(Dispatchers.IO) { runCatching { Bin.count() }.getOrDefault(0) }
    }

    /** Takes deleted photos off the screen at once; the next reload confirms it. */
    fun dropFiles(paths: Set<String>) {
        collections = collections?.mapNotNull { c ->
            val left = c.images.filter { it.absolutePath !in paths }
            when {
                left.size == c.images.size -> c
                left.isEmpty() -> null
                else -> c.copy(
                    images = left, totalBytes = left.sumOf { it.length() },
                    toConvert = left.count { Scanner.canConvert(it) },
                )
            }
        }
    }

    fun deletePhotos(files: List<File>) {
        val paths = files.map { it.absolutePath }.toSet()
        scope.launch {
            val n = withContext(Dispatchers.IO) { Gallery.delete(ctx, files) }
            dropFiles(paths)
            binCount += n
            toast(ctx, if (n == files.size) "Moved ${plural(n, "photo")} to Recently deleted" else "Moved $n of ${files.size} photos. Some couldn't be deleted.")
            refresh++
        }
    }

    fun deleteFolders(list: List<Collection>) {
        scope.launch {
            val n = withContext(Dispatchers.IO) { list.sumOf { Gallery.deleteFolder(ctx, it) } }
            dropFiles(list.flatMap { c -> c.images.map { it.absolutePath } }.toSet())
            binCount += n
            toast(ctx, "Moved ${plural(n, "photo")} to Recently deleted")
            refresh++
        }
    }

    fun convert(dirs: List<File>, files: List<File>, count: Int) {
        Scheduler.convertPicked(ctx, dirs, files)
        toast(ctx, if (isRunning) "Added to the queue. It starts after the current run." else "Converting ${plural(count, "photo")}…")
    }

    if (showBin) {
        BinScreen(pad, onBack = { showBin = false; refresh++ }, onCount = { binCount = it })
        return
    }

    val open = collections?.firstOrNull { it.dir.absolutePath == openPath }
    if (open != null) {
        FolderView(
            pad, open, progress,
            onBack = { openPath = null },
            onDelete = { deletePhotos(it) },
            onDeleteFolder = { deleteFolders(listOf(open)); openPath = null },
            onConvert = { files, count -> convert(if (files == null) listOf(open.dir) else emptyList(), files.orEmpty(), count) },
        )
        return
    }

    var sort by rememberSaveable { mutableStateOf(FolderSort.RECENT) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    val selecting = selected.isNotEmpty()
    var ask by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = selecting || searching) {
        if (selecting) selected.clear() else { searching = false; query = "" }
    }

    val list = collections
    val q = query.trim()
    val filtered = list?.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) || it.path.contains(q, ignoreCase = true) }
    val sorted = when (sort) {
        FolderSort.RECENT -> filtered?.sortedByDescending { it.newest }
        FolderSort.LARGEST -> filtered?.sortedByDescending { it.totalBytes }
        FolderSort.NAME -> filtered?.sortedBy { it.name.lowercase() }
        FolderSort.TO_CONVERT -> filtered?.sortedWith(compareByDescending<Collection> { it.toConvert }.thenByDescending { it.newest })
    }
    val picked = list.orEmpty().filter { it.dir.absolutePath in selected }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        full {
            if (selecting) {
                SelectionBar(
                    count = selected.size, noun = "folder",
                    onCancel = { selected.clear() },
                    onSelectAll = {
                        val all = sorted.orEmpty().map { it.dir.absolutePath }
                        if (selected.containsAll(all)) selected.clear() else { selected.clear(); selected.addAll(all) }
                    },
                ) {
                    if (picked.sumOf { it.toConvert } > 0) IconButton(onClick = { ask = "convert" }) { Icon(Icons.Rounded.Compress, "Convert") }
                    IconButton(onClick = { ask = "delete" }) { Icon(Icons.Rounded.Delete, "Delete") }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        val total = list?.sumOf { it.images.size } ?: 0
                        val bytes = list?.sumOf { it.totalBytes } ?: 0L
                        ScreenTitle(
                            "Gallery",
                            if (list.isNullOrEmpty()) null
                            else "$total photos · ${list.size} folders · ${Formatter.formatShortFileSize(ctx, bytes)}",
                        )
                    }
                    IconButton(onClick = { searching = !searching; if (!searching) query = "" }) { Icon(Icons.Rounded.Search, "Search folders") }
                    IconButton(onClick = { collections = null; refresh++ }) { Icon(Icons.Rounded.Refresh, "Refresh") }
                }
            }
        }
        if (searching && !selecting) full {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search folders") }, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (progress != null) full { ConvertBanner(progress) }
        if (!hasAccess) {
            full { EmptyNote(Icons.Rounded.PhotoLibrary, "PixPress needs access to your photos", "Go to Home and tap Allow access, then come back here.") }
            return@LazyVerticalGrid
        }
        if (sorted == null) {
            full { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            return@LazyVerticalGrid
        }
        if (!selecting) full {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FolderSort.entries.toList()) { s ->
                    FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(s.label) })
                }
            }
        }
        if (!selecting && sorted.isNotEmpty()) full {
            Text(
                "Tap a folder to open it. Press and hold to select folders to convert or delete.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (sorted.isEmpty()) full {
            if (q.isNotEmpty()) EmptyNote(Icons.Rounded.Search, "No folders match \"$q\"", "Try another name.")
            else EmptyNote(Icons.Rounded.FolderOpen, "No photos yet", "Photos in your Pictures and Camera folders show up here.")
        }
        items(sorted, key = { it.dir.absolutePath }) { c ->
            val isSel = c.dir.absolutePath in selected
            CollectionCard(
                c, isSel, selecting,
                onClick = {
                    if (selecting) { if (isSel) selected.remove(c.dir.absolutePath) else selected.add(c.dir.absolutePath) }
                    else openPath = c.dir.absolutePath
                },
                onHold = { if (isSel) selected.remove(c.dir.absolutePath) else selected.add(c.dir.absolutePath) },
            )
        }
        if (binCount > 0 && !selecting) full { BinEntry(binCount) { showBin = true } }
    }

    when (ask) {
        "convert" -> {
            val n = picked.sumOf { it.toConvert }
            ConfirmDialog(
                title = "Convert ${plural(n, "photo")} to WebP?",
                text = "From ${foldersText(picked)}. " + convertNote(ctx, n),
                confirm = "Convert",
                onConfirm = {
                    ask = null
                    convert(picked.map { it.dir }, emptyList(), n)
                    selected.clear()
                },
                onDismiss = { ask = null },
            )
        }
        "delete" -> {
            val n = picked.sumOf { it.images.size }
            ConfirmDialog(
                title = "Delete ${plural(picked.size, "folder")}?",
                text = "${plural(n, "photo")} in ${foldersText(picked)} move to Recently deleted, where you can restore them for 30 days." +
                    otherFilesNote(picked),
                confirm = "Delete",
                danger = true,
                onConfirm = {
                    ask = null
                    deleteFolders(picked)
                    selected.clear()
                },
                onDismiss = { ask = null },
            )
        }
    }
}

private fun LazyGridScope.full(content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectionCard(c: Collection, isSel: Boolean, selecting: Boolean, onClick: () -> Unit, onHold: () -> Unit) {
    val ctx = LocalContext.current
    val scale by animateFloatAsState(if (isSel) 0.92f else 1f, label = "card")
    Column(Modifier.scale(scale).clip(RoundedCornerShape(22.dp)).combinedClickable(onClick = onClick, onLongClick = onHold)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (isSel) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(22.dp)) else Modifier),
        ) {
            AsyncImage(
                model = c.cover, contentDescription = c.name,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.35f to Color.Transparent),
                ),
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            ) {
                Text(
                    "${c.images.size} · ${Formatter.formatShortFileSize(ctx, c.totalBytes)}",
                    color = Color.White, style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            if (selecting) {
                SelectMark(isSel, Modifier.align(Alignment.TopStart).padding(8.dp))
            } else if (c.byPixPress) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(8.dp).size(26.dp).background(AccentGlow, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.AutoAwesome, "Sorted by PixPress", tint = Color.White, modifier = Modifier.size(15.dp)) }
            }
        }
        Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
            Text(c.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (c.toConvert > 0) {
                Text(
                    "${c.toConvert} to convert", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Medium, maxLines = 1,
                )
            } else if (c.path.isNotBlank()) {
                Text(c.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun FolderView(
    pad: PaddingValues,
    c: Collection,
    progress: Progress?,
    onBack: () -> Unit,
    onDelete: (List<File>) -> Unit,
    onDeleteFolder: () -> Unit,
    /** files == null means the whole folder. */
    onConvert: (files: List<File>?, count: Int) -> Unit,
) {
    val ctx = LocalContext.current
    val selected = remember(c.dir) { mutableStateListOf<String>() }
    var viewer by rememberSaveable(c.dir.absolutePath) { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableStateOf(PhotoSort.NEWEST) }
    var columns by rememberSaveable { mutableIntStateOf(3) }
    var menu by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<String?>(null) }
    val selecting = selected.isNotEmpty()

    val photos = remember(c.images, sort) {
        when (sort) {
            PhotoSort.NEWEST -> c.images.sortedByDescending { it.lastModified() }
            PhotoSort.OLDEST -> c.images.sortedBy { it.lastModified() }
            PhotoSort.LARGEST -> c.images.sortedByDescending { it.length() }
            PhotoSort.NAME -> c.images.sortedBy { it.name.lowercase() }
        }
    }
    val byDate = sort == PhotoSort.NEWEST || sort == PhotoSort.OLDEST
    val pickedFiles = photos.filter { it.absolutePath in selected }

    BackHandler {
        when {
            viewer != null -> viewer = null
            selecting -> selected.clear()
            else -> onBack()
        }
    }

    val viewing = viewer
    if (viewing != null) {
        Viewer(
            photos, photos.indexOfFirst { it.absolutePath == viewing }.coerceAtLeast(0),
            onClose = { viewer = null },
            onDelete = { f -> onDelete(listOf(f)) },
            onConvert = { f -> onConvert(listOf(f), 1) },
        )
        return
    }

    Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding())) {
        Box(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
            if (selecting) {
                SelectionBar(
                    count = selected.size, noun = "photo",
                    onCancel = { selected.clear() },
                    onSelectAll = {
                        if (selected.size == photos.size) selected.clear()
                        else { selected.clear(); selected.addAll(photos.map { it.absolutePath }) }
                    },
                ) {
                    IconButton(onClick = { Gallery.share(ctx, pickedFiles) }) { Icon(Icons.Rounded.Share, "Share") }
                    if (pickedFiles.any { Scanner.canConvert(it) }) {
                        IconButton(onClick = { ask = "convert-picked" }) { Icon(Icons.Rounded.Compress, "Convert") }
                    }
                    IconButton(onClick = { ask = "delete-picked" }) { Icon(Icons.Rounded.Delete, "Delete") }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${c.images.size} photos · ${Formatter.formatShortFileSize(ctx, c.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { columns = if (columns >= 5) 2 else columns + 1 }) { Icon(Icons.Rounded.GridView, "Change grid size") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            Text(
                                "Sort", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                            PhotoSort.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.label, fontWeight = if (s == sort) FontWeight.SemiBold else FontWeight.Normal) },
                                    leadingIcon = {
                                        if (s == sort) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                        else Spacer(Modifier.size(24.dp))
                                    },
                                    onClick = { sort = s; menu = false },
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Select all") },
                                leadingIcon = { Icon(Icons.Rounded.SelectAll, null) },
                                onClick = { menu = false; selected.clear(); selected.addAll(photos.map { it.absolutePath }) },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete folder", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; ask = "delete-folder" },
                            )
                        }
                    }
                }
            }
        }

        if (progress != null) Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { ConvertBanner(progress) }

        if (!selecting && c.toConvert > 0 && progress == null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${plural(c.toConvert, "photo")} here can be made smaller",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(onClick = { ask = "convert-folder" }) {
                    Icon(Icons.Rounded.Compress, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Convert")
                }
            }
        }

        AnimatedVisibility(!selecting, enter = fadeIn(), exit = fadeOut()) {
            Text(
                "Tap to view. Press and hold to select.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp),
            )
        }

        val groups: List<Pair<String?, List<File>>> = remember(photos, byDate) {
            if (byDate) photos.groupBy { dayLabel(ctx, it.lastModified()) }.map { it.key to it.value }
            else listOf(null to photos)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            groups.forEach { (label, files) ->
                if (label != null) {
                    item(key = "h:$label", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (selecting) {
                                val paths = files.map { it.absolutePath }
                                val all = selected.containsAll(paths)
                                TextButton(onClick = { if (all) selected.removeAll(paths) else selected.addAll(paths.filter { it !in selected }) }) {
                                    Text(if (all) "Unselect" else "Select")
                                }
                            }
                        }
                    }
                }
                items(files, key = { it.absolutePath }) { f ->
                    val isSel = f.absolutePath in selected
                    Thumb(
                        f, isSel, selecting,
                        onTap = {
                            if (selecting) { if (isSel) selected.remove(f.absolutePath) else selected.add(f.absolutePath) }
                            else viewer = f.absolutePath
                        },
                        onHold = { if (isSel) selected.remove(f.absolutePath) else selected.add(f.absolutePath) },
                    )
                }
            }
        }
    }

    when (ask) {
        "convert-folder" -> ConfirmDialog(
            title = "Convert ${plural(c.toConvert, "photo")} in ${c.name}?",
            text = convertNote(ctx, c.toConvert),
            confirm = "Convert",
            onConfirm = { ask = null; onConvert(null, c.toConvert) },
            onDismiss = { ask = null },
        )
        "convert-picked" -> {
            val files = pickedFiles.filter { Scanner.canConvert(it) }
            val skipped = pickedFiles.size - files.size
            ConfirmDialog(
                title = "Convert ${plural(files.size, "photo")} to WebP?",
                text = convertNote(ctx, files.size) +
                    (if (skipped > 0) " ${plural(skipped, "photo")} already WebP or GIF stay as they are." else ""),
                confirm = "Convert",
                onConfirm = { ask = null; onConvert(files, files.size); selected.clear() },
                onDismiss = { ask = null },
            )
        }
        "delete-picked" -> ConfirmDialog(
            title = "Delete ${plural(pickedFiles.size, "photo")}?",
            text = "They move to Recently deleted, where you can restore them for 30 days.",
            confirm = "Delete",
            danger = true,
            onConfirm = { ask = null; onDelete(pickedFiles); selected.clear() },
            onDismiss = { ask = null },
        )
        "delete-folder" -> ConfirmDialog(
            title = "Delete folder ${c.name}?",
            text = "All ${plural(c.images.size, "photo")} move to Recently deleted, where you can restore them for 30 days." +
                otherFilesNote(listOf(c)),
            confirm = "Delete",
            danger = true,
            onConfirm = { ask = null; onDeleteFolder() },
            onDismiss = { ask = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Thumb(f: File, isSel: Boolean, selecting: Boolean, onTap: () -> Unit, onHold: () -> Unit, badge: String? = null) {
    val scale by animateFloatAsState(if (isSel) 0.86f else 1f, label = "thumb")
    val shape = RoundedCornerShape(if (isSel) 16.dp else 8.dp)
    Box(Modifier.aspectRatio(1f).combinedClickable(onClick = onTap, onLongClick = onHold)) {
        AsyncImage(
            model = f, contentDescription = f.name, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().scale(scale).clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (isSel) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
        )
        if (selecting) SelectMark(isSel, Modifier.align(Alignment.TopStart).padding(6.dp))
        if (badge != null) {
            Surface(
                shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            ) {
                Text(badge, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
    }
}

@Composable
private fun SelectMark(isSel: Boolean, modifier: Modifier) {
    Icon(
        if (isSel) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        if (isSel) "Selected" else "Not selected",
        tint = if (isSel) MaterialTheme.colorScheme.primary else Color.White,
        modifier = modifier.size(24.dp)
            .background(if (isSel) Color.White else Color.Black.copy(alpha = 0.25f), CircleShape),
    )
}

@Composable
private fun SelectionBar(
    count: Int,
    noun: String,
    onCancel: () -> Unit,
    onSelectAll: () -> Unit,
    actions: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, "Cancel") }
        Text(plural(count, noun) + " selected", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        IconButton(onClick = onSelectAll) { Icon(Icons.Rounded.SelectAll, "Select all") }
        actions()
    }
}

@Composable
private fun ConvertBanner(p: Progress) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            if (p.total > 0) "Converting ${p.done} of ${p.total}" else "Getting ready to convert…",
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        if (p.total > 0) LinearProgressIndicator(progress = { p.done.toFloat() / p.total }, modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(Modifier.fillMaxWidth())
        p.name?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun BinEntry(count: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.DeleteSweep, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Recently deleted", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("${plural(count, "photo")} · kept for 30 days", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
    }
}

/** Recently deleted: restore photos or delete them for good. */
@Composable
private fun BinScreen(pad: PaddingValues, onBack: () -> Unit, onCount: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<BinItem>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val selected = remember { mutableStateListOf<String>() }
    var ask by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reload) {
        val loaded = withContext(Dispatchers.IO) { runCatching { Bin.load(ctx) }.getOrDefault(emptyList()) }
        items = loaded
        val keep = loaded.map { it.file.absolutePath }.toSet()
        selected.retainAll(keep)
        onCount(loaded.size)
    }
    BackHandler { if (selected.isNotEmpty()) selected.clear() else onBack() }

    val all = items.orEmpty()
    val picked = all.filter { it.file.absolutePath in selected }
    val target = picked.ifEmpty { all }

    Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected.isNotEmpty()) {
                IconButton(onClick = { selected.clear() }) { Icon(Icons.Rounded.Close, "Cancel") }
                Text(plural(selected.size, "photo") + " selected", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    if (selected.size == all.size) selected.clear() else { selected.clear(); selected.addAll(all.map { it.file.absolutePath }) }
                }) { Icon(Icons.Rounded.SelectAll, "Select all") }
            } else {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Column(Modifier.weight(1f)) {
                    Text("Recently deleted", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Photos are removed for good after 30 days",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (all.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { ask = "restore" }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Restore, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (picked.isEmpty()) "Restore all" else "Restore")
                }
                Button(
                    onClick = { ask = "forever" }, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(Icons.Rounded.DeleteForever, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (picked.isEmpty()) "Empty" else "Delete")
                }
            }
            Text(
                "Tap photos to pick some, or use the buttons for all.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp),
            )
        }

        when {
            items == null -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            all.isEmpty() -> EmptyNote(Icons.Rounded.DeleteSweep, "Nothing here", "Photos you delete in the Gallery stay here for 30 days.")
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(all, key = { it.file.absolutePath }) { b ->
                    val path = b.file.absolutePath
                    val isSel = path in selected
                    Thumb(
                        b.file, isSel, selected.isNotEmpty(),
                        onTap = { if (isSel) selected.remove(path) else selected.add(path) },
                        onHold = { if (isSel) selected.remove(path) else selected.add(path) },
                        badge = "${b.daysLeft} d",
                    )
                }
            }
        }
    }

    when (ask) {
        "restore" -> ConfirmDialog(
            title = "Restore ${plural(target.size, "photo")}?",
            text = "They go back to the folders they came from.",
            confirm = "Restore",
            onConfirm = {
                ask = null
                val list = target
                scope.launch {
                    val n = withContext(Dispatchers.IO) { Bin.restore(ctx, list) }
                    toast(ctx, "Restored ${plural(n, "photo")}")
                    selected.clear(); reload++
                }
            },
            onDismiss = { ask = null },
        )
        "forever" -> ConfirmDialog(
            title = "Delete ${plural(target.size, "photo")} for good?",
            text = "This can't be undone.",
            confirm = "Delete for good",
            danger = true,
            onConfirm = {
                ask = null
                val list = target
                scope.launch {
                    val n = withContext(Dispatchers.IO) { Bin.deleteForever(ctx, list) }
                    toast(ctx, "Deleted ${plural(n, "photo")} for good")
                    selected.clear(); reload++
                }
            },
            onDismiss = { ask = null },
        )
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (danger) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors(),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** What happens when photos are converted, shown before the user agrees. */
fun convertNote(ctx: Context, count: Int): String {
    val s = Prefs.get(ctx).settings.value
    val where = if (s.organise) " The WebP files go to Pictures › ${Organizer.FOLDER} because Auto-organise is on." else ""
    val them = if (count == 1) "The original is" else "Each original is"
    return "$them deleted only after its WebP is saved and checked. Photos where WebP isn't smaller stay as they are.$where"
}

private fun otherFilesNote(list: List<Collection>): String {
    val other = list.sumOf { Gallery.otherFiles(it.dir) }
    val roots = list.count { it.isRoot }
    return buildString {
        if (other > 0) append(" ${plural(other, "other file")}, like videos, stay where they are.")
        if (roots > 0) append(" The main Pictures or DCIM folder itself stays.")
    }
}

private fun foldersText(list: List<Collection>) = when (list.size) {
    1 -> list[0].name
    2 -> "${list[0].name} and ${list[1].name}"
    else -> "${list[0].name} and ${list.size - 1} more folders"
}

private fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

private fun dayLabel(ctx: Context, t: Long): String = when {
    DateUtils.isToday(t) -> "Today"
    DateUtils.isToday(t + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
    else -> DateUtils.formatDateTime(
        ctx, t,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_WEEKDAY,
    )
}

private fun toast(ctx: Context, text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()

@Composable
private fun EmptyNote(icon: ImageVector, title: String, text: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(72.dp).background(BrandGlow, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

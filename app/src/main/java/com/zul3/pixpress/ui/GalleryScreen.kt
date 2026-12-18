package com.zul3.pixpress.ui

import android.text.format.Formatter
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zul3.pixpress.core.Collection
import com.zul3.pixpress.core.Gallery
import com.zul3.pixpress.core.Storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class SortBy(val label: String) { RECENT("Recent"), LARGEST("Largest"), NAME("Name") }

@Composable
fun GalleryScreen(pad: PaddingValues, resumeTick: Int) {
    val ctx = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var collections by remember { mutableStateOf<List<Collection>?>(null) }
    var openPath by rememberSaveable { mutableStateOf<String?>(null) }
    val hasAccess = remember(resumeTick) { Storage.hasAccess(ctx) }

    LaunchedEffect(resumeTick, refresh, hasAccess) {
        if (!hasAccess) { collections = emptyList(); return@LaunchedEffect }
        collections = withContext(Dispatchers.IO) { runCatching { Gallery.load() }.getOrDefault(emptyList()) }
    }

    val open = collections?.firstOrNull { it.dir.absolutePath == openPath }
    if (open != null) {
        FolderView(pad, open, onBack = { openPath = null })
        return
    }

    var sort by rememberSaveable { mutableStateOf(SortBy.RECENT) }
    val list = collections
    val sorted = when (sort) {
        SortBy.RECENT -> list?.sortedByDescending { it.newest }
        SortBy.LARGEST -> list?.sortedByDescending { it.totalBytes }
        SortBy.NAME -> list?.sortedBy { it.name.lowercase() }
    }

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
        item(span = { GridItemSpan(maxLineSpan) }) {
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
                IconButton(onClick = { collections = null; refresh++ }) { Icon(Icons.Rounded.Refresh, "Refresh") }
            }
        }
        if (!hasAccess) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyNote(Icons.Rounded.PhotoLibrary, "PixPress needs access to your photos", "Go to Home and tap Allow access, then come back here.")
            }
            return@LazyVerticalGrid
        }
        if (sorted == null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            return@LazyVerticalGrid
        }
        if (sorted.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyNote(Icons.Rounded.FolderOpen, "No photos yet", "Photos in your Pictures and Camera folders show up here.")
            }
            return@LazyVerticalGrid
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SortBy.entries.toList()) { s ->
                    FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(s.label) })
                }
            }
        }
        items(sorted, key = { it.dir.absolutePath }) { c ->
            CollectionCard(c) { openPath = c.dir.absolutePath }
        }
    }
}

@Composable
private fun CollectionCard(c: Collection, onClick: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = c.cover, contentDescription = c.name,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
            // Soft shade so the corner badge always reads.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.35f to Color.Transparent),
                ),
            )
            // Corner badge: how many photos and how much space.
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
            if (c.byPixPress) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(8.dp).size(26.dp).background(AccentGlow, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.AutoAwesome, "Sorted by PixPress", tint = Color.White, modifier = Modifier.size(15.dp)) }
            }
        }
        Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
            Text(c.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (c.path.isNotBlank()) {
                Text(c.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderView(pad: PaddingValues, c: Collection, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val selected = remember(c.dir) { mutableStateListOf<String>() }
    var viewer by rememberSaveable(c.dir.absolutePath) { mutableStateOf<Int?>(null) }
    val selecting = selected.isNotEmpty()

    BackHandler {
        when {
            viewer != null -> viewer = null
            selecting -> selected.clear()
            else -> onBack()
        }
    }

    viewer?.let { start ->
        Viewer(c.images, start, onClose = { viewer = null })
        return
    }

    Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding())) {
        // Top bar: folder name, or the selection count with Share.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp).statusBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting) {
                IconButton(onClick = { selected.clear() }) { Icon(Icons.Rounded.Close, "Cancel") }
                Text("${selected.size} selected", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    if (selected.size == c.images.size) selected.clear()
                    else { selected.clear(); selected.addAll(c.images.map { it.absolutePath }) }
                }) { Icon(Icons.Rounded.SelectAll, "Select all") }
                Button(
                    onClick = { Gallery.share(ctx, c.images.filter { it.absolutePath in selected }) },
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            } else {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Column(Modifier.weight(1f)) {
                    Text(c.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${c.images.size} photos · ${Formatter.formatShortFileSize(ctx, c.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        AnimatedVisibility(!selecting, enter = fadeIn(), exit = fadeOut()) {
            Text(
                "Tap to view. Press and hold to select and share.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(108.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(c.images.size, key = { c.images[it].absolutePath }) { i ->
                val f = c.images[i]
                val isSel = f.absolutePath in selected
                fun toggle() { if (isSel) selected.remove(f.absolutePath) else selected.add(f.absolutePath) }
                Thumb(
                    f, isSel, selecting,
                    onTap = { if (selecting) toggle() else viewer = i },
                    onHold = { toggle() },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Thumb(f: File, isSel: Boolean, selecting: Boolean, onTap: () -> Unit, onHold: () -> Unit) {
    val scale by animateFloatAsState(if (isSel) 0.86f else 1f, label = "thumb")
    val shape = RoundedCornerShape(if (isSel) 16.dp else 8.dp)
    Box(
        Modifier.aspectRatio(1f).combinedClickable(onClick = onTap, onLongClick = onHold),
    ) {
        AsyncImage(
            model = f, contentDescription = f.name, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().scale(scale).clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (isSel) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
        )
        if (selecting) {
            Icon(
                if (isSel) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                if (isSel) "Selected" else "Not selected",
                tint = if (isSel) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(24.dp)
                    .background(if (isSel) Color.White else Color.Black.copy(alpha = 0.25f), CircleShape),
            )
        }
    }
}

@Composable
private fun Viewer(images: List<File>, start: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (images.size - 1).coerceAtLeast(0))) { images.size }
    val current = images.getOrNull(pager.currentPage)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { images[it].absolutePath }) { p ->
            AsyncImage(model = images[p], contentDescription = images[p].name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                .statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(current?.name ?: "", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${pager.currentPage + 1} of ${images.size}" + (current?.let { " · " + Formatter.formatShortFileSize(ctx, it.length()) } ?: ""),
                    color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(onClick = { current?.let { Gallery.share(ctx, listOf(it)) } }) {
                Icon(Icons.Rounded.Share, "Share", tint = Color.White)
            }
        }
    }
}

@Composable
private fun EmptyNote(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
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

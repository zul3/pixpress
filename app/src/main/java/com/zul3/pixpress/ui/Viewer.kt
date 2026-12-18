package com.zul3.pixpress.ui

import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zul3.pixpress.core.Gallery
import com.zul3.pixpress.core.PhotoInfo
import com.zul3.pixpress.core.Scanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Full-screen photo viewer: swipe between photos, pinch or double-tap to zoom,
 * tap to hide or show the bars. Share, Info, Delete, Open with, Set as and Convert.
 */
@Composable
fun Viewer(
    images: List<File>,
    start: Int,
    onClose: () -> Unit,
    onDelete: (File) -> Unit,
    onConvert: (File) -> Unit,
) {
    val ctx = LocalContext.current
    if (images.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, images.size - 1)) { images.size }
    val current = images.getOrNull(pager.currentPage.coerceAtMost(images.size - 1))
    var bars by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var askConvert by remember { mutableStateOf(false) }

    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { images[it].absolutePath }) { p ->
            ZoomableImage(images[p], onTap = { bars = !bars })
        }

        AnimatedVisibility(bars, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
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
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More", tint = Color.White) }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Open with") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                            onClick = { menu = false; current?.let { Gallery.openWith(ctx, it) } },
                        )
                        DropdownMenuItem(
                            text = { Text("Set as wallpaper or contact") },
                            leadingIcon = { Icon(Icons.Rounded.Wallpaper, null) },
                            onClick = { menu = false; current?.let { Gallery.setAs(ctx, it) } },
                        )
                        if (current != null && Scanner.canConvert(current)) {
                            DropdownMenuItem(
                                text = { Text("Convert to WebP") },
                                leadingIcon = { Icon(Icons.Rounded.Compress, null) },
                                onClick = { menu = false; askConvert = true },
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(bars, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                    .navigationBarsPadding().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                BarAction(Icons.Rounded.Share, "Share") { current?.let { Gallery.share(ctx, listOf(it)) } }
                BarAction(Icons.Rounded.Info, "Info") { showInfo = true }
                BarAction(Icons.Rounded.Delete, "Delete") { askDelete = true }
            }
        }
    }

    if (showInfo && current != null) InfoSheet(current) { showInfo = false }

    if (askDelete && current != null) {
        ConfirmDialog(
            title = "Delete this photo?",
            text = "It moves to Recently deleted, where you can restore it for 30 days.",
            confirm = "Delete",
            danger = true,
            onConfirm = { askDelete = false; onDelete(current) },
            onDismiss = { askDelete = false },
        )
    }
    if (askConvert && current != null) {
        ConfirmDialog(
            title = "Convert this photo to WebP?",
            text = convertNote(ctx, 1),
            confirm = "Convert",
            onConfirm = { askConvert = false; onConvert(current) },
            onDismiss = { askConvert = false },
        )
    }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) { Icon(icon, label, tint = Color.White) }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

/** One photo that can be pinched, double-tapped and dragged. Swipes go to the pager when not zoomed. */
@Composable
private fun ZoomableImage(file: File, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(o: Offset, s: Float): Offset {
        val maxX = box.width * (s - 1f) / 2f
        val maxY = box.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(file) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { p ->
                        if (scale > 1f) {
                            scale = 1f; offset = Offset.Zero
                        } else {
                            val s = 2.5f
                            val center = Offset(box.width / 2f, box.height / 2f)
                            offset = clamp((center - p) * (s - 1f), s)
                            scale = s
                        }
                    },
                )
            }
            .pointerInput(file) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val newScale = (scale * zoom).coerceIn(1f, 6f)
                            val wanted = offset + pan
                            val clamped = clamp(wanted, newScale)
                            // At the left or right edge with one finger: let the swipe go to the next photo.
                            val pushingPastEdge = fingers == 1 && abs(wanted.x - clamped.x) > 0.5f && abs(pan.x) > abs(pan.y)
                            scale = newScale
                            offset = if (newScale <= 1f) Offset.Zero else clamped
                            if (!pushingPastEdge) event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        AsyncImage(
            model = file, contentDescription = file.name, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale
                translationX = offset.x; translationY = offset.y
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoSheet(f: File, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var info by remember(f) { mutableStateOf<PhotoInfo?>(null) }
    LaunchedEffect(f) { info = withContext(Dispatchers.IO) { runCatching { Gallery.info(f) }.getOrNull() } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
            Text("Details", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            val i = info
            if (i == null) {
                Text("Reading…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                fun date(t: Long) = java.util.Date(t).let { d -> DateFormat.getMediumDateFormat(ctx).format(d) + ", " + DateFormat.getTimeFormat(ctx).format(d) }
                InfoRow("Name", i.name)
                i.taken?.let { InfoRow("Taken", date(it)) }
                InfoRow("Saved", date(i.modified))
                InfoRow("Size", Formatter.formatFileSize(ctx, i.bytes))
                if (i.width > 0) {
                    val mp = i.width.toLong() * i.height / 1_000_000.0
                    InfoRow("Dimensions", "${i.width} × ${i.height}" + if (mp >= 0.1) " (%.1f MP)".format(mp) else "")
                }
                InfoRow("Type", i.type)
                i.camera?.let { InfoRow("Camera", it) }
                InfoRow("Folder", i.folder)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(104.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

package dev.classycam

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

internal val archivePaper = Color(0xfff7f5f0)
internal val archiveInk = Color(0xff1e2521)
internal val archiveMuted = Color(0xff65695e)
internal val archiveAccent = Color(0xff5d694d)
internal val archiveCard = Color(0xffeae7df)
internal val archiveShape = RoundedCornerShape(16.dp)

@Composable
internal fun ArchivePage(content: @Composable ColumnScope.() -> Unit) {
    MaterialTheme(colorScheme = lightColorScheme(
        primary = archiveAccent, onPrimary = Color.White,
        background = archivePaper, surface = archivePaper, onSurface = archiveInk,
        onBackground = archiveInk, surfaceVariant = archiveCard, onSurfaceVariant = archiveMuted,
        outline = archiveMuted, secondaryContainer = archiveCard, onSecondaryContainer = archiveInk
    )) {
        Surface(Modifier.fillMaxSize(), color = archivePaper, contentColor = archiveInk) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 18.dp), content = content)
        }
    }
}

@Composable
internal fun ArchiveHeading(title: String, close: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TextButton(close, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("Back") }
        Spacer(Modifier.width(12.dp))
        Text(title, Modifier.weight(1f), fontSize = 30.sp, fontFamily = FontFamily.Serif,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

private fun memoryDate(time: Long, detailed: Boolean = false): String =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(
        DateTimeFormatter.ofPattern(if (detailed) "MMM d, yyyy · h:mm a" else "MMM d, yyyy")
    )

@Composable
internal fun MemoryGallery(store: MemoryStore, dismiss: () -> Unit) {
    var rollId by rememberSaveable { mutableStateOf<String?>(null) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var editingRoll by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingRoll by rememberSaveable { mutableStateOf<String?>(null) }
    val roll = store.rolls.find { it.id == rollId }
    val asset = store.assets.find { it.uri.toString() == detail }
    val back = {
        when {
            detail != null -> detail = null
            rollId != null -> rollId = null
            else -> dismiss()
        }
    }
    BackHandler(onBack = back)
    ArchivePage {
        if (asset != null) {
            ArchiveHeading("Memory", back)
            MemoryDetail(store, asset, roll, close = { detail = null })
        } else {
            ArchiveHeading(roll?.name ?: "Memory rolls", back) {
                if (roll == null) TextButton({ editingRoll = "" }) { Text("+ New roll") }
            }
            val captures = roll?.let { store.members(it.id) } ?: store.assets.sortedByDescending { it.capturedAt }
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(148.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalItemSpacing = 14.dp,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Column(Modifier.fillMaxWidth()) {
                        if (roll == null) {
                            Text("Little pieces of your days", fontSize = 14.sp, color = archiveMuted)
                            Spacer(Modifier.height(12.dp))
                            if (store.rolls.isNotEmpty()) LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 16.dp)
                            ) {
                                items(store.rolls, key = { it.id }) { item ->
                                    RollCard(store, item) { rollId = item.id }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("All captures", Modifier.weight(1f), fontSize = 20.sp, fontFamily = FontFamily.Serif)
                                Text("${store.assets.size} memories", color = archiveMuted, fontSize = 12.sp)
                            }
                        } else {
                            val active = store.activeRoll?.id == roll.id
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (active) OutlinedButton({ store.selectRoll(null) }) { Text("Stop shooting here") }
                                else Button({ store.selectRoll(roll.id); dismiss() }) { Text("Shoot into this roll") }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (active) Text("Active roll", Modifier.weight(1f), color = archiveAccent, fontSize = 13.sp)
                                else Spacer(Modifier.weight(1f))
                                TextButton({ editingRoll = roll.id }) { Text("Rename") }
                                TextButton({ deletingRoll = roll.id }) { Text("Delete roll") }
                            }
                            Text("${captures.size} memories · ${memoryDate(roll.createdAt)}", color = archiveMuted, fontSize = 12.sp)
                        }
                    }
                }
                if (captures.isEmpty()) item(span = StaggeredGridItemSpan.FullLine) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Nothing here yet.", fontSize = 27.sp, fontFamily = FontFamily.Serif)
                        Spacer(Modifier.height(8.dp))
                        Text("Take a photo and keep a little moment.", color = archiveMuted, fontSize = 13.sp)
                        Spacer(Modifier.height(18.dp))
                        Button({ if (roll != null) store.selectRoll(roll.id); dismiss() }) { Text("Open camera") }
                    }
                }
                items(captures, key = { it.uri.toString() }) { item ->
                    MemoryTile(item) { detail = item.uri.toString() }
                }
            }
        }
        editingRoll?.let { id ->
            val existing = store.rolls.find { it.id == id }
            NameRollDialog(existing?.name.orEmpty(), existing != null, dismiss = { editingRoll = null }) { name ->
                if (existing == null) rollId = store.createRoll(name).id
                else store.renameRoll(existing.id, name)
                editingRoll = null
            }
        }
        deletingRoll?.let { id ->
            AlertDialog(onDismissRequest = { deletingRoll = null },
                title = { Text("Delete this roll?") },
                text = { Text("The collection will disappear. Your photos and videos will stay in Memories and Android Photos.") },
                confirmButton = { TextButton({ store.deleteRoll(id); deletingRoll = null; rollId = null }) { Text("Delete roll") } },
                dismissButton = { TextButton({ deletingRoll = null }) { Text("Cancel") } })
        }
    }
}

@Composable
private fun NameRollDialog(initial: String, edit: Boolean, dismiss: () -> Unit, save: (String) -> Unit) {
    var name by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(if (edit) "Rename roll" else "New memory roll") },
        text = {
            Column {
                Text(if (edit) "Give this collection a new name." else "Name a day, a place, a feeling. New photos will go into this roll.",
                    color = archiveMuted)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(name, { name = it.take(48) }, label = { Text("Roll name") }, singleLine = true)
            }
        },
        confirmButton = { TextButton({ save(name) }, enabled = name.isNotBlank()) { Text(if (edit) "Save" else "Create") } },
        dismissButton = { TextButton(dismiss) { Text("Cancel") } })
}

@Composable
private fun RollCard(store: MemoryStore, roll: MemoryRoll, open: () -> Unit) {
    val cover = store.coverFor(roll.id)
    Column(Modifier.width(156.dp).clip(archiveShape).clickable(onClick = open)) {
        Box(Modifier.fillMaxWidth().height(98.dp).clip(archiveShape).background(archiveCard), contentAlignment = Alignment.Center) {
            if (cover == null) Text("Empty roll", color = archiveMuted, fontFamily = FontFamily.Serif)
            else MemoryImage(cover, "Cover of ${roll.name}", Modifier.fillMaxSize(), max = 320)
        }
        Text(roll.name, Modifier.padding(top = 6.dp), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${store.members(roll.id).size} memories" + if (store.activeRoll?.id == roll.id) " · Active" else "",
            color = archiveMuted, fontSize = 12.sp)
    }
}

@Composable
private fun MemoryTile(asset: MemoryAsset, open: () -> Unit) {
    val thumb by rememberThumbnail(asset, 420)
    val ratio = thumb.bitmap?.let { (it.width.toFloat() / it.height).coerceIn(.66f, 1.6f) } ?: .85f
    Column(Modifier.fillMaxWidth().clip(archiveShape).clickable(onClick = open)) {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(archiveShape).background(archiveCard),
            contentAlignment = Alignment.Center) {
            ThumbnailContent(thumb, "Memory from ${memoryDate(asset.capturedAt)}", Modifier.fillMaxSize())
            if (asset.kind == "motion" || asset.motionUri != null || asset.kind == "video") {
                Text(if (asset.kind == "video") "VIDEO" else "LIVE", Modifier.align(Alignment.TopEnd).padding(8.dp)
                    .background(archiveInk.copy(alpha = .84f), RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 4.dp),
                    color = Color.White, fontSize = 10.sp, letterSpacing = 1.sp)
            }
        }
        Text(asset.cameraName ?: memoryDate(asset.capturedAt), Modifier.padding(top = 6.dp), fontSize = 12.sp,
            color = archiveMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ColumnScope.MemoryDetail(store: MemoryStore, asset: MemoryAsset, roll: MemoryRoll?, close: () -> Unit) {
    val context = LocalContext.current
    var playing by rememberSaveable(asset.uri.toString()) { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }
    val motion = asset.kind == "motion" || asset.motionUri != null
    val movie = asset.kind == "video"
    val media: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.clip(archiveShape).background(archiveCard), contentAlignment = Alignment.Center) {
            if (playing && (motion || movie)) {
                if (motion && asset.motionUri == null) EmbeddedMotion(asset.uri, Modifier.fillMaxSize())
                else Playback(asset.motionUri ?: asset.uri, motion, Modifier.fillMaxSize())
            } else MemoryImage(asset, "Selected memory", Modifier.fillMaxSize(), max = 1280, fit = true)
        }
    }
    val controls: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(asset.cameraName ?: "ClassyCam", fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(memoryDate(asset.capturedAt, true), color = archiveMuted, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (motion || movie) TextButton({ playing = !playing }) {
                    Text(if (playing) "Show still" else if (motion) "Play live" else "Play video")
                }
                TextButton({
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = if (movie) "video/mp4" else "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, asset.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, "Share memory")) }
                }) { Text("Share") }
            }
            Text("Add to rolls", color = archiveMuted, fontSize = 12.sp)
            if (store.rolls.isEmpty()) Text("Create a roll from Memories to organize this photo.", fontSize = 12.sp)
            else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                store.rolls.forEach { item ->
                    val selected = item.id in asset.rollIds
                    FilterChip(selected,
                        { if (selected) store.removeFromRoll(item.id, asset.uri) else store.addToRoll(item.id, asset.uri) },
                        label = { Text(item.name, maxLines = 1) })
                }
            }
            if (roll != null && roll.id in asset.rollIds) TextButton({ store.setCover(roll.id, asset.uri) }) { Text("Use as cover") }
            TextButton({ confirmForget = true }) { Text("Remove from Memories") }
        }
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        if (maxWidth > maxHeight * 1.2f) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            media(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(.8f).fillMaxHeight().verticalScroll(rememberScrollState())) { controls() }
        } else Column(Modifier.fillMaxSize()) {
            media(Modifier.weight(1f).fillMaxWidth())
            Column(Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState())) { controls() }
        }
    }
    if (confirmForget) AlertDialog(onDismissRequest = { confirmForget = false },
        title = { Text("Remove this memory?") },
        text = { Text("This removes it from ClassyCam and all its rolls. The file in Android Photos stays untouched.") },
        confirmButton = { TextButton({ store.forget(asset.uri); close() }) { Text("Remove") } },
        dismissButton = { TextButton({ confirmForget = false }) { Text("Cancel") } })
}

private data class Thumb(val bitmap: Bitmap? = null, val loading: Boolean = true)

@Composable
private fun rememberThumbnail(asset: MemoryAsset, max: Int): State<Thumb> {
    val context = LocalContext.current.applicationContext
    return produceState(Thumb(), asset.uri, asset.kind, max) {
        value = withContext(Dispatchers.IO) { Thumb(loadMemoryThumbnail(context, asset.uri, asset.kind, max), false) }
    }
}

@Composable
private fun MemoryImage(asset: MemoryAsset, description: String, modifier: Modifier, max: Int, fit: Boolean = false) {
    val thumb by rememberThumbnail(asset, max)
    ThumbnailContent(thumb, description, modifier, fit)
}

@Composable
private fun ThumbnailContent(thumb: Thumb, description: String, modifier: Modifier, fit: Boolean = false) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            thumb.bitmap != null -> Image(thumb.bitmap.asImageBitmap(), description, Modifier.fillMaxSize(),
                contentScale = if (fit) ContentScale.Fit else ContentScale.Crop)
            thumb.loading -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = archiveMuted)
            else -> Text("Unavailable", color = archiveMuted, fontSize = 12.sp)
        }
    }
}

private fun loadMemoryThumbnail(context: Context, uri: Uri, kind: String, max: Int): Bitmap? {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= 29) {
        runCatching { resolver.loadThumbnail(uri, Size(max, max), null) }.getOrNull()?.let { return it }
    }
    return runCatching {
        if (kind == "video") {
            val media = MediaMetadataRetriever()
            try {
                media.setDataSource(context, uri)
                if (Build.VERSION.SDK_INT >= 27) {
                    val w = media.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: max
                    val h = media.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: max
                    val scale = minOf(1f, max.toFloat() / maxOf(w, h).coerceAtLeast(1))
                    media.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                } else media.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally { media.release() }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            if (options.outWidth <= 0 || options.outHeight <= 0) return null
            options.inSampleSize = 1
            while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > max) options.inSampleSize *= 2
            options.inJustDecodeBounds = false
            val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
            val exif = runCatching { resolver.openInputStream(uri)?.use { ExifInterface(it) } }.getOrNull()
            val rotation = exif?.rotationDegrees ?: 0
            val flipped = exif?.isFlipped == true
            if (rotation == 0 && !flipped) bitmap
            else {
                val matrix = Matrix().apply {
                    if (flipped) postScale(-1f, 1f)
                    postRotate(rotation.toFloat())
                }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
                    if (it !== bitmap) bitmap.recycle()
                }
            }
        }
    }.getOrNull()
}

@Composable
private fun EmbeddedMotion(uri: Uri, modifier: Modifier) {
    val context = LocalContext.current.applicationContext
    val file = remember(uri) { File(context.cacheDir, "live-preview-${UUID.randomUUID()}.mp4") }
    var extracted by remember(uri) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(uri) {
        try {
            extracted = withContext(Dispatchers.IO) { MotionPhoto.copyVideo(context, uri, file) }
            awaitCancellation()
        } finally { withContext(NonCancellable + Dispatchers.IO) { file.delete() } }
    }
    when (extracted) {
        true -> Playback(Uri.fromFile(file), true, modifier)
        false -> Text("Live motion unavailable", color = archiveMuted)
        null -> CircularProgressIndicator()
    }
}

@Composable
private fun Playback(uri: Uri, loop: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var failed by remember(uri) { mutableStateOf(false) }
    val video = remember(uri, owner, loop) {
        VideoView(context).apply {
            if (!loop) setMediaController(MediaController(context).also { it.setAnchorView(this) })
            setOnPreparedListener { player ->
                player.isLooping = loop
                // Preparation can finish after ON_PAUSE or the view has been removed.
                if (isAttachedToWindow && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) start()
            }
            setOnErrorListener { _, _, _ -> failed = true; true }
            setVideoURI(uri)
        }
    }
    DisposableEffect(video, owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) video.pause() }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            video.setOnPreparedListener(null)
            video.setOnErrorListener(null)
            video.stopPlayback()
        }
    }
    if (failed) Text("This video is unavailable", color = archiveMuted)
    else AndroidView(factory = { video }, modifier = modifier)
}

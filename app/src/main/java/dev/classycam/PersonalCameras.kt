package dev.classycam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val recipePreviewThread = photos.asCoroutineDispatcher()

@Composable
internal fun PersonalCameras(store: MemoryStore, look: Look, current: Settings,
                             apply: (Settings) -> Unit, dismiss: () -> Unit) {
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    val back = { if (editingId != null) editingId = null else dismiss() }
    BackHandler(onBack = back)
    ArchivePage {
        if (editingId != null) {
            val existing = store.cameras.find { it.id == editingId }
            ArchiveHeading(if (existing == null) "Make a camera" else "Edit camera", back)
            RecipeEditor(look, existing, current, Modifier.weight(1f)) { name, settings ->
                val recipe = store.saveCamera(name, settings, existing?.id)
                apply(recipe.settings)
                dismiss()
            }
        } else {
            ArchiveHeading("Personal cameras", dismiss)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text("A look that's yours", fontSize = 25.sp, fontFamily = FontFamily.Serif)
                Spacer(Modifier.height(8.dp))
                Text("Start with your current camera, tune it, and save the recipe for another day.", color = archiveMuted, fontSize = 14.sp)
                Spacer(Modifier.height(16.dp))
                Button({ editingId = "" }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("+ Make a camera") }
                Spacer(Modifier.height(18.dp))
                if (store.cameras.isEmpty()) {
                    Text("Your saved cameras will live here.", fontSize = 13.sp, color = archiveMuted)
                } else store.cameras.forEach { item ->
                    val base = look.presets[item.settings.preset]
                    Surface(Modifier.fillMaxWidth().padding(bottom = 10.dp), shape = archiveShape, color = archiveCard) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(36.dp).clip(CircleShape).background(Color(base.body)))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, color = archiveInk, fontSize = 18.sp, fontWeight = FontWeight.Medium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${base.name} · ${(item.settings.intensity * 100).roundToInt()}% look",
                                        color = archiveMuted, fontSize = 12.sp)
                                }
                                if (item.id == store.activeCamera?.id) Text("IN USE", color = archiveAccent, fontSize = 10.sp,
                                    letterSpacing = 1.sp)
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End) {
                                TextButton({ deletingId = item.id }) { Text("Delete") }
                                TextButton({ editingId = item.id }) { Text("Edit") }
                                Button({
                                    store.selectCamera(item.id)?.let { apply(it.settings) }
                                    dismiss()
                                }) { Text("Use") }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        deletingId?.let { id ->
            AlertDialog(onDismissRequest = { deletingId = null },
                title = { Text("Delete this camera?") },
                text = { Text("Only the saved recipe is removed. All existing photos and memories stay exactly as they are.") },
                confirmButton = { TextButton({ store.deleteCamera(id); deletingId = null }) { Text("Delete") } },
                dismissButton = { TextButton({ deletingId = null }) { Text("Cancel") } })
        }
    }
}

@Composable
private fun RecipeEditor(look: Look, existing: PersonalCamera?, current: Settings, modifier: Modifier,
                         save: (String, Settings) -> Unit) {
    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var draft by rememberSaveable(existing?.id) { mutableStateOf(existing?.settings ?: current) }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 22.dp)) {
        RecipePreview(look, draft)
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(name, { name = it.take(48) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Camera name") }, placeholder = { Text("Cloudy Sundays") })
        Spacer(Modifier.height(18.dp))
        Text("Base camera", fontFamily = FontFamily.Serif, fontSize = 22.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            look.presets.forEachIndexed { index, preset ->
                FilterChip(draft.preset == index, { draft = draft.copy(preset = index, manualZoom = null) },
                    label = { Text(preset.name) })
            }
        }
        Text(look.presets[draft.preset].description, color = archiveMuted, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        RecipeAmount("Look intensity", draft.intensity) { draft = draft.withIntensity(it) }
        RecipeAmount("Face glow", draft.glow) { draft = draft.copy(glow = it) }
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        RecipeSwitch("Film grain", "Texture and color noise", draft.noise) { draft = draft.copy(noise = it) }
        RecipeSwitch("Date stamp", "Print the date into a photo", draft.stamp) { draft = draft.copy(stamp = it) }
        RecipeSwitch("Adaptive color", "Respond to the light in a scene", draft.adaptive) { draft = draft.copy(adaptive = it) }
        RecipeSwitch("Night assist", "Lift detail in darker scenes", draft.nightAssist) { draft = draft.copy(nightAssist = it) }
        RecipeSwitch("Match lens", "Keep the camera's character and framing", draft.matchLens) {
            draft = draft.copy(matchLens = it, manualZoom = null)
        }
        Spacer(Modifier.height(16.dp))
        Button({ save(name, draft) }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = name.isNotBlank()) {
            Text("Save & use camera")
        }
    }
}

@Composable
private fun RecipeAmount(title: String, value: Float, change: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontWeight = FontWeight.Medium, fontSize = 14.sp)
        Text("${(value * 100).roundToInt()}%", color = archiveMuted, fontSize = 13.sp)
    }
    Slider(value, change, Modifier.fillMaxWidth().semantics { contentDescription = title })
}

@Composable
private fun RecipeSwitch(title: String, subtitle: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(subtitle, color = archiveMuted, fontSize = 12.sp)
        }
        Switch(checked, change, Modifier.semantics { contentDescription = title })
    }
}

@Composable
private fun RecipePreview(look: Look, settings: Settings) {
    val latest by rememberUpdatedState(settings)
    var original by remember { mutableStateOf<Bitmap?>(null) }
    var styled by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf(false) }
    var before by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(look) {
        try {
            withContext(recipePreviewThread) {
                // Bundled, credited trial photograph; this never opens the user's photo library.
                val file = "trial/01.jpg"
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                look.app.assets.open(file).use { BitmapFactory.decodeStream(it, null, options) }
                options.inSampleSize = 1
                while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 640) options.inSampleSize *= 2
                options.inJustDecodeBounds = false
                val source = look.app.assets.open(file).use {
                    checkNotNull(BitmapFactory.decodeStream(it, null, options))
                }
                original = source
                val bounds = Rect(0, 0, source.width, source.height)
                Renderer(look, live = false).use { renderer ->
                    snapshotFlow { latest }.conflate().collect { current ->
                        styled = renderer.photo(source, bounds, 0, false, current, current.label())
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { error = true }
    }
    val photo = if (before) original else styled
    Box(Modifier.fillMaxWidth().height(188.dp).clip(archiveShape).background(archiveCard),
        contentAlignment = Alignment.Center) {
        when {
            photo != null -> Image(photo.asImageBitmap(), if (before) "Original sample photo" else "Styled sample photo",
                Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            error -> Text("Preview unavailable. Your settings can still be saved.", color = archiveMuted, fontSize = 13.sp)
            else -> CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Sample photo · preview", Modifier.weight(1f), color = archiveMuted, fontSize = 12.sp)
        TextButton({ before = !before }, enabled = original != null) { Text(if (before) "Show look" else "See before") }
    }
}

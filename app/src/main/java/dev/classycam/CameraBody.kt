package dev.classycam

import androidx.annotation.DrawableRes
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val charcoal = Color(0xFF151917)
private val deck = Color(0xFF202522)
private val key = Color(0xFF303632)
private val ivory = Color(0xFFF7F5EF)
private val olive = Color(0xFFD0DEAD)
private val secondary = Color(0xFFBAC1B9)
private val forest = Color(0xFF45553A)
private val inkSoft = Color(0xFF525A51)
private val smooth = RoundedCornerShape(12.dp)

@Composable
private fun Label(text: String, color: Color = secondary) {
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, color = color,
        fontSize = 10.sp, lineHeight = 13.sp, fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium, letterSpacing = .65.sp)
}

@Composable
internal fun CameraBody(
    covered: Boolean, rail: @Composable (Boolean) -> Unit,
    finder: @Composable (Modifier) -> Unit, controls: @Composable () -> Unit
) {
    val accessible = if (covered) Modifier.clearAndSetSemantics {} else Modifier
    BoxWithConstraints(accessible.fillMaxSize().background(charcoal).safeDrawingPadding()) {
        val wide = maxWidth > maxHeight
        val frame: @Composable (Modifier) -> Unit = { area ->
            Box(area.background(Color.Black), contentAlignment = Alignment.Center) {
                finder(Modifier.aspectRatio(if (wide) 4 / 3f else 3 / 4f))
            }
        }
        if (wide) {
            val panelWidth = (maxWidth * .29f).coerceIn(204.dp, 272.dp)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(56.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly) { rail(true) }
                frame(Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.width(panelWidth).fillMaxHeight().background(deck)) { controls() }
            }
        } else {
            val deckHeight = (maxHeight * .34f).coerceIn(232.dp, 268.dp)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.SpaceEvenly) { rail(false) }
                frame(Modifier.weight(1f).fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(deckHeight)
                    .background(deck), contentAlignment = Alignment.Center) { controls() }
            }
        }
    }
}

@Composable
internal fun CameraKey(
    icon: Int, text: String, description: String, enabled: Boolean, lit: Boolean = false,
    onMetal: Boolean = false, onClick: () -> Unit
) {
    val tint = if (lit) olive else ivory
    Column(Modifier.size(56.dp, 52.dp).clip(smooth)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = description }
        .alpha(if (enabled) 1f else .48f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(29.dp).background(when {
            lit -> forest
            onMetal -> key
            else -> Color.Transparent
        }, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = tint)
        }
        Text(text, maxLines = 1, color = tint, fontSize = 9.sp, lineHeight = 12.sp,
            fontWeight = FontWeight.Medium, letterSpacing = .35.sp)
    }
}

@Composable
private fun Choice(text: String, selected: Boolean, enabled: Boolean, click: () -> Unit) {
    Box(Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
        .clip(RoundedCornerShape(50)).selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = click),
        contentAlignment = Alignment.Center) {
        Text(text, Modifier.background(if (selected) ivory else Color.Transparent, CircleShape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
            color = if (selected) charcoal else secondary, fontSize = 12.sp,
            lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ModeSwitch(video: Boolean, enabled: Boolean, switch: (Boolean) -> Unit,
    openRolls: (() -> Unit)?, activeRollName: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (openRolls == null) {
            Text("ClassyCam", Modifier.weight(1f), color = ivory, maxLines = 1,
                overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Serif,
                fontSize = 18.sp, lineHeight = 22.sp)
        } else {
            Column(Modifier.weight(1f).heightIn(min = 48.dp).clip(smooth)
                .clickable(enabled = enabled, role = Role.Button, onClick = openRolls)
                .semantics { contentDescription = "Open memory rolls"
                    activeRollName?.let { stateDescription = it } },
                verticalArrangement = Arrangement.Center) {
                Label("MEMORY ROLLS", olive)
                Text(activeRollName ?: "Library", color = ivory, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            }
        }
        Row(Modifier.selectableGroup()) {
            Choice("Photo", !video, enabled) { if (video) switch(false) }
            Choice("Video", video, enabled) { if (!video) switch(true) }
        }
    }
}

@Composable
private fun Arrow(forward: Boolean, enabled: Boolean, action: () -> Unit) {
    Box(Modifier.width(48.dp).fillMaxHeight().alpha(if (enabled) 1f else .45f)
        .clickable(enabled = enabled, role = Role.Button, onClick = action)
        .semantics { contentDescription = if (forward) "Next camera" else "Previous camera" },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(18.dp)) {
            val x = if (forward) 2.4.dp.toPx() else -2.4.dp.toPx()
            for (i in listOf(-1f, 1f)) drawLine(secondary, center + Offset(x, 0f),
                center + Offset(-x, i * 5.dp.toPx()), 1.6.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun Selector(model: Preset, active: Int, count: Int, busy: Boolean, activeCameraName: String?,
    choose: (Int) -> Unit, showAll: () -> Unit) {
    val name = activeCameraName ?: model.name
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Arrow(false, !busy) { choose((active + count - 1) % count) }
        Column(Modifier.weight(1f).fillMaxHeight().clickable(!busy, role = Role.Button, onClick = showAll)
            .semantics { contentDescription = if (activeCameraName == null) "Choose camera, ${model.name}, ${model.description}"
                else "Choose camera, $name, based on ${model.name}" },
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Label(if (activeCameraName == null) "CAMERA ${active + 1}/$count" else "BASE  /  ${model.name}", olive)
            BasicText(name, maxLines = 1, autoSize = TextAutoSize.StepBased(13.sp, 24.sp),
                style = TextStyle(color = ivory, fontFamily = FontFamily.Serif))
        }
        Arrow(true, !busy) { choose((active + 1) % count) }
    }
}

@Composable
internal fun CameraDeck(
    presets: List<Preset>, settings: Settings, busy: Boolean, ready: Boolean, countdown: Int, saving: Boolean,
    canFlip: Boolean, gallery: Boolean, change: (Settings) -> Unit, choose: (Int) -> Unit, showAll: () -> Unit,
    shutter: () -> Unit, flip: () -> Unit, openPhoto: () -> Unit, closePhoto: () -> Unit,
    video: Boolean, movie: MovieCapture?, switch: (Boolean) -> Unit, mic: Boolean, toggleMic: () -> Unit,
    zoom: (Float) -> Unit, openRolls: (() -> Unit)? = null, activeRollName: String? = null,
    activeCameraName: String? = null
) {
    var tuning by rememberSaveable { mutableStateOf(false) }
    val model = presets[settings.preset]
    val recording = movie?.active == true
    val stopping = movie?.stopping == true
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val narrow = maxWidth < 280.dp
        Column(Modifier.widthIn(max = 460.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = if (narrow) 8.dp else 16.dp),
            verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
            if (!gallery) ModeSwitch(video, !busy, switch, openRolls, activeRollName)
            Box(Modifier.fillMaxWidth().height(if (tuning) 100.dp else 56.dp)
                .clip(smooth).background(key), contentAlignment = Alignment.Center) {
                if (tuning) Column {
                    Amount("Intensity", settings.intensity, !busy) { change(settings.withIntensity(it)) }
                    Amount("Face glow", settings.glow, !busy) { change(settings.copy(glow = it)) }
                } else Selector(model, settings.preset, presets.size, busy, activeCameraName, choose, showAll)
            }
            Row(Modifier.fillMaxWidth().height(80.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly) {
                if (video) CameraKey(if (mic) R.drawable.mic else R.drawable.muted,
                    if (mic) "MIC ON" else "MIC OFF", if (mic) "Mute microphone" else "Enable microphone",
                    !busy, lit = mic, onMetal = true, onClick = toggleMic)
                else CameraKey(R.drawable.gallery, "IMPORT", "Choose gallery photo", !busy, onMetal = true, onClick = openPhoto)
                val enabled = (ready || countdown > 0 || recording) && !saving && !stopping
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                Box(Modifier.size(68.dp).clip(CircleShape)
                    .clickable(interaction, null, enabled, role = Role.Button, onClick = shutter)
                    .semantics { contentDescription = when {
                        saving -> "Saving photo"
                        stopping -> "Saving video"
                        gallery -> "Save copy"
                        countdown > 0 -> "Cancel timer"
                        recording -> "Stop recording"
                        video -> "Record video"
                        else -> "Take photo"
                    } }, contentAlignment = Alignment.Center) {
                    ShutterDial(pressed, enabled, Modifier.fillMaxSize(), video)
                    when {
                        saving || stopping -> CircularProgressIndicator(Modifier.size(24.dp), color = charcoal)
                        recording -> Box(Modifier.size(20.dp).background(ivory, RoundedCornerShape(4.dp)))
                        gallery -> Text("SAVE", textAlign = TextAlign.Center, fontSize = 10.sp,
                            color = charcoal, fontWeight = FontWeight.Bold)
                        countdown > 0 -> Box(Modifier.size(17.dp).background(charcoal, RoundedCornerShape(3.dp)))
                    }
                }
                if (gallery) CameraKey(R.drawable.close, "CLOSE", "Close photo", !saving, onMetal = true, onClick = closePhoto)
                else CameraKey(R.drawable.flip, "FLIP", "Switch camera", canFlip && !busy, onMetal = true, onClick = flip)
            }
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!gallery) ZoomKey(false, !busy || recording, zoom)
                Row(Modifier.weight(1f).fillMaxHeight().clip(smooth)
                    .clickable(!busy, role = Role.Button) { tuning = !tuning }
                    .semantics { contentDescription = if (tuning) "Done tuning" else "Tune intensity and face glow" },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(painterResource(R.drawable.sliders), null, Modifier.size(15.dp), tint = olive)
                    Spacer(Modifier.width(5.dp))
                    Label(if (tuning) "DONE" else if (narrow) "TUNE" else
                        "TUNE ${(settings.intensity * 100).roundToInt()}%", ivory)
                }
                if (!gallery) ZoomKey(true, !busy || recording, zoom)
            }
        }
    }
}

@Composable
private fun ZoomKey(tele: Boolean, enabled: Boolean, zoom: (Float) -> Unit) {
    Box(Modifier.width(48.dp).fillMaxHeight().clip(smooth)
        .clickable(enabled, role = Role.Button) { zoom(if (tele) .25f else -.25f) }
        .semantics { contentDescription = if (tele) "Zoom in" else "Zoom out" },
        contentAlignment = Alignment.Center) {
        Label(if (tele) "T +" else "− W", if (enabled) ivory else secondary.copy(alpha = .48f))
    }
}

// Crops from the project's reference contact sheet; compare identical scenes for every look.
@DrawableRes
private fun swatch(name: String, portrait: Boolean): Int? = when (name) {
    "Five" -> if (portrait) R.drawable.look_five_portrait else R.drawable.look_five_valley
    "Six" -> if (portrait) R.drawable.look_six_portrait else R.drawable.look_six_valley
    "Amber" -> if (portrait) R.drawable.look_amber_portrait else R.drawable.look_amber_valley
    "Silver" -> if (portrait) R.drawable.look_silver_portrait else R.drawable.look_silver_valley
    "Party" -> if (portrait) R.drawable.look_party_portrait else R.drawable.look_party_valley
    "Glow" -> if (portrait) R.drawable.look_glow_portrait else R.drawable.look_glow_valley
    "Midnight" -> if (portrait) R.drawable.look_midnight_portrait else R.drawable.look_midnight_valley
    "Throwback" -> if (portrait) R.drawable.look_throwback_portrait else R.drawable.look_throwback_valley
    else -> null
}

@Composable
internal fun CameraShelf(presets: List<Preset>, active: Int, choose: (Int) -> Unit,
    openPersonal: (() -> Unit)? = null, dismiss: () -> Unit) {
    var portrait by rememberSaveable { mutableStateOf(false) }
    var credits by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(ivory).pointerInput(Unit) { detectTapGestures {} }
        .safeDrawingPadding().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("CLASSYCAM  /  STUDIO", forest)
                Text("Cameras", fontFamily = FontFamily.Serif, fontSize = 28.sp,
                    lineHeight = 32.sp, color = charcoal)
            }
            if (openPersonal != null) TextButton(openPersonal) { Text("Personal cameras", color = forest) }
            IconButton(dismiss) {
                Icon(painterResource(R.drawable.close), "Close cameras", tint = charcoal)
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Label("COMPARE", inkSoft)
            Row(Modifier.selectableGroup().padding(start = 6.dp)) {
                for (face in listOf(false, true)) {
                    val activeScene = portrait == face
                    Box(Modifier.heightIn(min = 48.dp).widthIn(min = 64.dp).clip(smooth)
                        .selectable(activeScene, role = Role.RadioButton) { portrait = face },
                        contentAlignment = Alignment.Center) {
                        Text(if (face) "Portrait" else "Valley",
                            Modifier.background(if (activeScene) charcoal else Color.Transparent, CircleShape)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            fontSize = 12.sp, color = if (activeScene) ivory else inkSoft)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton({ credits = true }) {
                Text("ⓘ", Modifier.semantics { contentDescription = "About preview photos" },
                    color = inkSoft, fontSize = 17.sp)
            }
        }
        LazyVerticalGrid(columns = GridCells.Adaptive(144.dp),
            modifier = Modifier.fillMaxSize().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 18.dp)) {
            items(presets.size, key = { presets[it].name }) { index ->
                val model = presets[index]
                val selected = index == active
                val image = swatch(model.name, portrait)
                Column(Modifier.fillMaxWidth().clip(smooth).background(Color.White)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { choose(index) })) {
                    Box(Modifier.fillMaxWidth().aspectRatio(if (portrait) 1.48f else 1.85f)
                        .background(key), contentAlignment = Alignment.Center) {
                        if (image != null) Image(painterResource(image), null, Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop)
                        else CameraMiniature(model, Modifier.fillMaxHeight().padding(8.dp))
                        if (selected) Text("SELECTED", Modifier.align(Alignment.TopStart).padding(8.dp)
                            .background(charcoal, CircleShape).padding(horizontal = 8.dp, vertical = 3.dp),
                            color = ivory, fontSize = 9.sp, fontWeight = FontWeight.SemiBold,
                            letterSpacing = .4.sp)
                    }
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(model.name, Modifier.weight(1f), color = charcoal,
                                fontFamily = FontFamily.Serif, fontSize = 20.sp, lineHeight = 24.sp)
                            Label("${model.mm} mm", forest)
                        }
                        Text(model.description, color = inkSoft, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                }
            }
        }
    }
    if (credits) AlertDialog(onDismissRequest = { credits = false },
        title = { Text("Preview photos") },
        text = { Text("The same two photographs are shown through each camera at full intensity and 40% face glow. " +
            "The valley includes simulated lens framing; the portrait keeps its original framing.\n\n" +
            "Main Kullu valley • Himalayanvision, CC BY 4.0 (creativecommons.org/licenses/by/4.0/).\n\n" +
            "Kenyan navy Captain, 2010 • Maria Lohmeyer, U.S. Navy, public domain.\n\n" +
            "Both photographs are from Wikimedia Commons and have been graded, cropped and resized.") },
        confirmButton = { TextButton({ credits = false }) { Text("Done") } })
}

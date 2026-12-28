package dev.classycam

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val aluminum = Brush.verticalGradient(listOf(Color(0xfffbf8ee), Color(0xffd8d6cd),
    Color(0xffc8c5bc), Color(0xffe2dfd6), Color(0xffaaa89f)))
private val bevel = Brush.verticalGradient(listOf(Color(0xff21201f), Color(0xff696864), Color.White))
private val button = Brush.verticalGradient(listOf(Color(0xff60605e), Color(0xff353533), Color(0xff222221)))
private val bezel = RoundedCornerShape(14.dp)
private val inset = RoundedCornerShape(12.dp)

@Composable
private fun Readout(text: String, color: Color, maxSize: Int) {
    BasicText(text, maxLines = 1, autoSize = TextAutoSize.StepBased(8.sp, maxSize.sp),
        style = TextStyle(color = color, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold))
}

@Composable
internal fun CameraBody(
    covered: Boolean, rail: @Composable (Boolean) -> Unit, finder: @Composable (Modifier) -> Unit, controls: @Composable () -> Unit
) {
    val accessible = if (covered) Modifier.clearAndSetSemantics {} else Modifier
    BoxWithConstraints(accessible.fillMaxSize().background(aluminum).drawBehind {
        for (y in 0 until size.height.toInt() step 3) {
            val tint = if (y % 2 == 0) Color.White else Color.Black
            drawLine(tint.copy(alpha = .025f), Offset(0f, y.toFloat()), Offset(size.width, y.toFloat()))
        }
    }.safeDrawingPadding()) {
        val wide = maxWidth > maxHeight
        val frame = @Composable { area: Modifier ->
            Box(area, contentAlignment = Alignment.Center) {
                Box(Modifier.padding(7.dp).background(bevel, bezel).padding(2.dp)
                    .clip(inset).background(ink).padding(6.dp)) {
                    finder(Modifier.aspectRatio(if (wide) 4 / 3f else 3 / 4f).clip(RoundedCornerShape(5.dp)))
                }
            }
        }
        if (wide) {
            val panelWidth = (maxWidth - 68.dp - (maxHeight - 30.dp) * 4 / 3 - 30.dp).coerceIn(236.dp, 328.dp)
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(68.dp).fillMaxHeight().background(ink).verticalScroll(rememberScrollState())
                    .padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly) { rail(true) }
                frame(Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.width(panelWidth).fillMaxHeight()) { controls() }
            }
        } else {
            val deckHeight = (maxHeight * .40f).coerceIn(300.dp, 360.dp)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().background(ink).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.SpaceEvenly) { rail(false) }
                frame(Modifier.weight(1f).fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(deckHeight),
                    contentAlignment = Alignment.Center) { controls() }
            }
        }
    }
}

@Composable
internal fun CameraKey(
    icon: Int, text: String, description: String, enabled: Boolean, lit: Boolean = false,
    onMetal: Boolean = false, onClick: () -> Unit
) {
    Column(Modifier.size(58.dp, 62.dp).clip(RoundedCornerShape(10.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = description }
        .alpha(if (enabled) 1f else .44f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(39.dp).background(bevel, CircleShape).padding(1.4.dp)
            .background(button, CircleShape).border(.8.dp, Color.Black, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = if (lit) ember else paper)
        }
        Text(text, Modifier.padding(top = 2.dp), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1,
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            color = when { onMetal -> ink; lit -> ember; else -> paper })
    }
}

@Composable
private fun ModeSwitch(video: Boolean, enabled: Boolean, narrow: Boolean, switch: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(end = 6.dp)) { Wordmark(ink) }
        Row(Modifier.width(if (narrow) 104.dp else 122.dp).fillMaxHeight().padding(vertical = 4.dp)
            .background(bevel, inset).padding(1.dp).background(ink, inset).padding(3.dp)) {
            for (movie in listOf(false, true)) {
                val active = movie == video
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp))
                    .then(if (active) Modifier.background(button) else Modifier)
                    .clickable(enabled, role = Role.RadioButton) { if (!active) switch(movie) }
                    .semantics { selected = active }, contentAlignment = Alignment.Center) {
                    Readout(if (movie) "VIDEO" else "PHOTO", if (active) ember else muted, 11)
                }
            }
        }
    }
}

@Composable
private fun Arrow(forward: Boolean, enabled: Boolean, action: () -> Unit) {
    Box(Modifier.width(44.dp).fillMaxHeight()
        .clickable(enabled, role = Role.Button, onClick = action)
        .semantics { contentDescription = if (forward) "Next camera" else "Previous camera" },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            val x = if (forward) 3.dp.toPx() else -3.dp.toPx()
            for (i in listOf(-1f, 1f)) drawLine(paper, center + Offset(x, 0f),
                center + Offset(-x, i * 7.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun Selector(
    model: Preset, active: Int, count: Int, busy: Boolean, choose: (Int) -> Unit, showAll: () -> Unit
) {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Arrow(false, !busy) { choose((active + count - 1) % count) }
        Column(Modifier.weight(1f).fillMaxHeight().clickable(!busy, role = Role.Button, onClick = showAll)
            .semantics { contentDescription = "Choose camera, ${model.name}, ${model.description}" },
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                CameraMiniature(model, Modifier.fillMaxWidth(.42f))
                Spacer(Modifier.width(7.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    BasicText(model.name, maxLines = 1, autoSize = TextAutoSize.StepBased(12.sp, 20.sp),
                        style = TextStyle(color = paper, fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp))
                    Readout("${model.mm}mm  ${model.megapixels}MP", muted, 10)
                }
            }
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(11.dp)) {
                    for (i in 0..3) drawRect(ember, Offset(i % 2 * size.width * .58f, i / 2 * size.height * .58f), size * .42f)
                }
                Spacer(Modifier.width(7.dp))
                Readout("CAMERAS  0${active + 1}/0$count", ember, 11)
            }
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
    zoom: (Float) -> Unit
) {
    var tuning by rememberSaveable { mutableStateOf(false) }
    val model = presets[settings.preset]
    val recording = movie?.active == true
    val stopping = movie?.stopping == true
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val compact = maxHeight < 340.dp
        val narrow = maxWidth < 280.dp
        val height = maxHeight
        Column(Modifier.widthIn(max = 370.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = if (compact) 9.dp else 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
            if (!gallery) ModeSwitch(video, !busy, narrow, switch)
            else if (!compact) Wordmark(ink)
            Box(Modifier.fillMaxWidth().height(if (compact) 100.dp else (height * .29f).coerceAtMost(136.dp))
                .background(bevel, bezel).padding(2.dp).clip(inset)
                .background(Brush.verticalGradient(listOf(Color(0xff0e100f),Color(0xff292b29)))),
                contentAlignment = Alignment.Center) {
                if (tuning) Column {
                    Amount("Intensity", settings.intensity, !busy) { change(settings.withIntensity(it)) }
                    Amount("Face glow", settings.glow, !busy) { change(settings.copy(glow = it)) }
                } else Selector(model, settings.preset, presets.size, busy, choose, showAll)
            }
            Row(Modifier.fillMaxWidth().height((height * .34f).coerceIn(92.dp, 146.dp)),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                if (video) CameraKey(if (mic) R.drawable.mic else R.drawable.muted,
                    if (mic) "MIC ON" else "MIC OFF", if (mic) "Mute microphone" else "Enable microphone",
                    !busy, lit = mic, onMetal = true, onClick = toggleMic)
                else CameraKey(R.drawable.gallery, "GALLERY", "Choose gallery photo", !busy, onMetal = true, onClick = openPhoto)
                val enabled = (ready || countdown > 0 || recording) && !saving && !stopping
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                Box(Modifier.weight(1f, fill = false).padding(5.dp).aspectRatio(1f).clip(CircleShape)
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
                        saving || stopping -> CircularProgressIndicator(Modifier.size(28.dp), color = paper)
                        recording -> Box(Modifier.size(23.dp).background(paper, RoundedCornerShape(4.dp)))
                        video && countdown == 0 -> Box(Modifier.size(17.dp).border(2.dp, paper, CircleShape))
                        gallery -> Text("SAVE\nCOPY", textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontSize = 11.sp, lineHeight = 13.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        countdown > 0 -> Box(Modifier.size(19.dp).background(paper, RoundedCornerShape(4.dp)))
                    }
                }
                if (gallery) CameraKey(R.drawable.close, "CLOSE", "Close photo", !saving, onMetal = true, onClick = closePhoto)
                else CameraKey(R.drawable.flip, "FLIP", "Switch camera", canFlip && !busy, onMetal = true, onClick = flip)
            }
            Row(Modifier.fillMaxWidth().height(48.dp).padding(vertical = 3.dp)
                .background(bevel, inset).padding(1.dp).clip(inset).background(button),
                verticalAlignment = Alignment.CenterVertically) {
                if (!gallery) ZoomKey(false, !busy || recording, zoom)
                Row(Modifier.weight(1f).fillMaxHeight().clickable(!busy, role = Role.Button) { tuning = !tuning }
                    .semantics { contentDescription = if (tuning) "Done tuning" else "Tune intensity and face glow" }
                    .padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(painterResource(R.drawable.sliders), null, Modifier.size(16.dp), tint = if (tuning) ember else paper)
                    Spacer(Modifier.width(6.dp))
                    Readout(if (tuning) "DONE" else if (narrow) "TUNE" else
                        "TUNE ${(settings.intensity * 100).roundToInt()} · GLOW ${(settings.glow * 100).roundToInt()}", paper, 12)
                }
                if (!gallery) ZoomKey(true, !busy || recording, zoom)
            }
        }
    }
}

@Composable
private fun ZoomKey(tele: Boolean, enabled: Boolean, zoom: (Float) -> Unit) {
    Box(Modifier.width(48.dp).fillMaxHeight().background(Color.Black.copy(alpha = .24f))
        .clickable(enabled, role = Role.Button) { zoom(if (tele) .25f else -.25f) }
        .semantics { contentDescription = if (tele) "Zoom in" else "Zoom out" },
        contentAlignment = Alignment.Center) {
        Readout(if (tele) "T +" else "− W", if (enabled) paper else muted, 13)
    }
}

@Composable
internal fun CameraShelf(presets: List<Preset>, active: Int, choose: (Int) -> Unit, dismiss: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(ink)
        .pointerInput(Unit) { detectTapGestures {} }.safeDrawingPadding()) {
        val columns = if (maxWidth > maxHeight) 4 else 2
        val rows = presets.indices.chunked(columns)
        val cellHeight = ((maxHeight - 70.dp) / rows.size - 9.dp).coerceIn(122.dp, 214.dp)
        Column(Modifier.fillMaxSize().padding(horizontal = 17.dp)) {
            Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Cameras", color = paper, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.8).sp)
                Spacer(Modifier.weight(1f))
                IconButton(dismiss) { Icon(painterResource(R.drawable.close), "Close cameras") }
            }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                for (row in rows) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (i in row) {
                        val model = presets[i]
                        val selected = i == active
                        Column(Modifier.weight(1f).height(cellHeight).clip(inset)
                            .background(if (selected) Color(0xff382a20) else panel)
                            .border(if (selected) 2.dp else 1.dp, if (selected) ember else Color(0xff41413c), inset)
                            .clickable(role = Role.RadioButton) { choose(i) }
                            .semantics { this.selected = selected }
                            .padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("0${i + 1}", color = if (selected) ember else muted,
                                    fontSize = 11.sp, lineHeight = 14.sp, fontFamily = FontFamily.Monospace)
                                Text("${model.mm} mm", color = muted,
                                    fontSize = 11.sp, lineHeight = 14.sp, fontFamily = FontFamily.Monospace)
                            }
                            CameraMiniature(model, Modifier.weight(1f).padding(3.dp))
                            Text(model.name, color = if (selected) ember else paper,
                                fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
                            Text(model.description, color = muted, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

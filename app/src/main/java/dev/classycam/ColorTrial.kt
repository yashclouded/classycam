package dev.classycam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.Locale
import kotlin.system.measureNanoTime

internal const val TRIAL_SIZE = 30

// Balance the order of rendering as well as the side of the screen.
internal class Trial(context: Context, name: String) {
    private val prefs = context.getSharedPreferences("color-v1-$name", Context.MODE_PRIVATE)
    private val order = prefs.getString("sides", null)
        ?: List(TRIAL_SIZE) { if (it % 2 == 0) 'A' else 'B' }.shuffled().joinToString("").also {
            prefs.edit { putString("sides", it) }
        }
    private var votes by mutableStateOf(prefs.getString("votes", "").orEmpty())
    val index get() = votes.length
    val complete get() = index == TRIAL_SIZE
    val adaptiveFirst get() = order[index] == 'A'
    val adaptiveWins get() = votes.indices.count { votes[it] == order[it] }
    val ties get() = votes.count { it == '=' }
    val originalWins get() = index - ties - adaptiveWins

    fun vote(round: Int, choice: Char, aMillis: Float, bMillis: Float) {
        if (index != round || complete) return
        require(choice in "AB=")
        prefs.edit {
            putFloat("adaptive$round", if (adaptiveFirst) aMillis else bMillis)
            putFloat("original$round", if (adaptiveFirst) bMillis else aMillis)
            votes += choice
            putString("votes", votes)
        }
    }

    fun undo() {
        if (complete || index == 0) return
        votes = votes.dropLast(1)
        prefs.edit { putString("votes", votes) }
    }

    fun median(variant: String): String {
        val times = (0 until TRIAL_SIZE).map { prefs.getFloat("$variant$it", 0f) }.sorted()
        val mid = times.size / 2
        return String.format(Locale.US, "%.1f ms", (times[mid - 1] + times[mid]) / 2)
    }
}

internal data class Sample(val bitmap: Bitmap, val millis: Float)

internal fun trialPair(look: Look, preset: Int, round: Int, adaptiveFirst: Boolean): List<Sample> {
    val file = "trial/${(round + 1).toString().padStart(2, '0')}.jpg"
    val source = look.app.assets.open(file).use { checkNotNull(BitmapFactory.decodeStream(it)) }
    try {
        val bounds = Rect(0, 0, source.width, source.height)
        return Renderer(look, live = false).use { renderer ->
            listOf(adaptiveFirst, !adaptiveFirst).map { adaptive ->
                // Keep existing blind trials comparable across upgrades.
                val settings = Settings(preset = preset, glow = 0f, stamp = false, noise = false,
                    adaptive = adaptive, nightAssist = false)
                val bitmap: Bitmap
                val time = measureNanoTime { bitmap = renderer.photo(source, bounds, 0, false, settings, "") }
                Sample(bitmap, time / 1_000_000f)
            }
        }
    } finally { source.recycle() }
}

@Composable
internal fun ColorTrial(look: Look, preset: Int, close: () -> Unit) {
    val name = look.presets[preset].name
    val trial = remember(name) { Trial(look.app, name) }
    val round = trial.index
    var credit by remember { mutableStateOf(false) }
    var enlarged by remember(round) { mutableIntStateOf(-1) }
    var pan by remember(round, enlarged >= 0) { mutableStateOf(Offset.Zero) }
    BackHandler { if (enlarged >= 0) enlarged = -1 else close() }
    Column(Modifier.fillMaxSize().background(ink).safeDrawingPadding().padding(horizontal = 14.dp)) {
        Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = paper, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text("  /  ${minOf(round + 1, TRIAL_SIZE)} of 30", color = ember, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            if (!trial.complete) TextButton({ trial.undo() }, enabled = round > 0) { Text("Undo") }
            TextButton({ credit = true }) { Text("Credits") }
            IconButton(close) { Icon(painterResource(R.drawable.close), "Close color test") }
        }
        LinearProgressIndicator(progress = { round.toFloat() / TRIAL_SIZE },
            modifier = Modifier.fillMaxWidth().height(3.dp), color = ember, trackColor = panel)
        if (credit) PhotoCredit(look, if (trial.complete) 0 else round) { credit = false }
        if (trial.complete) {
            Results(trial, close)
            return@Column
        }
        var pair by remember(round) { mutableStateOf<List<Sample>?>(null) }
        var error by remember(round) { mutableStateOf(false) }
        var retry by remember(round) { mutableIntStateOf(0) }
        val first = trial.adaptiveFirst
        LaunchedEffect(round, retry) {
            try {
                pair = withContext(Dispatchers.Default) { trialPair(look, preset, round, first) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ClassyCam", "Could not render comparison", e)
                error = true
            }
        }
        val images = pair
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 9.dp),
            contentAlignment = Alignment.Center) {
            if (images == null) {
                if (error) Button({ error = false; retry++ }) { Text("Retry comparison") }
                else CircularProgressIndicator()
            } else {
                val image = @Composable { index: Int, modifier: Modifier ->
                    Box(modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color.Black)
                        .clickable { enlarged = if (enlarged == -1) index else 1 - index }) {
                        val side = if (index == 0) "A" else "B"
                        val photo = images[index].bitmap
                        val detail = if (enlarged < 0) Modifier else Modifier.pointerInput(round) {
                            // Keep the same detail centered when the user swaps A and B.
                            val fit = minOf(size.width.toFloat() / photo.width, size.height.toFloat() / photo.height)
                            val dx = (photo.width * fit - size.width / 2f).coerceAtLeast(0f)
                            val dy = (photo.height * fit - size.height / 2f).coerceAtLeast(0f)
                            detectDragGestures { _, drag ->
                                pan = Offset((pan.x + drag.x).coerceIn(-dx, dx), (pan.y + drag.y).coerceIn(-dy, dy))
                            }
                        }.graphicsLayer {
                            scaleX = 2f
                            scaleY = 2f
                            translationX = pan.x
                            translationY = pan.y
                        }
                        Image(photo.asImageBitmap(), "Photo $side", Modifier.fillMaxSize().then(detail))
                        Text(side, Modifier.padding(8.dp).background(Color.Black.copy(alpha = .72f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp), fontWeight = FontWeight.Bold, color = paper)
                    }
                }
                if (enlarged >= 0) image(enlarged, Modifier)
                else if (maxWidth >= maxHeight) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(2) { image(it, Modifier.weight(1f)) }
                } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(2) { image(it, Modifier.weight(1f)) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(59.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            if (enlarged >= 0) {
                TextButton({ enlarged = -1 }) { Text("Show both") }
                Text("2×  ·  Drag", color = muted, fontSize = 12.sp)
                Button({ enlarged = 1 - enlarged }) { Text(if (enlarged == 0) "View B" else "View A") }
            } else {
                for ((choice, label) in listOf('A' to "Prefer A", '=' to "Tie", 'B' to "Prefer B")) {
                    Button(onClick = {
                        if (images != null) trial.vote(round, choice, images[0].millis, images[1].millis)
                    }, enabled = images != null, modifier = Modifier.widthIn(min = 90.dp, max = 146.dp).weight(1f, false),
                        contentPadding = PaddingValues(horizontal = 7.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (choice == '=') panel else paper,
                            contentColor = if (choice == '=') paper else ink)) { Text(label) }
                }
            }
        }
    }
}

@Composable
private fun Results(trial: Trial, close: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Your color picks", fontWeight = FontWeight.Bold, fontSize = 24.sp)
        Text("Original   ${trial.originalWins}      Adaptive   ${trial.adaptiveWins}      Ties   ${trial.ties}",
            color = ember, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("Median render time   ·   Original ${trial.median("original")}   /   Adaptive ${trial.median("adaptive")}",
            color = muted, fontSize = 13.sp)
        Text("Test photos only. Your camera settings are unchanged.", color = paper, fontSize = 13.sp)
        Button(close) { Text("Back to camera") }
    }
}

@Composable
private fun PhotoCredit(look: Look, round: Int, dismiss: () -> Unit) {
    val sources = remember {
        look.app.assets.open("trial/credits.json").bufferedReader().use { JSONArray(it.readText()) }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Wikimedia Commons") },
        text = {
            LazyColumn(state = rememberLazyListState(round)) {
                items(sources.length()) { index ->
                    val source = sources.getJSONObject(index)
                    SelectionContainer {
                        Text(listOf("${index + 1}   /   ${source.getString("title")}", source.getString("author"),
                            source.getString("license"), source.getString("terms"), source.getString("page"),
                            "Resized and graded under the same terms.").joinToString("\n"))
                    }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                }
            }
        }, confirmButton = { TextButton(dismiss) { Text("Done") } })
}

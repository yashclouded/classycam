package dev.classycam

import android.Manifest.permission.CAMERA
import android.Manifest.permission.RECORD_AUDIO
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.camera.view.ScreenFlashView
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import kotlin.coroutines.suspendCoroutine
import kotlin.math.roundToInt

internal val ember = Color(0xffd0dead)
internal val paper = Color(0xfff7f5ef)
internal val ink = Color(0xff151917)
internal val muted = Color(0xffbac1b9)
internal val panel = Color(0xff202522)

class ClassyCamApplication : android.app.Application() {
    // A save may finish on the old activity after rotation. All activities must see one index.
    internal val library by lazy { MemoryStore(this) }
}

class MainActivity : ComponentActivity() {
    private val permissions = if (Build.VERSION.SDK_INT <= 28) arrayOf(CAMERA, WRITE_EXTERNAL_STORAGE) else arrayOf(CAMERA)
    private fun granted() = permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    private var allowed by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        allowed = granted()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        allowed = granted()
        setContent {
            val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                allowed = granted()
            }
            val library = (application as ClassyCamApplication).library
            var browseWithoutCamera by rememberSaveable { mutableStateOf(false) }
            MaterialTheme(colorScheme = darkColorScheme(primary = ember, onPrimary = ink,
                background = ink, surface = panel, onSurface = paper, onBackground = paper,
                secondaryContainer = Color(0xff45553a), onSecondaryContainer = paper,
                surfaceVariant = Color(0xff474640), onSurfaceVariant = muted, outline = muted)) {
                Surface(Modifier.fillMaxSize(), color = ink, contentColor = paper) {
                    if (browseWithoutCamera) {
                        MemoryGallery(library) { browseWithoutCamera = false }
                    } else if (allowed) CameraScreen(window, library) { wide ->
                        requestedOrientation = if (wide) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                    else Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Wordmark()
                        Spacer(Modifier.height(24.dp))
                        val storage = if (permissions.size > 1) " This Android version also needs storage access to save photos." else ""
                        Text("Allow camera access to take photos and videos.$storage ClassyCam saves them on this device.",
                            textAlign = TextAlign.Center, color = muted)
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = { request.launch(permissions) }) { Text("Allow access") }
                        TextButton(onClick = { browseWithoutCamera = true },
                            modifier = Modifier.semantics { contentDescription = "Open memory rolls" }) {
                            Text("Open memory rolls")
                        }
                        TextButton(onClick = {
                            startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:$packageName")))
                        }) { Text("Open app settings") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Wordmark(color: Color = paper) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(30.dp, 20.dp)) {
            for (i in 0..2) {
                val x = (3 + i * 8).dp.toPx()
                drawLine(ember, Offset(x, size.height), Offset(x + 6.dp.toPx(), 0f), 5.dp.toPx())
            }
        }
        Spacer(Modifier.width(7.dp))
        BasicText("ClassyCam", maxLines = 1,
            autoSize = TextAutoSize.StepBased(10.sp, 22.sp),
            style = TextStyle(color = color, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp))
    }
}

@Composable
private fun CameraScreen(window: android.view.Window, library: MemoryStore, rotate: (Boolean) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val look = remember { Look(context) }
    var settings by rememberSaveable { mutableStateOf(library.activeCamera?.settings ?: Settings()) }
    var front by rememberSaveable { mutableStateOf(false) }
    var video by rememberSaveable { mutableStateOf(false) }
    var mic by rememberSaveable { mutableStateOf(false) }
    val requestMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        mic = granted
        if (!granted) Toast.makeText(context, "Microphone off. Video will be silent.", Toast.LENGTH_SHORT).show()
    }
    var selected by rememberSaveable { mutableStateOf<Uri?>(null) }
    var flash by rememberSaveable { mutableIntStateOf(if (look.presets[settings.preset].flash)
        ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF) }
    var timer by rememberSaveable { mutableIntStateOf(0) }
    var collectPair by rememberSaveable { mutableStateOf(false) }
    var motion by rememberSaveable { mutableStateOf(false) }
    var boothLayout by rememberSaveable { mutableStateOf(BoothLayout.GRID) }
    var boothSeconds by rememberSaveable { mutableIntStateOf(3) }
    var showMemories by rememberSaveable { mutableStateOf(false) }
    var showPersonal by rememberSaveable { mutableStateOf(false) }
    if (showMemories) {
        MemoryGallery(library) { showMemories = false }
        return // Dispose the camera graph while browsing.
    }
    if (showPersonal) {
        PersonalCameras(library, look, settings, apply = { recipe ->
            settings = recipe
            flash = if (look.presets[recipe.preset].flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
            showPersonal = false
        }, dismiss = { showPersonal = false })
        return
    }
    var trial by rememberSaveable { mutableStateOf(false) }
    if (trial) {
        ColorTrial(look, settings.preset) { trial = false }
        return
    }
    val view = LocalView.current
    var rotation by remember { mutableIntStateOf(view.display?.rotation ?: 0) }
    val preview = remember { PreviewView(context).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        scaleType = PreviewView.ScaleType.FIT_CENTER
    } }
    val screen = remember(window) { ScreenFlashView(context).apply { setScreenFlashWindow(window) } }
    var retry by remember { mutableIntStateOf(0) }
    val gallery = selected
    var galleryReady by remember(gallery) { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        if (it != null) selected = it
    }
    var compatibility by rememberSaveable(front, video) { mutableStateOf(false) }
    val camera = remember(front, rotation, retry, gallery, compatibility, video) {
        CameraSession(context.applicationContext, look, front, compatibility, video) { compatibility = true }
    }
    val preset = look.presets[settings.preset]
    var label by remember { mutableStateOf(settings.label()) }
    var shelf by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(0) }
    var delayedShot by remember { mutableStateOf<Job?>(null) }
    var saving by remember { mutableStateOf(false) }
    var focus by remember { mutableStateOf<Offset?>(null) }
    val scope = rememberCoroutineScope()
    val movie = camera.movie
    val recording = movie?.active == true
    var boothOptions by rememberSaveable { mutableStateOf(false) }
    var boothFrame by remember { mutableIntStateOf(0) }
    val busy = saving || countdown > 0 || recording || boothFrame > 0
    var foreground by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    BackHandler(recording) { movie?.stop() }
    BackHandler(gallery != null) { if (!saving) selected = null }

    BackHandler(shelf) { shelf = false }

    fun choose(index: Int) {
        shelf = false
        if (busy || index == settings.preset && library.activeCamera == null) return
        library.selectCamera(null)
        flash = if (look.presets[index].flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        settings = settings.copy(preset = index, manualZoom = null)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    }

    fun cancelTimer() {
        delayedShot?.cancel()
        countdown = 0
    }

    fun setZoom(ratio: Float) {
        if (camera.ready && !saving && countdown == 0 && ratio.isFinite()) {
            settings = settings.copy(manualZoom = ratio.coerceIn(camera.minimumZoom, MAX_ZOOM))
        }
    }
    val pinch = rememberTransformableState { factor, _, _ ->
        if (factor != 1f) setZoom((settings.manualZoom ?: camera.zoom) * factor)
    }
    DisposableEffect(owner, camera) {
        val displays = context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) {
                view.display?.let { rotation = it.rotation }
            }
        }
        displays.registerDisplayListener(listener, null)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) foreground = true
            if (event == Lifecycle.Event.ON_PAUSE) {
                foreground = false
                camera.processor.motionEnabled = false
                cancelTimer()
                camera.movie?.stop()
                if (camera.torch) camera.light(false)
            }
            if (event == Lifecycle.Event.ON_STOP) camera.releasePhotoResources()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            displays.unregisterDisplayListener(listener)
            owner.lifecycle.removeObserver(observer)
        }
    }
    DisposableEffect(camera) {
        if (gallery == null) preview.doOnLayout { camera.start(owner, preview, rotation) }
        onDispose {
            cancelTimer()
            camera.processor.motionEnabled = false
            camera.close()
        }
    }
    SideEffect {
        val lit = if (video) camera.torch else camera.flashAvailable && flash != ImageCapture.FLASH_MODE_OFF &&
            (camera.screenFlash || flash == ImageCapture.FLASH_MODE_ON)
        camera.processor.settings = settings.copy(flashLit = lit)
        camera.processor.motionEnabled = motion && foreground && !video && gallery == null &&
            boothFrame == 0 && !shelf && !dialog && !details
    }
    LaunchedEffect(camera, settings.preset, settings.matchLens, settings.manualZoom) { camera.setFraming() }
    LaunchedEffect(camera, settings.stamp, settings.order, settings.showTime, settings.date) {
        while (true) {
            label = settings.label()
            camera.processor.label = label
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    LaunchedEffect(focus) {
        if (focus != null) {
            delay(800)
            focus = null
        }
    }

    // Snapshot collection and recipe at shutter time, not when CameraX finishes saving.
    fun indexCapture(options: Settings): (Uri, String) -> Unit {
        val rollId = library.activeRoll?.id
        val cameraName = library.activeCamera?.name
        val capturedAt = System.currentTimeMillis()
        return { uri, kind ->
            try {
                library.record(uri, options, kind = kind, rollId = rollId,
                    cameraName = cameraName, capturedAt = capturedAt)
            } catch (e: Exception) {
                Log.e("ClassyCam", "Saved media could not be indexed", e)
                Toast.makeText(context.applicationContext, "Saved to device, but not added to memory rolls.",
                    Toast.LENGTH_LONG).show()
            }
        }
    }

    fun completed(result: Result<Uri>, index: (Uri, String) -> Unit, requestedMotion: Boolean = false) {
        val uri = result.getOrNull() ?: (result.exceptionOrNull() as? PairSaveException)?.photo
        val animated = uri != null && uri == camera.lastMotionUri
        if (uri != null) index(uri, if (animated) "motion" else "photo")
        saving = false
        result.exceptionOrNull()?.let { Log.e("ClassyCam", "Save failed", it) }
        val message = when {
            result.exceptionOrNull() is PairSaveException -> "Photo saved. Couldn’t save the original JPEG."
            result.isFailure -> "Photo not saved. Check free space and photo access."
            animated -> if (collectPair) "Motion photo and original JPEG saved" else "Motion photo saved"
            requestedMotion -> "Still saved. Motion was unavailable for this shot."
            collectPair && gallery == null -> "Photo and original JPEG saved"
            Build.VERSION.SDK_INT >= 29 -> "Saved to Pictures/ClassyCam"
            else -> "Saved to Photos"
        }
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    }

    fun startBooth() {
        if (busy || boothFrame != 0 || video || gallery != null || !camera.ready || camera.framing) return
        val seconds = boothSeconds
        dialog = false
        boothOptions = false
        // Set the first visible countdown value in the tap handler, before the first delay.
        delayedShot = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val booth = PhotoBooth(look, boothLayout)
            val shots = booth.layout.cells.size
            try {
                repeat(shots) { index ->
                    boothFrame = index + 1
                    saving = false
                    for (second in seconds downTo 1) {
                        countdown = second
                        delay(1000)
                    }
                    countdown = 0
                    saving = true
                    // CameraX owns the frame until its callback. Don't recycle the print mid-draw.
                    val options = settings
                    val indexPhoto = indexCapture(options)
                    suspendCoroutine<Uri> { pending ->
                        camera.shoot(options, flash, screen.screenFlash, collectPair, booth) { result ->
                            val uri = result.getOrNull() ?: (result.exceptionOrNull() as? PairSaveException)?.photo
                            if (uri != null) indexPhoto(uri, "photo")
                            pending.resumeWith(result)
                        }
                    }
                    ensureActive()
                }
                val indexPrint = indexCapture(settings)
                finishMediaSave({ booth.save() }) { indexPrint(it, "photo") }
                Toast.makeText(context, "$shots photos and booth print saved", Toast.LENGTH_SHORT).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: OutOfMemoryError) {
                Log.e("ClassyCam", "Not enough memory for photo booth", error)
                Toast.makeText(context, "Not enough memory. Check Photos for saved shots.", Toast.LENGTH_LONG).show()
            } catch (error: Exception) {
                Log.e("ClassyCam", "Photo booth failed", error)
                Toast.makeText(context, "Booth stopped. Check Photos for saved shots.", Toast.LENGTH_LONG).show()
            } finally {
                booth.close()
                countdown = 0
                saving = false
                boothFrame = 0
            }
        }
    }

    BackHandler(boothFrame > 0) { if (!saving) cancelTimer() }

    fun shutter() {
        if (recording) {
            movie?.stop()
            return
        }
        if (gallery != null) {
            if (!galleryReady || saving) return
            saving = true
            val options = settings
            val indexPhoto = indexCapture(options)
            scope.launch {
                finishMediaSave({ runCatching { saveCopy(look, gallery, options) } }) {
                    completed(it, indexPhoto)
                }
            }
            return
        }
        if (countdown > 0) {
            cancelTimer()
            return
        }
        if (saving || !camera.ready) return
        countdown = timer
        delayedShot = scope.launch {
            while (countdown > 0) {
                delay(1000)
                countdown--
            }
            val options = settings
            val indexMedia = indexCapture(options)
            if (video) {
                if (camera.ready) movie?.start(mic) { indexMedia(it, "video") }
            } else {
                saving = true
                val requestedMotion = motion
                camera.shoot(options, flash, screen.screenFlash, collectPair) { completed(it, indexMedia, requestedMotion) }
            }
        }
    }

    val rail = @Composable { wide: Boolean ->
        if (gallery == null) {
            if (!video) {
                val state = when {
                    !motion -> "off"
                    camera.processor.motionUnavailable -> "unavailable"
                    camera.processor.motionReady -> "ready"
                    else -> "warming"
                }
                CameraKey(R.drawable.motion, when (state) {
                    "unavailable" -> "STILL"
                    "warming" -> "WARMING"
                    else -> "MOTION"
                }, "Motion photo $state", !busy, motion && !camera.processor.motionUnavailable) { motion = !motion }
            }
            val off = !camera.flashAvailable || if (video) !camera.torch else flash == ImageCapture.FLASH_MODE_OFF
            val auto = !video && !camera.screenFlash && flash == ImageCapture.FLASH_MODE_AUTO
            val mode = when { !camera.flashAvailable -> "unavailable"; off -> "off"; auto -> "auto"; else -> "on" }
            val lamp = when { video -> "LIGHT"; camera.screenFlash -> "SCREEN"; !off && auto -> "AUTO"; else -> "FLASH" }
            CameraKey(if (off) R.drawable.flash_off else R.drawable.flash, lamp,
                if (video) "Video light $mode" else "Flash $mode", (!busy || recording) && camera.flashAvailable, !off) {
                if (video) camera.light(!camera.torch)
                else flash = when {
                    off -> ImageCapture.FLASH_MODE_ON
                    !camera.screenFlash && flash == ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                    else -> ImageCapture.FLASH_MODE_OFF
                }
            }
            CameraKey(R.drawable.timer, if (timer == 0) "TIMER" else "${timer}s",
                if (timer == 0) "Timer off" else "Timer $timer seconds", !busy, timer > 0) {
                timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 }
            }
        }
        CameraKey(R.drawable.date, "DATE", if (settings.stamp) "Date on" else "Date off", !busy, settings.stamp) {
            settings = settings.copy(stamp = !settings.stamp)
        }
        CameraKey(R.drawable.rotate, "ROTATE", if (wide) "Switch to portrait" else "Switch to landscape", !busy) {
            rotate(wide)
        }
        CameraKey(R.drawable.menu, "MENU", "Camera menu", !busy) { dialog = true }
    }
    val finder = @Composable { modifier: Modifier ->
        BoxWithConstraints(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
            val source = collectPair && gallery == null && !video
            if (source || settings.adaptive || recording) {
                val elapsed = movie?.seconds ?: 0L
                val mode = when {
                    movie?.stopping == true -> "SAVING"
                    recording -> String.format(Locale.US, "● REC %02d:%02d", elapsed / 60, elapsed % 60)
                    !source -> "ADAPTIVE"
                    settings.adaptive -> "ADAPTIVE + JPG"
                    else -> "+ JPG"
                }
                val top = if (maxWidth < 310.dp && gallery == null) 46.dp else 10.dp
                Text(mode, modifier = Modifier.align(Alignment.TopEnd).zIndex(1f).padding(top = top, end = 10.dp)
                    .background(ink.copy(alpha = .78f), RoundedCornerShape(4.dp)).padding(6.dp),
                    color = if (recording) Color(0xffff7367) else paper, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            if (gallery != null) {
                GalleryPreview(look, gallery, settings, label) { galleryReady = it }
                return@BoxWithConstraints
            }
            AndroidView({ preview }, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().transformable(pinch).pointerInput(camera) {
                detectTapGestures {
                    if (camera.ready) {
                        camera.focus(preview, it.x, it.y)
                        focus = it
                    }
                }
            })
            if (camera.ready) {
                val mm = (camera.nativeMm * camera.zoom).roundToInt()
                val lens = if (mm > 0) "$mm mm" else "Native"
                val power = String.format(Locale.US, "%.2f×", camera.zoom)
                Box(Modifier.align(Alignment.TopStart).padding(start = 10.dp).height(48.dp)
                    .clickable(enabled = (!busy || recording) && (camera.nativeMm > 0f || settings.manualZoom != null),
                        role = Role.Button) {
                        settings = settings.copy(manualZoom = null, matchLens = settings.manualZoom != null || !settings.matchLens)
                    }.semantics { contentDescription = if (settings.manualZoom != null) "Reset zoom" else "Match ${preset.mm} mm framing" },
                    contentAlignment = Alignment.Center) {
                    Text("$lens  ·  $power", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = paper,
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.57f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
            if (boothFrame > 0) {
                Button(::cancelTimer, enabled = !saving,
                    colors = ButtonDefaults.buttonColors(disabledContainerColor = ink, disabledContentColor = paper),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                    Text("Booth $boothFrame / ${boothLayout.cells.size}" + if (saving) " · Saving" else " · Cancel")
                }
            }
            focus?.let { point ->
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(ember, 30.dp.toPx(), point, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                }
            }
            when {
                camera.problem != null -> Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(camera.problem.orEmpty(), textAlign = TextAlign.Center)
                    Button({ retry++ }, Modifier.padding(top = 12.dp)) { Text("Retry") }
                }
                !camera.ready -> CircularProgressIndicator(color = paper)
                countdown > 0 -> Text("$countdown", fontSize = 84.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(ink.copy(alpha = .68f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
    }
    CameraBody(shelf, rail, finder) {
        val ready = if (gallery == null) camera.ready && !camera.framing else galleryReady
        CameraDeck(look.presets, settings, busy, ready, countdown, saving, camera.flipAvailable, gallery != null,
            change = { settings = it }, choose = ::choose, showAll = { shelf = true }, shutter = ::shutter,
            flip = { settings = settings.copy(manualZoom = null); front = !front },
            openPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            closePhoto = { selected = null },
            video = video, movie = movie, switch = { video = it }, mic = mic,
            toggleMic = {
                if (mic) mic = false
                else if (context.checkSelfPermission(RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) mic = true
                else requestMic.launch(RECORD_AUDIO)
            },
            zoom = { setZoom((settings.manualZoom ?: camera.zoom) + it) },
            openRolls = { if (!busy) showMemories = true }, activeRollName = library.activeRoll?.name,
            activeCameraName = library.activeCamera?.name)
    }
    if (camera.screenFlash && saving) AndroidView({ screen }, Modifier.fillMaxSize())
    if (shelf) CameraShelf(look.presets, settings.preset, ::choose,
        openPersonal = { if (!busy) { shelf = false; showPersonal = true } }) { shelf = false }
    if (dialog) {
        Dialog({ dialog = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).widthIn(max = 452.dp).fillMaxWidth()
                .background(panel, RoundedCornerShape(18.dp)).verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Camera menu", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 21.sp)
                    TextButton({ dialog = false }) { Text("Done") }
                }
                if (gallery == null) {
                    val timing = if (camera.lastSaveMs > 0) "  ·  ${camera.lastSaveMs} ms" else ""
                    Text(camera.processor.rate.ifEmpty { "Measuring preview…" } + timing, color = muted,
                        fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp)
                    if (compatibility) Text("Compatibility mode · Camera defaults", color = ember, fontSize = 12.sp)
                }
                if (gallery == null && !video) {
                    val canStart = !busy && camera.ready && !camera.framing
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Button(::startBooth, Modifier.weight(1f), enabled = canStart) {
                            Text("Start booth · ${boothSeconds}s")
                        }
                        TextButton({ boothOptions = !boothOptions }) {
                            Text(if (boothOptions) "Hide options" else "Options")
                        }
                    }
                    Text("Photo booth · ${boothLayout.title} · ${boothLayout.cells.size} photos + sepia print",
                        color = muted, fontSize = 12.sp)
                    if (boothOptions) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Countdown per shot", Modifier.weight(1f), fontSize = 13.sp)
                            Text("${boothSeconds}s", color = ember, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = boothSeconds.toFloat(),
                            onValueChange = { boothSeconds = it.roundToInt().coerceIn(1, 10) },
                            valueRange = 1f..10f,
                            steps = 8,
                            modifier = Modifier.semantics { contentDescription = "Countdown per shot in seconds" }
                        )
                        BoothLayouts(boothLayout) { boothLayout = it }
                        Button(::startBooth, Modifier.fillMaxWidth(), enabled = canStart) {
                            Text("Start · ${boothLayout.cells.size} shots · ${boothSeconds}s each")
                        }
                    }
                }
                MenuSwitch("Adaptive color", "Adjust tone and warmth as the light changes.", settings.adaptive) {
                    settings = settings.copy(adaptive = it)
                }
                MenuSwitch("Night assist", "Lift dark detail and soften flash highlights.", settings.nightAssist) {
                    settings = settings.copy(nightAssist = it)
                }
                if (!video && gallery == null) MenuSwitch("Save original JPEG", "Also saves the full camera frame with metadata. It may show more than the preview.", collectPair) {
                    collectPair = it
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Button({ dialog = false; trial = true }, Modifier.fillMaxWidth()) {
                    Text("Color test   ·   ${preset.name}   /   30 photos")
                }
                Text("Pick a favorite or tie. Tap to zoom. Progress saves here.",
                    color = muted, fontSize = 12.sp, lineHeight = 16.sp)
                TextButton({ dialog = false; details = true }, Modifier.fillMaxWidth()) {
                    Text(if (gallery == null) "Date, grain & camera info" else "Date & grain")
                }
            }
        }
    }
    if (details) DateSettings(settings, look, if (gallery == null) camera.report else null, { settings = it }, { details = false })
}

// Once MediaStore publication starts, returning to the camera or recreating
// the activity must not cancel the index write after a file has been saved.
// The completion runs on the initiating dispatcher (the camera's main thread).
internal suspend fun <T> finishMediaSave(save: suspend () -> T, complete: (T) -> Unit) {
    withContext(NonCancellable) {
        complete(withContext(Dispatchers.IO) { save() })
    }
}

@Composable
private fun MenuSwitch(title: String, hint: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value, role = Role.Switch, onValueChange = change)
        .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(hint, color = muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Switch(value, null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Amount(title: String, value: Float, enabled: Boolean, set: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.width(69.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Slider(value, set, Modifier.weight(1f).semantics { contentDescription = title },
            enabled = enabled,
            thumb = { Box(Modifier.size(18.dp).background(paper, CircleShape)) },
            track = { slider ->
                Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0xff48463f), CircleShape)) {
                    Box(Modifier.fillMaxWidth(slider.value).fillMaxHeight().background(ember, CircleShape))
                }
            })
        Text("${(value * 100).roundToInt()}", modifier = Modifier.width(32.dp),
            textAlign = TextAlign.End, color = muted, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun DateSettings(
    settings: Settings, look: Look, report: String?, change: (Settings) -> Unit, dismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(onDismissRequest = dismiss, title = { Text("Camera settings", fontWeight = FontWeight.Bold) },
        containerColor = panel,
        confirmButton = { TextButton(dismiss) { Text("Done") } },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                val label = settings.label()
                if (label.isNotEmpty()) {
                    val preview = remember(label) { look.stamp(label, 1200).asImageBitmap() }
                    Box(Modifier.fillMaxWidth().background(ink, RoundedCornerShape(12.dp)).padding(12.dp),
                        contentAlignment = Alignment.Center) {
                        Image(preview, label, Modifier.height(36.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Burn into photo", Modifier.weight(1f))
                    Switch(settings.stamp, { change(settings.copy(stamp = it)) },
                        Modifier.semantics { contentDescription = "Burn date into photo" })
                }
                if (settings.stamp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DateOrder.entries.forEach { order ->
                            FilterChip(settings.order == order, { change(settings.copy(order = order)) },
                                label = { Text(order.title, fontSize = 12.sp) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Include time", Modifier.weight(1f))
                        Switch(settings.showTime, { change(settings.copy(showTime = it)) },
                            Modifier.semantics { contentDescription = "Include time" })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton({
                            val date = settings.date ?: LocalDate.now()
                            DatePickerDialog(context, { _, year, month, day ->
                                change(settings.copy(date = LocalDate.of(year, month + 1, day)))
                            }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                        }) { Text(settings.date?.toString() ?: "Set custom date") }
                        if (settings.date != null) TextButton({ change(settings.copy(date = null)) }) { Text("Use today") }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Grain and color noise", Modifier.weight(1f))
                    Switch(settings.noise, { change(settings.copy(noise = it)) },
                        Modifier.semantics { contentDescription = "Grain and color noise" })
                }
                if (report != null) {
                    Text("CAMERA", fontSize = 11.sp, letterSpacing = 1.5.sp, color = paper)
                    Text("$report SDR, no extensions. Vendor HDR and retouching cannot be verified.",
                        Modifier.padding(top = 6.dp), color = muted, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        })
}

package dev.classycam

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.util.Rational
import android.util.Size
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import java.io.Closeable
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.hypot
import kotlin.math.min

val photos = Executors.newSingleThreadExecutor()

fun equivalentMm(focal: Float, width: Float, height: Float): Float {
    // Match the 4:3 viewport, including sensors that are wider than the viewfinder.
    val diagonal = min(maxOf(width, height) / 4, min(width, height) / 3) * 5
    return if (diagonal > 0f) focal * hypot(36f, 24f) / diagonal else 0f
}

private fun CameraCharacteristics.equivalent(focal: Float?): Float {
    val sensor = get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return 0f
    val active = get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
    val pixels = get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
    val width = if (active != null && pixels != null) sensor.width * active.width() / pixels.width else sensor.width
    val height = if (active != null && pixels != null) sensor.height * active.height() / pixels.height else sensor.height
    val length = focal ?: get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: return 0f
    return equivalentMm(length, width, height)
}

internal fun boundedSizes(sizes: List<Size>, budget: Int): List<Size> =
    sizes.filter { it.width.toLong() * it.height <= budget }
        .ifEmpty { listOfNotNull(sizes.minByOrNull { it.width.toLong() * it.height }) }

private fun resolution(width: Int, height: Int, budget: Int) = ResolutionSelector.Builder()
    .setResolutionStrategy(ResolutionStrategy(Size(width, height),
        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
    .setResolutionFilter { sizes, _ -> boundedSizes(sizes, budget) }
    .build()

internal fun previewResolution(longSide: Int, small: Boolean) = when {
    longSide in 1..640 -> resolution(640, 480, 854 * 480)
    small -> resolution(960, 720, 1280 * 720)
    else -> resolution(1440, 1080, 1920 * 1080)
}

internal fun framingRatio(settings: Settings, nativeMm: Float, targetMm: Int, minimum: Float): Float {
    val preset = if (settings.matchLens && nativeMm > 0f) (targetMm / nativeMm).coerceAtLeast(1f) else 1f
    return (settings.manualZoom ?: preset).coerceIn(minimum, MAX_ZOOM)
}

internal const val MAX_ZOOM = 8f

class CameraSession(
    private val context: Context,
    private val look: Look,
    private val front: Boolean,
    private val compatibility: Boolean,
    private val video: Boolean,
    private val retryWithDefaults: () -> Unit
) : Closeable {
    private val main = ContextCompat.getMainExecutor(context)
    val processor = ViewfinderEffect(look, compatibility, video, ::failure)
    private var provider: ProcessCameraProvider? = null
    private var config: SessionConfig? = null
    private var camera: Camera? = null
    private var capture: ImageCapture? = null
    internal var movie by mutableStateOf<MovieCapture?>(null)
        private set
    @Volatile private var flashAt = -1L
    @Volatile private var closed = false
    private var mirror = false
    private var photoRenderer: Renderer? = null
    var lastSaveMs by mutableLongStateOf(0)
        private set
    var lastMotionUri: Uri? = null
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    var ready by mutableStateOf(false)
        private set
    var flashAvailable by mutableStateOf(false)
        private set
    var screenFlash by mutableStateOf(false)
        private set
    var torch by mutableStateOf(false)
        private set
    var flipAvailable by mutableStateOf(false)
        private set
    var report by mutableStateOf("Checking camera controls…")
        private set
    var nativeMm by mutableStateOf(0f)
        private set
    var zoom by mutableStateOf(1f)
        private set
    var minimumZoom by mutableFloatStateOf(1f)
        private set
    var framing by mutableStateOf(false)
        private set
    private var zoomRequest = 0

    fun setFraming() {
        val bound = camera ?: return
        val state = bound.cameraInfo.zoomState.value ?: return
        val settings = processor.settings
        val target = look.presets[settings.preset].mm
        minimumZoom = state.minZoomRatio.coerceIn(.1f, 1f)
        val ratio = framingRatio(settings, nativeMm, target, minimumZoom)
        val desired = min(ratio, state.maxZoomRatio.coerceAtLeast(1f))
        if (!framing && desired == state.zoomRatio) {
            processor.cropZoom = ratio / desired
            zoom = ratio
            return
        }
        val request = ++zoomRequest
        framing = true
        val future = bound.cameraControl.setZoomRatio(desired)
        future.addListener({
            if (closed || request != zoomRequest) return@addListener
            runCatching { future.get() }.onFailure { Log.w("ClassyCam", "Zoom unavailable", it) }
            val actual = bound.cameraInfo.zoomState.value?.zoomRatio ?: 1f
            // Fixed-zoom cameras still get matching framing in the two shader paths.
            processor.cropZoom = (ratio / actual).coerceAtLeast(1f)
            zoom = actual * processor.cropZoom
            Log.i("ClassyCam", "Lens $nativeMm mm, target $target mm, camera $actual, total $zoom")
            framing = false
        }, main)
    }

    private fun failure(error: Throwable) {
        Log.e("ClassyCam", "Camera failed", error)
        main.execute {
            if (!closed) {
                movie?.stop()
                ready = false
                if (!compatibility) retryWithDefaults()
                else problem = "Camera unavailable. Close other camera apps and retry."
            }
        }
    }

    private val state = Observer<CameraState> {
        val error = it.error
        ready = it.type == CameraState.Type.OPEN && error == null
        if (error?.code == CameraState.ERROR_STREAM_CONFIG && !compatibility) {
            retryWithDefaults()
            return@Observer
        }
        if (error != null) problem = when (error.code) {
            CameraState.ERROR_CAMERA_DISABLED -> "Camera disabled. Check device privacy settings."
            CameraState.ERROR_CAMERA_IN_USE -> "Camera in use. Close the other camera app and retry."
            else -> "Camera interrupted. Check access and retry."
        }
        if (ready) {
            problem = null
            setFraming()
        }
    }

    private val torchObserver = Observer<Int> { torch = it == TorchState.ON }

    fun light(on: Boolean) {
        val bound = camera ?: return
        if (!video || !flashAvailable) return
        val future = bound.cameraControl.enableTorch(on)
        future.addListener({
            runCatching { future.get() }.onFailure { Log.w("ClassyCam", "Video light unavailable", it) }
        }, main)
    }

    fun start(owner: LifecycleOwner, view: PreviewView, rotation: Int) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (closed) return@addListener
            try {
                val cameras = future.get()
                provider = cameras
                val back = CameraSelector.DEFAULT_BACK_CAMERA
                val selfie = CameraSelector.DEFAULT_FRONT_CAMERA
                val hasBack = cameras.hasCamera(back)
                val hasFront = cameras.hasCamera(selfie)
                flipAvailable = hasBack && hasFront
                val selector = when {
                    hasFront && (front || !hasBack) -> selfie
                    hasBack -> back
                    else -> cameras.availableCameraInfos.first().cameraSelector
                }
                mirror = selector == selfie
                val info = cameras.getCameraInfo(selector)
                val chars = if (compatibility) null else info.cameraCharacteristics
                nativeMm = chars?.equivalent(null) ?: 0f
                screenFlash = !video && mirror && !info.hasFlashUnit()
                flashAvailable = info.hasFlashUnit() || screenFlash
                val small = compatibility || look.lowMemory
                val preview = Preview.Builder()
                    .setResolutionSelector(previewResolution(maxOf(view.width, view.height), small))
                    .setTargetRotation(rotation)
                    .setDynamicRange(DynamicRange.SDR)
                    .build()
                preview.setSurfaceProvider(view.surfaceProvider)
                // Avoid a three-stream requirement on cameras with limited hardware.
                val output = if (video) {
                    MovieCapture(context, rotation, small).also { movie = it }.capture
                } else ImageCapture.Builder()
                    .setResolutionSelector(if (small) resolution(2048, 1536, 2048 * 1536)
                        else resolution(3264, 2448, 4096 * 3072))
                    .setTargetRotation(rotation)
                    .setJpegQuality(96)
                    .camera2Interop { stillCaptureCallback = results("Still") }
                    .build().also { capture = it }
                val degrees = info.getSensorRotationDegrees(rotation)
                if (video) {
                    processor.videoRotation = degrees
                    processor.videoMirror = mirror
                }
                val portrait = degrees % 180 != 0
                val aspect = if (portrait) Rational(3, 4) else Rational(4, 3)
                val requests = mutableMapOf<CaptureRequest.Key<Int>, Int>()
                fun prefer(key: CaptureRequest.Key<Int>, modes: CameraCharacteristics.Key<IntArray>, vararg choices: Int) {
                    if (chars == null || key !in chars.availableCaptureRequestKeys) return
                    val available = chars[modes] ?: return
                    choices.firstOrNull { it in available }?.let { requests[key] = it }
                }
                prefer(CaptureRequest.NOISE_REDUCTION_MODE, CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES,
                    CaptureRequest.NOISE_REDUCTION_MODE_OFF, CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL)
                prefer(CaptureRequest.EDGE_MODE, CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES, CaptureRequest.EDGE_MODE_OFF)
                prefer(CaptureRequest.CONTROL_EFFECT_MODE, CameraCharacteristics.CONTROL_AVAILABLE_EFFECTS,
                    CaptureRequest.CONTROL_EFFECT_MODE_OFF)
                prefer(CaptureRequest.CONTROL_SCENE_MODE, CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES,
                    CaptureRequest.CONTROL_SCENE_MODE_DISABLED)
                Log.i("ClassyCam", "Requested ${requests.mapKeys { it.key.name }}, SDR, no extensions")
                val session = SessionConfig.Builder(preview, output)
                    .setViewPort(ViewPort.Builder(aspect, rotation).build())
                    .addEffect(processor.effect)
                    .camera2Interop {
                        for ((key, value) in requests) setCaptureRequestOption(key, value)
                        repeatingCaptureCallback = results("Preview", chars)
                    }.build()
                val bound = cameras.bindToLifecycle(owner, selector, session)
                config = session
                camera = bound
                bound.cameraInfo.cameraState.observe(owner, state)
                if (video) bound.cameraInfo.torchState.observe(owner, torchObserver)
                Log.i("ClassyCam", "Front=$mirror video=$video compatibility=$compatibility preview=${preview.resolutionInfo} still=${capture?.resolutionInfo}")
            } catch (e: Exception) {
                failure(e)
            }
        }, main)
    }

    private fun results(kind: String, chars: CameraCharacteristics? = null) = object : CameraCaptureSession.CaptureCallback() {
        private var reported = false
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            if (reported && kind == "Preview") return
            if (kind == "Still") {
                val flash = result[CaptureResult.FLASH_STATE]
                if (flash == CaptureResult.FLASH_STATE_FIRED || flash == CaptureResult.FLASH_STATE_PARTIAL) {
                    flashAt = result[CaptureResult.SENSOR_TIMESTAMP] ?: -1L
                }
            }
            reported = true
            fun status(mode: Int?) = when (mode) {
                null -> "unknown"
                0 -> "off"
                else -> "mode $mode"
            }
            val noise = result[CaptureResult.NOISE_REDUCTION_MODE]
            val nr = if (noise == CaptureResult.NOISE_REDUCTION_MODE_MINIMAL) "minimal" else status(noise)
            val edge = status(result[CaptureResult.EDGE_MODE])
            val effects = status(result[CaptureResult.CONTROL_EFFECT_MODE])
            val hdr = when (result[CaptureResult.CONTROL_SCENE_MODE]) {
                null -> "unknown"
                CaptureResult.CONTROL_SCENE_MODE_HDR -> "on"
                else -> "off"
            }
            val summary = "$kind • Noise reduction $nr, edge enhancement $edge, effects $effects, scene HDR $hdr."
            Log.i("ClassyCam", summary)
            val actual = chars?.equivalent(result[CaptureResult.LENS_FOCAL_LENGTH])
            main.execute {
                if (!closed) {
                    report = summary
                    if (actual != null && actual > 0f && nativeMm != actual) {
                        nativeMm = actual
                        setFraming()
                    }
                }
            }
        }
    }

    fun focus(view: PreviewView, x: Float, y: Float) {
        val cx = view.width / 2f
        val cy = view.height / 2f
        val point = view.meteringPointFactory.createPoint(
            cx + (x - cx) / processor.cropZoom, cy + (y - cy) / processor.cropZoom)
        camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
    }

    internal fun shoot(settings: Settings, flash: Int, screen: ImageCapture.ScreenFlash?, collectPair: Boolean,
                       booth: PhotoBooth? = null, complete: (Result<Uri>) -> Unit) {
        lastMotionUri = null
        val still = capture
        if (closed || !ready || framing || still == null) {
            complete(Result.failure(IOException("Camera is not ready")))
            return
        }
        val now = LocalDateTime.now()
        val start = SystemClock.elapsedRealtime()
        val cropZoom = processor.cropZoom
        val selfie = mirror
        if (screenFlash) still.setScreenFlash(screen)
        val mode = when {
            !flashAvailable || flash == ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_OFF
            screenFlash && screen != null -> ImageCapture.FLASH_MODE_SCREEN
            screenFlash -> ImageCapture.FLASH_MODE_OFF
            else -> flash
        }
        still.flashMode = mode
        still.takePicture(photos, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val motion = if (booth == null && processor.motionEnabled && processor.motionReady)
                    processor.captureMotion(image.imageInfo.timestamp) else null
                var motionUri: Uri? = null
                val result = runCatching {
                    val label = settings.label(now)
                    var pair: Result<SourcePhoto>? = null
                    // Release the camera's ImageProxy before waiting for post-roll,
                    // or a constrained HAL could stop issuing preview frames.
                    val output = image.use { frame ->
                        if (collectPair) pair = runCatching { sourcePhoto(frame) }
                        val source = frame.toBitmap()
                        try {
                            val gl = photoRenderer ?: Renderer(look, live = false).also { photoRenderer = it }
                            val lit = mode == ImageCapture.FLASH_MODE_ON || mode == ImageCapture.FLASH_MODE_SCREEN ||
                                (mode == ImageCapture.FLASH_MODE_AUTO && flashAt == frame.imageInfo.timestamp)
                            gl.photo(source, frame.cropRect, frame.imageInfo.rotationDegrees,
                                selfie, settings.copy(flashLit = lit), if (booth == null) label else "", cropZoom)
                        } finally {
                            source.recycle()
                        }
                    }
                    val photo = try {
                        booth?.add(output, label)
                        // The still is never lost when Motion hasn't warmed up,
                        // the stream is interrupted, or the encoder/export fails.
                        val clip = try { motion?.get(2700L, TimeUnit.MILLISECONDS) }
                            catch (error: Exception) {
                                Log.w("ClassyCam", "Motion interrupted", error)
                                null
                            }
                        motionUri = if (clip != null) try {
                            saveMotionPhoto(context, output, now, clip)
                        } catch (error: Exception) {
                            Log.w("ClassyCam", "Motion save failed; keeping still", error)
                            null
                        } else null
                        motionUri ?: save(context, output, now)
                    } finally {
                        output.recycle()
                    }
                    pair?.let {
                        try { saveSource(context, it.getOrThrow(), now) }
                        catch (error: Exception) { throw PairSaveException(error, photo) }
                    }
                    photo
                }
                motion?.cancel(false)
                val elapsed = SystemClock.elapsedRealtime() - start
                if (closed || result.isFailure || look.lowMemory) releaseRenderer()
                main.execute {
                    lastMotionUri = motionUri
                    if (result.isSuccess) {
                        lastSaveMs = elapsed
                        Log.i("ClassyCam", "Capture to saved JPEG: $elapsed ms")
                    }
                    complete(result)
                }
            }

            override fun onError(exception: ImageCaptureException) {
                main.execute { complete(Result.failure(exception)) }
            }
        })
    }

    // Only the single photo executor owns this EGL context, including disposal.
    private fun releaseRenderer() {
        photoRenderer?.close()
        photoRenderer = null
    }

    fun releasePhotoResources() = photos.execute { releaseRenderer() }

    override fun close() {
        movie?.stop()
        if (torch) light(false)
        closed = true
        camera?.cameraInfo?.cameraState?.removeObserver(state)
        camera?.cameraInfo?.torchState?.removeObserver(torchObserver)
        config?.let { provider?.unbind(it) }
        processor.close()
        releasePhotoResources()
    }
}

class PairSaveException(error: Exception, val photo: Uri? = null) : IOException("Source JPEG not saved", error)

private data class SourcePhoto(val bytes: ByteArray, val rotation: Int)

private fun sourcePhoto(image: ImageProxy): SourcePhoto {
    check(image.format == ImageFormat.JPEG)
    val buffer = image.planes.single().buffer.asReadOnlyBuffer().apply { rewind() }
    return SourcePhoto(ByteArray(buffer.remaining()).also(buffer::get), image.imageInfo.rotationDegrees)
}

private fun saveSource(context: Context, source: SourcePhoto, now: LocalDateTime) {
    publish(context, now, "_source") { uri ->
        val resolver = context.contentResolver
        checkNotNull(resolver.openOutputStream(uri)).use { stream ->
            stream.write(source.bytes)
        }
        // CameraX sometimes supplies rotation separately from the JPEG's EXIF tag.
        checkNotNull(resolver.openFileDescriptor(uri, "rw")).use { file ->
            val exif = ExifInterface(file.fileDescriptor)
            if (source.rotation != exif.rotationDegrees) {
                exif.resetOrientation()
                exif.rotate(source.rotation)
                exif.saveAttributes()
            }
        }
    }
}

fun save(context: Context, photo: Bitmap, now: LocalDateTime): Uri =
    publish(context, now, "") { uri ->
        val stream = context.contentResolver.openOutputStream(uri) ?: throw IOException("Couldn't open photo")
        stream.use {
            if (!photo.compress(Bitmap.CompressFormat.JPEG, 90, it)) throw IOException("JPEG write failed")
        }
    }

internal fun publish(context: Context, now: LocalDateTime, suffix: String, write: (Uri) -> Unit): Uri {
    val resolver = context.contentResolver
    val name = now.format(DateTimeFormatter.ofPattern("'CC_'yyyyMMdd_HHmmss_SSS", Locale.US)) + suffix + ".jpg"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ClassyCam")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw IOException("Couldn't create photo")
    try {
        write(uri)
        if (Build.VERSION.SDK_INT >= 29) {
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            if (resolver.update(uri, done, null, null) != 1) throw IOException("Couldn't publish photo")
        }
        return uri
    } catch (error: Throwable) {
        runCatching { resolver.delete(uri, null, null) }.onFailure { error.addSuppressed(it) }
        throw error
    }
}

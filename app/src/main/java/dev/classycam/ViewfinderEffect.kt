package dev.classycam

import android.graphics.SurfaceTexture
import android.opengl.EGLSurface
import android.opengl.GLES30.glDeleteTextures
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.Closeable
import java.util.concurrent.Executor
import java.util.concurrent.CompletableFuture
import kotlin.math.roundToInt

class ViewfinderEffect(look: Look, compatibility: Boolean, private val video: Boolean,
                       private val failure: (Throwable) -> Unit) : SurfaceProcessor, Closeable {
    private val thread = HandlerThread("ClassyCam preview").apply { start() }
    private val handler = Handler(thread.looper)
    private val executor = Executor { handler.post(it) }
    val effect = object : CameraEffect(if (video) PREVIEW or VIDEO_CAPTURE else PREVIEW,
        executor, this@ViewfinderEffect, { failure(it) }) {}
    var videoRotation = 0
    var videoMirror = false
    private val renderer = lazy { Renderer(look, true, compatibility, videoRotation, videoMirror, recordable = !video) }
    private val outputs = mutableMapOf<SurfaceOutput, EGLSurface>()
    private var active: SurfaceTexture? = null
    private var inputs = 0
    private var closing = false
    private val raw = FloatArray(16)
    private val matrix = FloatArray(16)
    @Volatile var settings = Settings()
    @Volatile var cropZoom = 1f
    @Volatile var label = ""
    var rate by mutableStateOf("")
        private set

    @Volatile var motionEnabled = false
        set(value) {
            if (field == value) return
            field = value
            handler.post {
                stopMotion()
                motionUnavailable = false
            }
        }
    var motionReady by mutableStateOf(false)
        private set
    var motionUnavailable by mutableStateOf(false)
        private set
    private var motionEncoder: MotionEncoder? = null
    private var motionWindow: EGLSurface? = null
    private var motionSource: Size? = null
    private var motionStyle: Pair<Settings, Float>? = null
    private data class PendingMotion(val timestamp: Long, val result: CompletableFuture<MotionClip?>)
    private val pending = mutableListOf<PendingMotion>()

    // CameraX ImageCapture and SurfaceTexture use the camera's timestamps, so
    // the JPEG is paired to the actual exposure, not the UI tap or JPEG latency.
    internal fun captureMotion(shutterNs: Long): CompletableFuture<MotionClip?> {
        val result = CompletableFuture<MotionClip?>()
        if (!motionEnabled || video || shutterNs <= 0 || !handler.post {
                if (!motionEnabled || closing || motionEncoder?.ready != true) result.complete(null)
                else {
                    val request = PendingMotion(shutterNs, result)
                    pending += request
                    drainMotion()
                    handler.postDelayed({
                        pending.remove(request)
                        result.complete(null)
                    }, 2500L)
                }
            }) result.complete(null)
        return result
    }

    private fun stopMotion() {
        pending.forEach { it.result.complete(null) }
        pending.clear()
        motionWindow?.let { runCatching { renderer.value.detach(it) } }
        motionWindow = null
        motionEncoder?.let { runCatching { it.close() } }
        motionEncoder = null
        motionSource = null
        motionStyle = null
        motionReady = false
    }

    private fun failMotion(error: Throwable) {
        Log.w("ClassyCam", "Motion unavailable; still capture remains active", error)
        stopMotion()
        motionUnavailable = true
    }

    private fun drainMotion() {
        val encoder = motionEncoder ?: return
        try {
            encoder.drain()
            motionReady = encoder.ready
            val requests = pending.iterator()
            while (requests.hasNext()) {
                val request = requests.next()
                if (request.result.isDone) requests.remove()
                else if (encoder.finished(request.timestamp)) {
                    request.result.complete(encoder.clip(request.timestamp))
                    requests.remove()
                }
            }
        } catch (error: Exception) {
            failMotion(error)
        }
    }

    private fun prepareMotion(size: Size, current: Settings, zoom: Float, timestamp: Long): MotionTarget? {
        if (video || !motionEnabled) {
            if (motionEncoder != null) stopMotion()
            return null
        }
        // Do not include the transient flash-lit flag: the captured light
        // changing naturally during exposure belongs in the motion.
        val style = current.copy(flashLit = false) to zoom
        if (motionEncoder != null && (motionSource != size || motionStyle != style)) stopMotion()
        if (motionUnavailable) return null
        return try {
            if (motionEncoder == null) {
                val encoder = MotionEncoder(motionSize(size))
                motionEncoder = encoder
                motionWindow = renderer.value.window(encoder.input)
                motionSource = size
                motionStyle = style
            }
            drainMotion()
            val encoder = motionEncoder
            val window = motionWindow
            if (encoder != null && window != null && encoder.wantsFrame(timestamp))
                MotionTarget(window, encoder.size, timestamp) else null
        } catch (error: Exception) {
            failMotion(error)
            null
        }
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (closing) {
            request.willNotProvideSurface()
            return
        }
        try {
            stopMotion()
            motionUnavailable = false
            val id = renderer.value.input()
            val texture = SurfaceTexture(id)
            texture.setDefaultBufferSize(request.resolution.width, request.resolution.height)
            val surface = Surface(texture)
            inputs++
            active = texture
            var previous = -1L
            var start = 0L
            var frames = 0
            texture.setOnFrameAvailableListener({ frame ->
                if (!closing && frame === active) {
                    try {
                        frame.updateTexImage()
                        // Several callbacks can refer to the same frame after a slow draw.
                        if (outputs.isEmpty() || frame.timestamp == previous && previous > 0) return@setOnFrameAvailableListener
                        previous = frame.timestamp
                        frame.getTransformMatrix(raw)
                        val current = settings
                        val zoom = cropZoom
                        var target = prepareMotion(outputs.keys.first().size, current, zoom, frame.timestamp)
                        for ((output, window) in outputs) {
                            output.updateTransformMatrix(matrix, raw)
                            val motionOk = renderer.value.preview(window, output.size, id, matrix, current, label,
                                zoom, if (video) frame.timestamp else 0L, target)
                            if (target != null) {
                                if (motionOk) drainMotion()
                                else failMotion(IllegalStateException("Could not render Motion frame"))
                                target = null
                            }
                        }
                        val now = SystemClock.elapsedRealtime()
                        frames++
                        if (start == 0L || now - start > 3500) {
                            start = now
                            frames = 0
                        } else if (now - start >= 2000) {
                            val fps = (frames * 1000f / (now - start)).roundToInt()
                            val size = outputs.keys.first().size
                            rate = "${size.width} × ${size.height}   ·   $fps fps"
                            start = now
                            frames = 0
                        }
                    } catch (e: Exception) {
                        active = null
                        stopMotion()
                        failure(e)
                    }
                }
            }, handler)
            request.provideSurface(surface, executor) {
                if (texture === active) {
                    active = null
                    stopMotion()
                }
                surface.release()
                texture.release()
                glDeleteTextures(1, intArrayOf(id), 0)
                inputs--
                finishIfIdle()
            }
        } catch (e: Exception) {
            request.willNotProvideSurface()
            failure(e)
        }
    }

    override fun onOutputSurface(output: SurfaceOutput) {
        if (closing) return output.close()
        try {
            val surface = output.getSurface(executor) { release(output) }
            outputs[output] = renderer.value.window(surface)
        } catch (e: Exception) {
            output.close()
            failure(e)
        }
    }

    private fun release(output: SurfaceOutput) {
        outputs.remove(output)?.let { renderer.value.detach(it) }
        if (outputs.isEmpty()) stopMotion()
        output.close()
    }

    override fun close() {
        handler.post {
            closing = true
            stopMotion()
            outputs.keys.toList().forEach(::release)
            finishIfIdle()
        }
    }

    private fun finishIfIdle() {
        // CameraX can still own the input texture after unbind returns.
        if (closing && inputs == 0) {
            if (renderer.isInitialized()) renderer.value.close()
            thread.quitSafely()
        }
    }
}

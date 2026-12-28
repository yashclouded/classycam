package dev.classycam

import android.graphics.SurfaceTexture
import android.opengl.EGLSurface
import android.opengl.GLES30.glDeleteTextures
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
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
    private val renderer = lazy { Renderer(look, true, compatibility, videoRotation, videoMirror) }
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

    override fun onInputSurface(request: SurfaceRequest) {
        if (closing) {
            request.willNotProvideSurface()
            return
        }
        try {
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
                        for ((output, window) in outputs) {
                            output.updateTransformMatrix(matrix, raw)
                            renderer.value.preview(window, output.size, id, matrix, settings, label,
                                cropZoom, if (video) frame.timestamp else 0L)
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
                        failure(e)
                    }
                }
            }, handler)
            request.provideSurface(surface, executor) {
                if (texture === active) active = null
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
        output.close()
    }

    override fun close() {
        handler.post {
            closing = true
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

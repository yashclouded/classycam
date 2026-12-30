package dev.classycam

import android.graphics.Bitmap
import android.graphics.Rect
import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.EGLSurface
import android.opengl.EGLExt
import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Size
import android.view.Surface
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val VERTEX = """
uniform mat4 transform;
uniform float cropZoom;
out vec2 uv;
out vec2 frame;
void main() {
    frame = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    gl_Position = vec4(frame * 2.0 - 1.0, 0.0, 1.0);
#ifdef LIVE
    frame.y = 1.0 - frame.y;
#endif
    uv = (transform * vec4((frame - 0.5) / cropZoom + 0.5, 0.0, 1.0)).xy;
}
"""

private fun shader(type: Int, code: String): Int {
    val id = glCreateShader(type)
    glShaderSource(id, code)
    glCompileShader(id)
    val status = IntArray(1)
    glGetShaderiv(id, GL_COMPILE_STATUS, status, 0)
    check(status[0] != 0) { glGetShaderInfoLog(id) }
    return id
}

// Each instance owns one thread's EGL context. A still readback cannot stall the preview queue.
class Renderer(private val look: Look, private val live: Boolean, legacySampler: Boolean = false,
               videoRotation: Int = 0, videoMirror: Boolean = false, recordable: Boolean = false) : Closeable {
    private val display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: android.opengl.EGLContext
    private val idle: EGLSurface
    private val target = if (live) GL_TEXTURE_EXTERNAL_OES else GL_TEXTURE_2D
    private val grade: Int
    private val finish: Int
    private val cameraCopy: Int
    private val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    // CameraX rotates the shared video stream after this effect. Work upright for faces and lettering.
    private val swapAxes = videoRotation % 180 != 0
    private val upright = identity.clone().apply {
        Matrix.translateM(this, 0, .5f, .5f, 0f)
        if (videoMirror) Matrix.scaleM(this, 0, -1f, 1f, 1f)
        Matrix.rotateM(this, 0, videoRotation.toFloat(), 0f, 0f, 1f)
        Matrix.translateM(this, 0, -.5f, -.5f, 0f)
    }
    // Input textures have their Y axis flipped by SurfaceTexture.
    private val sampling = if (videoMirror || videoRotation != 0) identity.clone().apply {
        Matrix.translateM(this, 0, .5f, .5f, 0f)
        Matrix.rotateM(this, 0, videoRotation.toFloat(), 0f, 0f, 1f)
        if (videoMirror) Matrix.scaleM(this, 0, -1f, 1f, 1f)
        Matrix.translateM(this, 0, -.5f, -.5f, 0f)
    } else null
    private val rotated = FloatArray(16)
    private val framebuffer = IntArray(2)
    private var scene = 0
    private var sceneW = 0
    private var sceneH = 0
    private var currentPreset: Preset? = null
    private val faces = Faces(look.app, live)
    private val meter = SceneMeter(live)
    var faceCount = 0
        private set
    private var faceTexture: Bitmap? = null
    private var stampKey = ""
    private var stampWidth = 1
    private var stampHeight = 1
    private var scanBytes = ByteBuffer.allocateDirect(0)
    private var photoBytes = ByteBuffer.allocateDirect(0)
    private val maxTexture: Int
    private val maxOutput: Int

    private fun program(fragment: String, legacyVertex: String? = null): Int {
        val header = if (legacyVertex != null) "" else "#version 300 es\n" + if (live) "#define LIVE\n" else ""
        val id = glCreateProgram()
        glAttachShader(id, shader(GL_VERTEX_SHADER, legacyVertex ?: (header + VERTEX)))
        glAttachShader(id, shader(GL_FRAGMENT_SHADER, header + fragment))
        glLinkProgram(id)
        val status = IntArray(1)
        glGetProgramiv(id, GL_LINK_STATUS, status, 0)
        check(status[0] != 0) { glGetProgramInfoLog(id) }
        return id
    }

    init {
        check(eglInitialize(display, null, 0, null, 0))
        val configs = arrayOfNulls<EGLConfig>(1)
        val attributes = intArrayOf(
            EGL_RENDERABLE_TYPE, 0x40, // EGL_OPENGL_ES3_BIT
            EGL_SURFACE_TYPE, EGL_PBUFFER_BIT or EGL_WINDOW_BIT,
            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE
        )
        // Encoder input windows need a recordable EGL config. Still preview
        // remains available if this device exposes only the original config.
        val count = IntArray(1)
        val recordingAttributes = attributes.copyOf(attributes.size - 1) + intArrayOf(0x3142, 1, EGL_NONE)
        if (!recordable || !eglChooseConfig(display, recordingAttributes, 0, configs, 0, 1, count, 0) || count[0] == 0) {
            check(eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0)
        }
        config = checkNotNull(configs[0])
        context = eglCreateContext(display, config, EGL_NO_CONTEXT,
            intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE), 0)
        check(context != EGL_NO_CONTEXT)
        idle = pbuffer(1, 1)
        current(idle)
        val limit = IntArray(1)
        glGetIntegerv(GL_MAX_TEXTURE_SIZE, limit, 0)
        maxTexture = limit[0]
        fun pbufferLimit(key: Int): Int {
            check(eglGetConfigAttrib(display, config, key, limit, 0))
            return limit[0]
        }
        maxOutput = minOf(maxTexture, pbufferLimit(EGL_MAX_PBUFFER_WIDTH), pbufferLimit(EGL_MAX_PBUFFER_HEIGHT))
        check(maxOutput > 0)
        val direct = live && !legacySampler && glGetString(GL_EXTENSIONS).contains("GL_OES_EGL_image_external_essl3")
        val extension = if (direct) "#extension GL_OES_EGL_image_external_essl3 : require\n#define EXTERNAL_SOURCE\n" else ""
        grade = program(extension + look.fragment)
        finish = program(look.finish)
        cameraCopy = if (live && !direct) legacyCameraProgram() else 0
        glUseProgram(grade)
        // Unit zero can return black on the first offscreen draw on the Android emulator.
        glUniform1i(glGetUniformLocation(grade, "source"), 5)
        glUniform1i(glGetUniformLocation(grade, "lut"), 1)
        glUniform1i(glGetUniformLocation(grade, "skin"), 3)
        glUseProgram(finish)
        glUniformMatrix4fv(glGetUniformLocation(finish, "transform"), 1, false, upright, 0)
        glUniform1f(glGetUniformLocation(finish, "cropZoom"), 1f)
        glUniform1i(glGetUniformLocation(finish, "digits"), 2)
        glUniform1i(glGetUniformLocation(finish, "scene"), 4)
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
        glActiveTexture(GL_TEXTURE1)
        texture(GL_TEXTURE_3D)
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE)
        for (unit in GL_TEXTURE2..GL_TEXTURE3) {
            glActiveTexture(unit)
            texture(GL_TEXTURE_2D)
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, ByteBuffer.allocateDirect(4))
        }
        glGenFramebuffers(if (cameraCopy == 0) 1 else 2, framebuffer, 0)
        glActiveTexture(GL_TEXTURE5)
        if (cameraCopy != 0) {
            val copy = texture(GL_TEXTURE_2D)
            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer[1])
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, copy, 0)
            glBindFramebuffer(GL_FRAMEBUFFER, 0)
            glActiveTexture(GL_TEXTURE6)
        }
        checkGl()
    }

    // Some ES 3 devices can read camera textures only in a GLSL ES 1.00 shader.
    private fun legacyCameraProgram(): Int {
        val id = program("""
            #extension GL_OES_EGL_image_external : require
            precision highp float;
            uniform samplerExternalOES source;
            varying vec2 uv;
            void main() { gl_FragColor = texture2D(source, uv); }
        """, """
            attribute vec2 position;
            uniform mat4 transform;
            uniform float cropZoom;
            varying vec2 uv;
            void main() {
                gl_Position = vec4(position, 0.0, 1.0);
                uv = (transform * vec4(position * 0.5 / cropZoom + 0.5, 0.0, 1.0)).xy;
            }
        """)
        glUseProgram(id)
        glUniform1i(glGetUniformLocation(id, "source"), 6)
        val triangle = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer()
        triangle.put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)).rewind()
        val buffer = IntArray(1)
        glGenBuffers(1, buffer, 0)
        glBindBuffer(GL_ARRAY_BUFFER, buffer[0])
        glBufferData(GL_ARRAY_BUFFER, 24, triangle, GL_STATIC_DRAW)
        val position = glGetAttribLocation(id, "position")
        glVertexAttribPointer(position, 2, GL_FLOAT, false, 0, 0)
        glEnableVertexAttribArray(position)
        return id
    }

    private fun checkGl() {
        val error = glGetError()
        check(error == GL_NO_ERROR) { "GL error 0x${error.toString(16)}" }
    }

    private fun texture(kind: Int, filter: Int = GL_LINEAR): Int {
        val names = IntArray(1)
        glGenTextures(1, names, 0)
        glBindTexture(kind, names[0])
        glTexParameteri(kind, GL_TEXTURE_MIN_FILTER, filter)
        glTexParameteri(kind, GL_TEXTURE_MAG_FILTER, filter)
        glTexParameteri(kind, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(kind, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        return names[0]
    }

    fun input() = texture(target)

    fun window(surface: Surface): EGLSurface =
        eglCreateWindowSurface(display, config, surface, intArrayOf(EGL_NONE), 0)
            .also { check(it != EGL_NO_SURFACE) }

    private fun pbuffer(w: Int, h: Int): EGLSurface =
        eglCreatePbufferSurface(display, config, intArrayOf(EGL_WIDTH, w, EGL_HEIGHT, h, EGL_NONE), 0)
            .also { check(it != EGL_NO_SURFACE) }

    private fun current(surface: EGLSurface) {
        check(eglMakeCurrent(display, surface, surface, context))
    }

    fun detach(surface: EGLSurface) {
        current(idle)
        eglDestroySurface(display, surface)
    }

    fun preview(window: EGLSurface, size: Size, input: Int, matrix: FloatArray, settings: Settings,
                label: String, cropZoom: Float, timestamp: Long = 0L, motion: MotionTarget? = null): Boolean {
        current(window)
        val w = if (swapAxes) size.height else size.width
        val h = if (swapAxes) size.width else size.height
        val transform = if (sampling == null) matrix else {
            Matrix.multiplyMM(rotated, 0, matrix, 0, sampling, 0)
            rotated
        }
        if (cameraCopy != 0) glActiveTexture(GL_TEXTURE6)
        glBindTexture(target, input)
        if (cameraCopy == 0) draw(w, h, transform, settings, label, cropZoom)
        else {
            glActiveTexture(GL_TEXTURE5)
            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer[1])
            if (sceneW != w || sceneH != h) {
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, null)
                check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE)
            }
            glUseProgram(cameraCopy)
            glUniformMatrix4fv(glGetUniformLocation(cameraCopy, "transform"), 1, false, transform, 0)
            glUniform1f(glGetUniformLocation(cameraCopy, "cropZoom"), cropZoom)
            glViewport(0, 0, w, h)
            glDrawArrays(GL_TRIANGLES, 0, 3)
            glBindFramebuffer(GL_FRAMEBUFFER, 0)
            draw(w, h, identity, settings, label, 1f)
            glActiveTexture(GL_TEXTURE6)
        }
        // Copy the finished preview BEFORE its swap, without rerunning the
        // effects or reading frames back to the CPU. Both surfaces share EGL.
        val motionOk = if (motion == null) true else try {
            check(eglMakeCurrent(display, motion.window, window, context))
            glBindFramebuffer(GL_READ_FRAMEBUFFER, 0)
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, 0)
            glBlitFramebuffer(0, 0, size.width, size.height, 0, 0,
                motion.size.width, motion.size.height, GL_COLOR_BUFFER_BIT, GL_LINEAR)
            checkGl()
            check(EGLExt.eglPresentationTimeANDROID(display, motion.window, motion.timestamp))
            check(eglSwapBuffers(display, motion.window))
            true
        } catch (_: Exception) {
            // A codec/EGL failure must never take the still camera down.
            false
        } finally {
            current(window)
        }
        // Keep the camera clock through the GPU pass for video and audio sync.
        if (timestamp > 0L) EGLExt.eglPresentationTimeANDROID(display, window, timestamp)
        check(eglSwapBuffers(display, window)) { "Preview surface unavailable" }
        return motionOk
    }

    fun photo(source: Bitmap, crop: Rect, rotation: Int, mirror: Boolean, settings: Settings, label: String, cropZoom: Float = 1f): Bitmap {
        val w = crop.width()
        val h = crop.height()
        require(w > 0 && h > 0 && Rect(0, 0, source.width, source.height).contains(crop))
        val maxPixels = if (look.presets[settings.preset].megapixels == 5) 2592 * 1944 else 3264 * 2448
        val scale = minOf(1.0, sqrt(min(maxPixels, look.pixelLimit).toDouble() / w / h),
            maxOutput.toDouble() / maxOf(w, h))
        val swap = rotation % 180 != 0
        val width = ((if (swap) h else w) * scale).roundToInt().coerceAtLeast(1)
        val height = ((if (swap) w else h) * scale).roundToInt().coerceAtLeast(1)
        // Readback row zero becomes the top row of the Android bitmap.
        val matrix = FloatArray(16)
        Matrix.setIdentityM(matrix, 0)
        Matrix.translateM(matrix, 0, crop.exactCenterX() / source.width, crop.exactCenterY() / source.height, 0f)
        Matrix.scaleM(matrix, 0, w.toFloat() / source.width, h.toFloat() / source.height, 1f)
        Matrix.rotateM(matrix, 0, -rotation.toFloat(), 0f, 0f, 1f)
        Matrix.scaleM(matrix, 0, if (mirror) -1f else 1f, 1f, 1f)
        Matrix.translateM(matrix, 0, -0.5f, -0.5f, 0f)
        current(idle)
        val output = pbuffer(width, height)
        // Preserve exact pixels in an ungraded, unscaled crop, including right-angle rotations.
        val exact = settings.intensity == 0f && cropZoom == 1f && scale == 1.0 &&
            rotation % 90 == 0 && maxOf(source.width, source.height) <= maxTexture
        val id = texture(target, if (exact) GL_NEAREST else GL_LINEAR)
        try {
            current(output)
            val ratio = maxTexture.toDouble() / maxOf(source.width, source.height)
            if (ratio >= 1.0) GLUtils.texImage2D(target, 0, source, 0)
            else {
                // Crop coordinates are normalized, so they remain valid on smaller GPUs.
                val resized = Bitmap.createScaledBitmap(source, (source.width * ratio).roundToInt().coerceAtLeast(1),
                    (source.height * ratio).roundToInt().coerceAtLeast(1), true)
                try { GLUtils.texImage2D(target, 0, resized, 0) } finally { resized.recycle() }
            }
            draw(width, height, matrix, settings, label, cropZoom)
            val count = width * height * 4
            if (photoBytes.capacity() < count) photoBytes = ByteBuffer.allocateDirect(count)
            photoBytes.rewind()
            glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, photoBytes)
            checkGl()
            return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(photoBytes) }
        } finally {
            glDeleteTextures(1, intArrayOf(id), 0)
            detach(output)
        }
    }

    // Read only a reduced, upright frame for landmark detection, before any styling.
    private fun scan(w: Int, h: Int, faces: Boolean): Bitmap {
        val limit = if (faces) 512 else 64
        val scale = min(1f, limit.toFloat() / maxOf(w, h))
        val sw = (w * scale).roundToInt().coerceAtLeast(1)
        val sh = (h * scale).roundToInt().coerceAtLeast(1)
        glUniform1i(glGetUniformLocation(grade, "scan"), if (faces) 2 else 1)
        glViewport(0, 0, sw, sh)
        glDrawArrays(GL_TRIANGLES, 0, 3)
        val bytes = sw * sh * 4
        if (scanBytes.capacity() < bytes) scanBytes = ByteBuffer.allocateDirect(bytes)
        scanBytes.rewind()
        glReadPixels(0, 0, sw, sh, GL_RGBA, GL_UNSIGNED_BYTE, scanBytes)
        glUniform1i(glGetUniformLocation(grade, "scan"), 0)
        return Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(scanBytes) }
    }

    private fun draw(w: Int, h: Int, matrix: FloatArray, settings: Settings, label: String, cropZoom: Float) {
        val preset = look.presets[settings.preset]
        val strength = settings.intensity
        if (currentPreset !== preset) {
            glActiveTexture(GL_TEXTURE1)
            glTexImage3D(GL_TEXTURE_3D, 0, GL_RGB8, LUT_SIZE, LUT_SIZE, LUT_SIZE, 0,
                GL_RGB, GL_UNSIGNED_BYTE, preset.table.duplicate())
            currentPreset = preset
        }

        glUseProgram(grade)
        glUniformMatrix4fv(glGetUniformLocation(grade, "transform"), 1, false, matrix, 0)
        glUniform1f(glGetUniformLocation(grade, "cropZoom"), cropZoom)
        glUniform1f(glGetUniformLocation(grade, "intensity"), strength)
        val night = settings.nightAssist && strength > 0f
        val light = meter.read(settings.adaptive && strength > 0f, night) { scan(w, h, faces = false) }
        val flash = if (night && settings.flashLit) 1f else 0f
        glUniform2f(glGetUniformLocation(grade, "lowLight"), meter.darkness, flash)
        glUniform4fv(glGetUniformLocation(grade, "lighting"), 1, light, 0)
        val mask = if (settings.glow > 0f && strength > 0f) faces.mask { scan(w, h, faces = true) } else null
        faceCount = if (mask == null && faces.count > 0) 0 else faces.count
        if (mask != null && mask !== faceTexture) {
            glActiveTexture(GL_TEXTURE3)
            GLUtils.texImage2D(GL_TEXTURE_2D, 0, mask, 0)
            faceTexture = mask
        }
        val lift = if (mask == null) 0f else preset.glowEV * settings.glow * (2 - settings.glow) * strength
        glUniform1f(glGetUniformLocation(grade, "glowEV"), lift)
        glActiveTexture(GL_TEXTURE4)
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer[0])
        if (w != sceneW || h != sceneH) {
            if (scene != 0) glDeleteTextures(1, intArrayOf(scene), 0)
            scene = texture(GL_TEXTURE_2D)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR)
            // finish.frag never samples beyond the widest bloom radius.
            val lastBloom = ceil(log2(min(w, h) * .007).coerceAtLeast(0.0) + 2.25).toInt()
            val levels = min(Int.SIZE_BITS - maxOf(w, h).countLeadingZeroBits(), lastBloom + 1)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, levels - 1)
            glTexStorage2D(GL_TEXTURE_2D, levels, GL_RGBA8, w, h)
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, scene, 0)
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE)
            sceneW = w
            sceneH = h
        }
        glViewport(0, 0, w, h)
        glDrawArrays(GL_TRIANGLES, 0, 3)
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glGenerateMipmap(GL_TEXTURE_2D)
        glActiveTexture(GL_TEXTURE5)
        glUseProgram(finish)
        val dark = meter.darkness * strength
        glUniform1f(glGetUniformLocation(finish, "darkness"), dark)
        glUniform1f(glGetUniformLocation(finish, "halation"), preset.halation * strength * (1f - .52f * flash))
        glUniform4f(glGetUniformLocation(finish, "lens"), preset.vignette * strength,
            preset.bloom * strength * (1f - .55f * flash), preset.fringe * strength, preset.leak * strength)
        val noise = if (settings.noise) strength else 0f
        glUniform3f(glGetUniformLocation(finish, "sensor"), preset.grain * noise * (1f - .40f * dark),
            preset.chroma * noise * (1f - .82f * dark), preset.sharpness * strength * (1f - .44f * dark))
        val short = min(w, h)
        if (label.isNotEmpty() && stampKey != "$short/$label") {
            val stamp = look.stamp(label, short)
            glActiveTexture(GL_TEXTURE2)
            GLUtils.texImage2D(GL_TEXTURE_2D, 0, stamp, 0)
            glActiveTexture(GL_TEXTURE5)
            stampWidth = stamp.width
            stampHeight = stamp.height
            stamp.recycle()
            stampKey = "$short/$label"
        }
        val margin = stampMargin(short)
        val origin = glGetUniformLocation(finish, "stampOrigin")
        val dimensions = glGetUniformLocation(finish, "stampSize")
        if (label.isEmpty()) glUniform2f(origin, 2f, 2f)
        else glUniform2f(origin, 1f - (stampWidth + margin) / w, 1f - (stampHeight + margin) / h)
        glUniform2f(dimensions, stampWidth.toFloat() / w, stampHeight.toFloat() / h)
        if (swapAxes) glViewport(0, 0, h, w)
        glDrawArrays(GL_TRIANGLES, 0, 3)
        checkGl()
    }

    override fun close() {
        faces.close()
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
        eglDestroySurface(display, idle)
        eglDestroyContext(display, context)
        eglReleaseThread()
        eglTerminate(display)
    }
}

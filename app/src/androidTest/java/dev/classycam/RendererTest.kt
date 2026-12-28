package dev.classycam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class RendererTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val look = Look(context)
    private val example = LocalDateTime.of(2026, 12, 26, 9, 7)

    private val full = Settings(glow = 0f, noise = false)
    private val off = full.withIntensity(0f)

    @Test fun framingAndIntensity() {
        val native = equivalentMm(5.06f, 7.6f, 5.7f)
        assertEquals(23.05f, native, 0.02f)
        assertEquals(native, equivalentMm(5.06f, 5.7f, 8.2f), 0.001f)
        assertEquals(0f, equivalentMm(5.06f, 0f, 0f), 0f)
        assertEquals(1.43f, look.presets[0].mm / native, 0.01f)
        assertEquals(1.26f, look.presets[1].mm / native, 0.01f)
        assertEquals(8, look.presets.map { it.name }.distinct().size)
        val next = off.copy(preset = 1)
        assertEquals(1f, next.intensity, 0f)
        assertEquals(0f, next.withIntensity(0.7f).copy(preset = off.preset).intensity, 0f)
    }

    @Test fun dateFormatting() {
        assertEquals("’26 12 26", Settings().label(example))
        assertEquals("", Settings(stamp = false).label(example))
        val custom = Settings(order = DateOrder.DMY, date = LocalDate.of(2004, 2, 29), showTime = true)
        assertEquals("29 02 ’04  09:07", custom.label(example))
        assertEquals("02 29 ’04  09:07", custom.copy(order = DateOrder.MDY).label(example))
    }

    @Test fun distinctTonesAndCleanBypass() {
        val colors = intArrayOf(30, 128, 224).map { Color.rgb(it, it, it) }
        val image = Bitmap.createBitmap(IntArray(480 * 320) { colors[it % 480 / 160] },
            480, 320, Bitmap.Config.ARGB_8888)
        val bounds = Rect(0, 0, image.width, image.height)
        val samples = mutableSetOf<List<Int>>()
        Renderer(look, live = false).use { gl ->
            for (index in look.presets.indices) {
                val settings = full.copy(preset = index)
                val clean = gl.photo(image, bounds, 0, false, settings.withIntensity(0f), "")
                assertTrue("Bypass ${look.presets[index].name}", clean.sameAs(image))
                clean.recycle()
                val bypass = gl.photo(image, bounds, 0, false, settings.copy(adaptive = true).withIntensity(0f), "")
                assertTrue(bypass.sameAs(image))
                bypass.recycle()
                val output = gl.photo(image, bounds, 0, false, settings, "")
                val patch = listOf(80, 240, 400).map { output.getPixel(it, 160) }
                assertTrue(samples.add(patch))
                if (index == Settings().preset) {
                    assertTrue(Color.blue(patch.first()) > Color.red(patch.first()))
                    assertTrue(Color.red(patch.last()) > Color.blue(patch.last()))
                }
                output.recycle()
            }
        }
    }

    @Test fun offscreenShader() {
        val src = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.GRAY)
        src.setPixel(10, 20, Color.RED)
        src.setPixel(10, 879, Color.BLUE)
        src.setPixel(1189, 20, Color.GREEN)
        val crop = Rect(10, 20, 1190, 880)
        Renderer(look, live = false).use { renderer ->
            val turned = renderer.photo(src, crop, 90, false, off, "")
            assertEquals(crop.height(), turned.width)
            assertEquals(crop.width(), turned.height)
            assertEquals(Color.BLUE, turned.getPixel(0, 0))
            assertEquals(Color.RED, turned.getPixel(turned.width - 1, 0))
            val selfie = renderer.photo(src, crop, 90, true, off, "")
            assertEquals(Color.RED, selfie.getPixel(0, 0))
            assertEquals(Color.GREEN, selfie.getPixel(0, selfie.height - 1))
            val plain = renderer.photo(src, crop, 0, false, full, "")
            val gray = plain.getPixel(590, 440)
            assertTrue(Color.red(gray) > Color.green(gray) && Color.green(gray) > Color.blue(gray))
            val stamped = renderer.photo(src, crop, 0, false, full, Settings().label(example))
            assertEquals(gray, stamped.getPixel(590, 440))
            var ink = 0
            for (y in 0 until plain.height) for (x in 0 until plain.width) {
                if (plain.getPixel(x, y) != stamped.getPixel(x, y)) {
                    assertTrue(x > 790 && y > 770)
                    ink++
                }
            }
            assertTrue(ink > 100)
        }
    }

    @Test fun samePixelsThroughLiveAndStillShaders() {
        val w = 640
        val h = 480
        val colors = IntArray(w * h) { Color.rgb(it % w * 255 / w, it / w * 255 / h, 96) }
        val src = Bitmap.createBitmap(colors, w, h, Bitmap.Config.ARGB_8888)
        comparePreview(src, full, 1.43f)
        comparePreview(src, full.copy(adaptive = true), 1.43f)
        comparePreview(src, full.copy(adaptive = true), 1.43f, legacy = true)
        comparePreview(src, full.copy(flashLit = true), 2.25f)
        comparePreview(src, full, 1f, rotation = 180)
        comparePreview(src, full, 1f, rotation = 90, mirror = true)
        comparePreview(src, full, 1f, legacy = true, rotation = 270)
    }

    @Test fun lowLightProtectsBrightAreasAndBypassesDaylight() {
        val src = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        val crop = Rect(0, 0, src.width, src.height)
        Renderer(look, false).use { gl ->
            fun center(settings: Settings): Int {
                val output = gl.photo(src, crop, 0, false, settings, "")
                return output.getPixel(320, 240).also { output.recycle() }
            }
            fun sample(input: Int, settings: Settings): Int {
                src.eraseColor(Color.rgb(input, input, input))
                return center(settings)
            }
            val base = full.copy(nightAssist = false)
            assertEquals(sample(160, base), sample(160, full))
            assertTrue(Color.green(sample(48, full)) > Color.green(sample(48, base)) + 10)
            assertEquals(sample(0, base), sample(0, full))
            val party = full.copy(preset = 4)
            val lit = party.copy(flashLit = true)
            assertTrue(Color.red(sample(218, lit)) < Color.red(sample(218, party)))
            assertTrue(Color.red(sample(250, lit)) > Color.red(sample(218, lit)))
            assertEquals(sample(220, off), sample(220, off.copy(flashLit = true)))
            src.eraseColor(Color.rgb(10, 12, 240))
            assertEquals(center(base), center(full))
        }
        src.eraseColor(Color.rgb(42, 39, 60))
        comparePreview(src, full.copy(preset = 6), 1.25f)
    }

    @Test fun liveGlowMatchesStillWhenPortraitSupplied() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("contact") == "true")
        val source = File(context.getExternalFilesDir(null), "input4.jpg")
        val options = BitmapFactory.Options().apply { inSampleSize = 4 }
        val image = checkNotNull(BitmapFactory.decodeFile(source.path, options))
        comparePreview(image, full.copy(preset = 5, glow = 1f), 1f)
        comparePreview(image, full.copy(preset = 5, glow = 1f, adaptive = true), 1f)
        comparePreview(image, full.copy(preset = 5, glow = 1f, adaptive = true), 1f, legacy = true)
    }

    private fun comparePreview(src: Bitmap, settings: Settings, zoom: Float, legacy: Boolean = false,
                               rotation: Int = 0, mirror: Boolean = false) {
        val w = src.width
        val h = src.height
        val label = settings.label(example)
        val glowing = settings.glow > 0f
        val reference = ByteBuffer.allocate(src.byteCount)
        val still = Renderer(look, live = false).use {
            val crop = Rect(0, 0, w, h)
            if (glowing) {
                val plain = it.photo(src, crop, 0, false, settings.copy(glow = 0f), label, zoom)
                plain.copyPixelsToBuffer(reference)
                plain.recycle()
            }
            it.photo(src, crop, rotation, mirror, settings, label, zoom)
        }
        val bytes = ByteBuffer.allocate(still.byteCount)
        still.copyPixelsToBuffer(bytes)
        Renderer(look, true, legacy, rotation, mirror).use { gl ->
            val input = gl.input()
            val texture = SurfaceTexture(input)
            texture.setDefaultBufferSize(w, h)
            val surface = Surface(texture)
            val handler = Handler(Looper.getMainLooper())
            val ready = CountDownLatch(1)
            val drawn = Semaphore(0)
            val output = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
            val window = gl.window(output.surface)
            try {
                texture.setOnFrameAvailableListener({ ready.countDown() }, handler)
                output.setOnImageAvailableListener({ drawn.release() }, handler)
                val canvas = surface.lockCanvas(null)
                canvas.drawBitmap(src, null, Rect(0, 0, w, h), null)
                surface.unlockCanvasAndPost(canvas)
                assertTrue(ready.await(3, TimeUnit.SECONDS))
                texture.updateTexImage()
                val transform = FloatArray(16)
                texture.getTransformMatrix(transform)
                fun frame() {
                    gl.preview(window, Size(w, h), input, transform, settings, label, zoom)
                    assertTrue(drawn.tryAcquire(3, TimeUnit.SECONDS))
                }
                if (glowing) {
                    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                    while (gl.faceCount == 0 && System.nanoTime() < deadline) {
                        frame()
                        output.acquireLatestImage().close()
                        Thread.sleep(20)
                    }
                    assertEquals(1, gl.faceCount)
                }
                frame()
                output.acquireLatestImage().use { image ->
                    val plane = image.planes.single()
                    val live = plane.buffer
                    var total = 0L
                    var count = 0
                    for (y in 0 until h) for (x in 0 until w) for (c in 0..2) {
                        val a = live[y * plane.rowStride + x * plane.pixelStride + c].toInt() and 255
                        val rx = when (rotation) { 90 -> h - 1 - y; 180 -> w - 1 - x; 270 -> y; else -> x }
                        val ry = when (rotation) { 90 -> x; 180 -> h - 1 - y; 270 -> w - 1 - x; else -> y }
                        val offset = ry * still.rowBytes + (if (mirror) still.width - 1 - rx else rx) * 4 + c
                        val b = bytes[offset].toInt() and 255
                        if (glowing && b - (reference[offset].toInt() and 255) < 5) continue
                        total += abs(a - b)
                        count++
                    }
                    assertTrue(count > 1000)
                    val error = total.toDouble() / count
                    Log.i("ClassyCamTest", "Glow $glowing, adaptive ${settings.adaptive}, legacy $legacy, rotation $rotation, mirror $mirror, mean live vs still error $error over $count channels")
                    assertTrue("Mean channel error $error", error < 1.0)
                }
            } finally {
                gl.detach(window)
                output.close()
                surface.release()
                texture.release()
            }
        }
    }

    @Test fun renderContactInputsWhenSupplied() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("contact") == "true")
        val dir = checkNotNull(context.getExternalFilesDir(null))
        val output = File(dir, "comparisons").apply { mkdirs() }
        fun Bitmap.write(name: String, folder: File = output) {
            File(folder, "$name.jpg").outputStream().use {
                assertTrue(compress(Bitmap.CompressFormat.JPEG, 90, it))
            }
        }
        Renderer(look, live = false).use { gl ->
            val night = File(dir, "night").apply { mkdirs() }
            val credits = JSONArray(context.assets.open("trial/credits.json").bufferedReader().use { it.readText() })
            for (id in listOf(5, 17, 26, 27, 28, 30)) {
                val entry = credits.getJSONObject(id - 1)
                val lit = (entry.getJSONObject("exif").getInt("Flash") and 1) != 0
                val preset = when { lit -> 4; id == 27 || id == 17 -> 6; else -> 2 }
                val src = context.assets.open("trial/${entry.getString("sample")}").use {
                    checkNotNull(BitmapFactory.decodeStream(it))
                }
                val crop = Rect(0, 0, src.width, src.height)
                for (assist in listOf(false, true)) {
                    val settings = Settings(preset = preset, nightAssist = assist, flashLit = lit)
                    gl.photo(src, crop, 0, false, settings, "").apply {
                        Log.i("ClassyCamTest", "Night $id, assist $assist, flash $lit, faces ${gl.faceCount}")
                        write("$id-$assist", night)
                        recycle()
                    }
                }
                src.recycle()
            }
            for (id in 1..7) {
                val options = BitmapFactory.Options().apply { inSampleSize = if (id == 1 || id == 6) 1 else 2 }
                val src = checkNotNull(BitmapFactory.decodeFile(File(dir, "input$id.jpg").path, options))
                val crop = Rect(0, 0, src.width, src.height)
                if (id in 1..4) {
                    gl.photo(src, crop, 0, false, off, "").apply { write("$id-original"); recycle() }
                    for ((index, look) in look.presets.withIndex()) {
                        val settings = Settings(preset = index)
                        val zoom = if (id <= 3) look.mm / 23f else 1f
                        val image = gl.photo(src, crop, 0, false, settings, settings.label(example), zoom)
                        if (id == 1 && look.megapixels == 5) {
                            assertEquals(minOf(5_038_848, this@RendererTest.look.pixelLimit).toDouble(),
                                image.width.toDouble() * image.height, 4000.0)
                        }
                        image.write("$id-${look.name}")
                        image.recycle()
                    }
                }
                val test = Settings(preset = if (id < 4) 2 else 5, stamp = false, noise = false)
                for (adaptive in listOf(false, true)) {
                    gl.photo(src, crop, 0, false, test.copy(adaptive = adaptive), "").apply {
                        write(if (adaptive) "$id-adaptive" else "$id-static")
                        recycle()
                    }
                }
                val base = full.copy(preset = 5)
                val before = gl.photo(src, crop, 0, false, base, "")
                before.write("$id-off")
                for (amount in listOf(0.4f, 1f)) {
                    val after = gl.photo(src, crop, 0, false, base.copy(glow = amount), "")
                    Log.i("ClassyCamTest", "Photo $id, glow $amount, faces ${gl.faceCount}, changed ${!after.sameAs(before)}")
                    assertTrue(gl.faceCount >= 0)
                    if (id == 1) assertEquals(0, gl.faceCount)
                    if (id == 4) assertEquals(1, gl.faceCount)
                    if (id == 5) assertTrue(gl.faceCount >= 2)
                    assertEquals(gl.faceCount == 0, after.sameAs(before))
                    after.write("$id-${(amount * 100).toInt()}")
                    after.recycle()
                }
                before.recycle()
                src.recycle()
            }
        }
    }
}

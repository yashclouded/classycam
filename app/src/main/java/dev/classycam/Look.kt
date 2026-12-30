package dev.classycam

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import org.json.JSONObject
import java.nio.ByteBuffer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

const val LUT_SIZE = 33

internal fun stampMargin(shortSide: Int) = 0.024f * shortSide

class Preset(preset: JSONObject) {
    private fun JSONObject.number(key: String) = getDouble(key).toFloat()
    val name: String = preset.getString("name")
    val description = preset.getString("description")
    val body = android.graphics.Color.parseColor(preset.getString("body"))
    val mm = preset.getInt("mm")
    val megapixels = preset.getInt("megapixels")
    val flash = preset.getBoolean("flash")
    val vignette = preset.number("vignette")
    val halation = preset.number("halation")
    val bloom = preset.number("bloom")
    val fringe = preset.number("fringe")
    val grain = preset.number("grain")
    val chroma = preset.number("chroma")
    val sharpness = preset.number("sharpness")
    val leak = preset.number("leak")
    val glowEV = preset.number("glowEV")

    // The input and output are encoded SDR values. Red is the fastest 3D texture axis.
    val table: ByteBuffer by lazy {
        fun values(key: String, size: Int): FloatArray {
            val array = preset.getJSONArray(key)
            require(array.length() == size) { "$name requires $size values for $key" }
            return FloatArray(size) { array.getDouble(it).toFloat() }
        }
        val curves = listOf("red", "green", "blue").map { values(it, 9) }
        val leaf = values("foliage", 3)
        val sky = values("sky", 3)
        val saturation = preset.number("saturation")
        val protection = preset.number("redProtection")
        val warmProtection = preset.number("warmProtection")
        val tone = FloatArray(3)
        val bytes = ByteBuffer.allocateDirect(LUT_SIZE * LUT_SIZE * LUT_SIZE * 3)
        fun put(v: Float) {
            bytes.put((v.coerceIn(0f, 1f) * 255).roundToInt().toByte())
        }
        val last = LUT_SIZE - 1
        for (z in 0..last) for (y in 0..last) for (x in 0..last) {
            val r = x.toFloat() / last
            val g = y.toFloat() / last
            val b = z.toFloat() / last
            val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
            // The three neutral curves control shadow color separately from the highlights.
            val position = luma * 8
            val i = position.toInt().coerceAtMost(7)
            val green = (g - maxOf(r, b)).coerceAtLeast(0f)
            val blue = (b - r).coerceAtLeast(0f)
            val red = (r - maxOf(g, b)).coerceAtLeast(0f)
            for (channel in 0..2) {
                val curve = curves[channel]
                tone[channel] = (curve[i] + (curve[i + 1] - curve[i]) * (position - i)) / 255
            }
            // Ease the cast on muted warm colors. Keep the exposure curve and saturated reds.
            val warmth = (minOf(r - g, g - b) * 19f).coerceIn(0f, 1f)
            val protect = warmth * ((0.52f - (r - b)) * 4f).coerceIn(0f, 1f) * warmProtection
            val gray = 0.2126f * tone[0] + 0.7152f * tone[1] + 0.0722f * tone[2]
            for (channel in 0..2) {
                val color = when (channel) { 0 -> r; 1 -> g; else -> b }
                val correction = if (channel == 0) protection * red else 0f
                val styled = tone[channel] + (color - luma) * saturation + green * leaf[channel] + blue * sky[channel] - correction
                put(styled + (gray + color - luma - styled) * protect)
            }
        }
        bytes.rewind()
        bytes
    }
}

class Look(context: Context) {
    val app = context.applicationContext
    val lowMemory = app.getSystemService(ActivityManager::class.java).let {
        it.isLowRamDevice || it.memoryClass <= 128
    }
    val pixelLimit = if (lowMemory) 2048 * 1536 else 3264 * 2448
    private fun asset(file: String) = app.assets.open(file).bufferedReader().use { it.readText() }
    val presets = listOf("five", "six", "amber", "silver", "party", "glow", "midnight", "throwback")
        .map { Preset(JSONObject(asset("$it.json"))) }
    val fragment = asset("grade.frag")
    val finish = asset("finish.frag")
    private val digits = Typeface.createFromAsset(app.assets, "DSEG7Classic-Bold.ttf")

    fun stamp(label: String, shortSide: Int): Bitmap {
        val size = shortSide * 0.034f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = digits
            textSize = size
            color = 0xffff822d.toInt()
            setShadowLayer(size * 0.17f, 0f, 0f, 0xffff3800.toInt())
        }
        val before = label.substringBefore('’')
        val after = label.substringAfter('’')
        val prefix = paint.measureText(before)
        val width = ceil(prefix + paint.measureText(after) + size * 1.25f).toInt()
        return Bitmap.createBitmap(width, ceil(size * 1.9f).toInt(), Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            val baseline = 1.44f * size
            canvas.drawText(before, size * 0.42f, baseline, paint)
            canvas.drawText(after, prefix + size * 0.83f, baseline, paint)
            // DSEG7 has no apostrophe glyph.
            paint.strokeWidth = size * 0.11f
            canvas.drawLine(prefix + size * 0.61f, size * 0.43f, prefix + size * 0.55f, size * 0.68f, paint)
        }
    }
}

enum class DateOrder(val pattern: String, val title: String) {
    YMD("’yy MM dd", "Y M D"), DMY("dd MM ’yy", "D M Y"), MDY("MM dd ’yy", "M D Y")
}

data class Settings(
    val preset: Int = 2,
    val levels: Map<Int, Float> = emptyMap(),
    val glow: Float = 0.4f,
    val noise: Boolean = true,
    val matchLens: Boolean = true,
    val manualZoom: Float? = null,
    val nightAssist: Boolean = true,
    val flashLit: Boolean = false,
    val adaptive: Boolean = false,
    val stamp: Boolean = true,
    val order: DateOrder = DateOrder.YMD,
    val showTime: Boolean = false,
    val date: LocalDate? = null
) : java.io.Serializable {
    val intensity get() = levels[preset] ?: 1f
    fun withIntensity(value: Float) = copy(levels = levels + (preset to value))

    fun label(now: LocalDateTime = LocalDateTime.now()): String {
        if (!stamp) return ""
        val pattern = order.pattern + if (showTime) "  HH:mm" else ""
        return now.with(date ?: now.toLocalDate()).format(DateTimeFormatter.ofPattern(pattern, Locale.US))
    }
}

package dev.classycam

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import kotlin.math.sqrt

// Hand-tuned experiment. Estimate the cast only from unsaturated, well-exposed pixels.
internal class SceneMeter(private val live: Boolean) {
    private var lastSample = -1L
    private val current = FloatArray(4)
    private val pixels = IntArray(64 * 64)
    var darkness = 0f
        private set
    private var adaptive = false

    fun read(enabled: Boolean, nightAssist: Boolean = false, frame: () -> Bitmap): FloatArray {
        if (adaptive != enabled || !nightAssist) darkness = 0f
        if (adaptive != enabled) lastSample = -1
        adaptive = enabled
        if (!enabled && !nightAssist) {
            lastSample = -1
            current.fill(0f)
            return current
        }
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - lastSample
        if (live && lastSample >= 0 && elapsed < 160) return current
        val bitmap = frame()
        val count = bitmap.width * bitmap.height
        try {
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        } finally {
            bitmap.recycle()
        }
        var sum = 0f
        var squares = 0f
        var warm = 0f
        var green = 0f
        var weight = 0f
        var highlights = 0
        var shadows = 0
        for (i in 0 until count) {
            val pixel = pixels[i]
            val r = Color.red(pixel) / 255f
            val g = Color.green(pixel) / 255f
            val b = Color.blue(pixel) / 255f
            val y = .2126f * r + .7152f * g + .0722f * b
            sum += y
            squares += y * y
            if (y > .86f) highlights++
            if (y < .24f) shadows++
            val spread = maxOf(r, g, b) - minOf(r, g, b)
            if (y in .22f.. .88f && spread < .24f) {
                val w = 1f - spread / .24f
                warm += (r - b) * w
                green += (g - (r + b) * .5f) * w
                weight += w
            }
        }
        val mean = sum / count
        val mix = if (live && lastSample >= 0 && elapsed < 650) .32f else 1f
        // A few streetlights should not cancel a mostly dark frame.
        if (nightAssist) {
            val darkArea = (shadows.toFloat() / count - .24f) / .36f
            val lowLight = (.46f - mean) / .24f
            darkness += (minOf(lowLight, darkArea).coerceIn(0f, 1f) - darkness) * mix
        }
        lastSample = now
        if (!enabled) {
            current.fill(0f)
            return current
        }
        val contrast = sqrt((squares / count - mean * mean).coerceAtLeast(0f))
        val neutrals = weight.coerceAtLeast(count * .10f)
        val bright = (highlights * 4f / count).coerceAtMost(1f)
        val next = floatArrayOf(
            ((.47f - mean) * .32f + .035f * bright).coerceIn(-.065f, .10f),
            (.015f - .42f * warm / neutrals).coerceIn(-.045f, .055f),
            (-.65f * green / neutrals).coerceIn(-.04f, .04f),
            ((.205f - contrast) * 1.7f - .13f * bright).coerceIn(-.25f, .25f)
        )
        for (i in current.indices) current[i] += (next[i] - current[i]) * mix
        return current
    }
}

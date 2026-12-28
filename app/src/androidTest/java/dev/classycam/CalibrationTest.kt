package dev.classycam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class CalibrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun renderHeldOutSceneWhenSupplied() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("benchmark") == "true")
        val dir = checkNotNull(context.getExternalFilesDir(null))
        val output = File(dir, "benchmark").apply { mkdirs() }
        val source = checkNotNull(BitmapFactory.decodeFile(File(dir, "input3.jpg").path,
            BitmapFactory.Options().apply { inSampleSize = 4 }))
        val crop = Rect(0, 0, source.width, source.height)
        val look = Look(context)
        for (index in 0..3) {
            val preset = look.presets[index]
            val name = preset.name.lowercase()
            for (variant in listOf("static", "adaptive", "histogram")) {
                if (variant == "histogram") {
                    val lut = File(dir, "$name.rgb").readBytes()
                    assertEquals(preset.table.capacity(), lut.size)
                    preset.table.duplicate().put(lut)
                }
                val settings = Settings(preset = index, glow = 0f, stamp = false,
                    noise = false, adaptive = variant == "adaptive", nightAssist = false)
                val image = Renderer(look, false).use { it.photo(source, crop, 0, false, settings, "") }
                File(output, "$name-$variant.png").outputStream().use {
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                image.recycle()
            }
        }
        source.recycle()
    }

    @Test fun meterUsesNeutralsAndHonorsBypass() {
        val meter = SceneMeter(live = false)
        fun meterColor(color: Int) = meter.read(true) {
            Bitmap.createBitmap(32, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        }.copyOf()
        assertTrue(meterColor(Color.DKGRAY)[0] > 0)
        assertTrue(meterColor(Color.WHITE)[0] < 0)
        assertTrue(meterColor(Color.rgb(144, 140, 108))[1] < 0)
        assertTrue(meterColor(Color.rgb(128, 150, 128))[2] < 0)
        assertEquals(meterColor(Color.GRAY)[1], meterColor(Color.YELLOW)[1], 0.00001f)
        assertArrayEquals(FloatArray(4), meter.read(false) { error("Unexpected readback") }, 0f)
    }

    @Test fun balancedOrderResumesAndCountsEachVoteOnce() {
        val name = "instrumentation"
        val testPrefs = context.getSharedPreferences("color-v1-$name", Context.MODE_PRIVATE)
        testPrefs.edit().clear().commit()
        try {
            var trial = Trial(context, name)
            val first = trial.adaptiveFirst
            trial.vote(0, '=', 1f, 1f)
            trial.vote(0, 'A', 1f, 1f)
            trial = Trial(context, name)
            assertEquals(1, trial.index)
            trial.undo()
            assertEquals(first, trial.adaptiveFirst)
            var leftCount = 0
            repeat(TRIAL_SIZE) { i ->
                val left = trial.adaptiveFirst
                if (left) leftCount++
                val preferred = if (i < 20) left else !left
                trial.vote(i, if (i == 29) '=' else if (preferred) 'A' else 'B',
                    if (left) 8f else 5f, if (left) 5f else 8f)
            }
            val saved = Trial(context, name)
            assertTrue(saved.complete)
            assertEquals(15, leftCount)
            assertEquals(20, saved.adaptiveWins)
            assertEquals(9, saved.originalWins)
            assertEquals(1, saved.ties)
            assertEquals("8.0 ms", saved.median("adaptive"))
            assertEquals("5.0 ms", saved.median("original"))
        } finally { testPrefs.edit().clear().commit() }
    }

    @Test fun eachSampleHasCreditAndRendersTwoDistinctGrades() {
        val look = Look(context)
        val credits = context.assets.open("trial/credits.json").bufferedReader().use { JSONArray(it.readText()) }
        assertEquals(TRIAL_SIZE, credits.length())
        val seen = mutableSetOf<String>()
        repeat(TRIAL_SIZE) { i ->
            val source = credits.getJSONObject(i)
            assertTrue(seen.add(source.getString("file")))
            for (key in listOf("page", "author", "license", "terms")) assertTrue(source.getString(key).isNotBlank())
            assertTrue(source.getJSONObject("exif").getString("Model").isNotBlank())
            val (a, b) = trialPair(look, Settings().preset, i, i % 2 == 0)
            assertEquals(a.bitmap.width, b.bitmap.width)
            assertEquals(a.bitmap.height, b.bitmap.height)
            assertFalse("Identical pair $i", a.bitmap.sameAs(b.bitmap))
            a.bitmap.recycle()
            b.bitmap.recycle()
        }
    }
}

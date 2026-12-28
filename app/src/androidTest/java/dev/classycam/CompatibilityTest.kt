package dev.classycam

import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDateTime

class CompatibilityTest {
    @Test fun manualZoomOverridesThePresetAndRespectsTheLensLimits() {
        val base = Settings()
        assertEquals(35f / 23, framingRatio(base, 23f, 35, .5f), .001f)
        assertEquals(1f, framingRatio(base.copy(matchLens = false), 23f, 35, .5f), 0f)
        assertEquals(2.25f, framingRatio(base.copy(manualZoom = 2.25f), 0f, 35, 1f), 0f)
        assertEquals(.5f, framingRatio(base.copy(manualZoom = .25f), 23f, 35, .5f), 0f)
        assertEquals(MAX_ZOOM, framingRatio(base.copy(manualZoom = 12f), 23f, 35, 1f), 0f)
    }

    @Test fun previewFitsTheViewfinderAndMemoryBudget() {
        val compact = previewResolution(640, small = false)
        assertEquals(Size(640, 480), compact.resolutionStrategy?.boundSize)
        val options = listOf(Size(1024, 768), Size(640, 480), Size(320, 240))
        assertEquals(options.drop(1), compact.resolutionFilter?.filter(options, 90))
        assertEquals(Size(960, 720), previewResolution(1024, small = true).resolutionStrategy?.boundSize)
        assertEquals(Size(1440, 1080), previewResolution(1335, small = false).resolutionStrategy?.boundSize)
    }

    @Test fun resolutionLimitsRetainDriverOrderAndSmallestFallback() {
        val options = listOf(Size(8000, 6000), Size(1280, 960), Size(640, 480), Size(1920, 1080))
        assertEquals(options.drop(1), boundedSizes(options, 1920 * 1080))
        assertEquals(listOf(options[2]), boundedSizes(options, 960 * 720))
        assertEquals(listOf(options[2]), boundedSizes(options, 320 * 240))
        assertTrue(boundedSizes(emptyList(), 1).isEmpty())
    }

    @Test fun failedWriteRemovesThePendingPhoto() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        var inserted: Uri? = null
        val full = IOException("No space left on device")
        val failure = runCatching {
            publish(context, LocalDateTime.now(), "_test") { uri ->
                inserted = uri
                checkNotNull(resolver.openOutputStream(uri)).use { it.write(0xff) }
                throw full
            }
        }
        val item = checkNotNull(inserted)
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val remains = resolver.query(collection, arrayOf("_id"), "_id = ?",
            arrayOf(checkNotNull(item.lastPathSegment)), null).use { checkNotNull(it).moveToFirst() }
        if (remains) resolver.delete(item, null, null)
        assertSame(full, failure.exceptionOrNull())
        assertFalse(remains)
    }
}

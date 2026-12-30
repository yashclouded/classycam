package dev.classycam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class MotionCaptureTest {
    private fun sample(timeMs: Int, key: Boolean = timeMs % 1000 == 0, size: Int = 100) =
        MotionSample(timeMs * 1000L, key, ByteArray(size))

    @Test fun clipContainsBothSidesOfShutterAndStartsAtSyncFrame() {
        val ring = MotionRing()
        for (ms in 0..5000 step 50) ring.append(sample(ms))
        val samples = ring.window(2750000L)!!
        assertTrue(samples.first().key)
        assertEquals(1000000L, samples.first().ptsUs)
        assertTrue(samples.first().ptsUs <= 1250000L)
        assertTrue(samples.last().ptsUs >= 4250000L - 150000L)
        assertTrue(samples.zipWithNext().all { (a, b) -> a.ptsUs < b.ptsUs })
    }

    @Test fun noLivePhotoUntilPrerollAndPostrollAreAvailable() {
        val ring = MotionRing()
        for (ms in 0..2000 step 50) ring.append(sample(ms))
        assertNull(ring.window(1000000L))
        assertNull(ring.window(1750000L))
        for (ms in 2050..3500 step 50) ring.append(sample(ms))
        assertNotNull(ring.window(1750000L))
        ring.clear()
        assertNull(ring.window(1750000L))
    }

    @Test fun ringMemoryIsBoundedEvenWithLargeFrames() {
        val ring = MotionRing(maxBytes = 1000)
        for (ms in 0..9000 step 50) ring.append(sample(ms, size = 100))
        assertTrue(ring.bytes <= 1000)
        assertNull(ring.window(7000000L))
    }

    @Test fun motionPhotoKeepsDecodableJpegAndExactAppendedVideoLength() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val jpeg = File.createTempFile("motion-test-", ".jpg", context.cacheDir)
        val video = File.createTempFile("motion-test-", ".mp4", context.cacheDir)
        val still = Bitmap.createBitmap(16, 8, Bitmap.Config.ARGB_8888)
        try {
            jpeg.outputStream().use { assertTrue(still.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            val videoBytes = byteArrayOf(0, 0, 0, 16, 102, 116, 121, 112, 105, 115, 111, 109, 0, 0, 0, 0)
            video.writeBytes(videoBytes)
            val output = ByteArrayOutputStream()
            MotionPhoto.write(jpeg, video, 1500000L, output)
            val bytes = output.toByteArray()
            assertEquals(video.length(), MotionPhoto.videoLength(ByteArrayInputStream(bytes))!!)
            assertArrayEquals(videoBytes, bytes.copyOfRange(bytes.size - videoBytes.size, bytes.size))
            assertTrue(String(bytes, Charsets.ISO_8859_1).contains("MotionPhotoPresentationTimestampUs=\"1500000\""))
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)!!
            assertEquals(16, decoded.width)
            assertEquals(8, decoded.height)
            decoded.recycle()
            assertNull(MotionPhoto.videoLength(jpeg.inputStream().use { ByteArrayInputStream(it.readBytes()) }))
        } finally {
            still.recycle()
            jpeg.delete()
            video.delete()
        }
    }
}


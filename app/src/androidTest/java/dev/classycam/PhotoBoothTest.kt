package dev.classycam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class PhotoBoothTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val look = Look(context)

    private fun assertStamp(bitmap: Bitmap, right: Int, bottom: Int, short: Int) {
        val margin = stampMargin(short).toInt()
        val edge = right - margin
        val baseline = bottom - margin
        val width = short / 12
        val height = short / 14
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, edge - width, baseline - height, width, height)
        assertTrue("Missing last digits", pixels.any { Color.red(it) > 100 })
    }

    @Test fun everyLayoutSavesItsFramesInOrder() {
        val resolver = context.contentResolver
        val frame = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        try {
            for (layout in BoothLayout.entries) {
                val uri = PhotoBooth(look, layout).use { booth ->
                    layout.cells.indices.forEach { index ->
                        val gray = 20 + 25 * index
                        frame.eraseColor(Color.rgb(gray, gray, gray))
                        booth.add(frame, if (index == 0) "’26 12 30" else "")
                        if (index == 0) assertStamp(frame, frame.width, frame.height, frame.height)
                    }
                    booth.save()
                }
                try {
                    val print = checkNotNull(resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) })
                    try {
                        assertEquals(layout.width, print.width)
                        assertEquals(layout.height, print.height)
                        val first = layout.cells.first()
                        assertStamp(print, first.x + first.width - 4, first.y + first.height - 6,
                            minOf(first.width - 8, first.height - 12))
                        var previous = 0
                        for (cell in layout.cells) {
                            val pixel = print.getPixel(cell.x + cell.width / 2, cell.y + cell.height / 2)
                            assertTrue(layout.title, Color.green(pixel) > previous)
                            assertTrue(layout.title, Color.red(pixel) > Color.blue(pixel))
                            previous = Color.green(pixel)
                        }
                    } finally {
                        print.recycle()
                    }
                } finally {
                    resolver.delete(uri, null, null)
                }
            }
        } finally {
            frame.recycle()
        }
    }
}

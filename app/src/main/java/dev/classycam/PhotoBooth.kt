package dev.classycam

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.core.graphics.createBitmap
import java.io.Closeable
import java.time.LocalDateTime

internal class PhotoBooth(private val look: Look, val layout: BoothLayout) : Closeable {
    // Allocate on the photo thread only after the first capture.
    private val print = lazy {
        createBitmap(layout.width, layout.height).apply {
            eraseColor(Color.rgb(35, 27, 23))
        }
    }
    private val ink = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            .26f, .71f, .10f, 0f, 8f,
            .23f, .63f, .09f, 0f, 4f,
            .19f, .52f, .08f, 0f, 1f,
            0f, 0f, 0f, 1f, 0f
        )))
    }
    private var count = 0

    fun add(photo: Bitmap, label: String) {
        val cell = layout.cells[count]
        val target = Rect(cell.x, cell.y, cell.x + cell.width, cell.y + cell.height).apply { inset(4, 6) }
        val w = minOf(photo.width, photo.height * target.width() / target.height())
        val h = minOf(photo.height, photo.width * target.height() / target.width())
        val x = (photo.width - w) / 2
        val y = (photo.height - h) / 2
        val canvas = Canvas(print.value)
        canvas.drawBitmap(photo, Rect(x, y, x + w, y + h), target, ink)

        // Apply the date after cropping so neither image contains clipped digits.
        if (label.isNotEmpty()) {
            fun stamp(destination: Canvas, bounds: Rect, paint: Paint?) {
                val short = minOf(bounds.width(), bounds.height())
                val digits = look.stamp(label, short)
                val margin = stampMargin(short)
                try {
                    destination.drawBitmap(digits, bounds.right - digits.width - margin,
                        bounds.bottom - digits.height - margin, paint)
                } finally {
                    digits.recycle()
                }
            }
            stamp(canvas, target, ink)
            stamp(Canvas(photo), Rect(0, 0, photo.width, photo.height), null)
        }
        count++
    }

    fun save(): Uri {
        check(count == layout.cells.size)
        return save(look.app, print.value, LocalDateTime.now())
    }

    override fun close() {
        if (print.isInitialized()) print.value.recycle()
    }
}

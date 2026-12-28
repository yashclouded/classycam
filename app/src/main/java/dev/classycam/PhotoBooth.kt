package dev.classycam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// CameraSession saves upright, filtered JPEGs. Decode one at a time at print size.
internal suspend fun saveBooth(context: Context, shots: List<Uri>, layout: BoothLayout): Uri = withContext(Dispatchers.IO) {
    require(shots.size == layout.cells.size)
    val print = Bitmap.createBitmap(layout.width, layout.height, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(print)
        canvas.drawColor(Color.rgb(35, 27, 23))
        val ink = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                .26f, .71f, .10f, 0f, 8f,
                .23f, .63f, .09f, 0f, 4f,
                .19f, .52f, .08f, 0f, 1f,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        shots.forEachIndexed { index, uri ->
            currentCoroutineContext().ensureActive()
            val cell = layout.cells[index]
            val target = Rect(cell.x, cell.y, cell.x + cell.width, cell.y + cell.height).apply {
                inset(4, 6)
            }
            fun open() = context.contentResolver.openInputStream(uri) ?: throw IOException("Missing booth frame")
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, options) }
            options.inJustDecodeBounds = false
            while (options.outWidth / options.inSampleSize >= 2 * target.width() &&
                options.outHeight / options.inSampleSize >= 2 * target.height()) options.inSampleSize *= 2
            val photo = open().use { BitmapFactory.decodeStream(it, null, options) }
                ?: throw IOException("Unreadable booth frame")
            try {
                val w = minOf(photo.width, photo.height * target.width() / target.height())
                val h = minOf(photo.height, photo.width * target.height() / target.width())
                val x = (photo.width - w) / 2
                val y = (photo.height - h) / 2
                canvas.drawBitmap(photo, Rect(x, y, x + w, y + h), target, ink)
            } finally {
                photo.recycle()
            }
        }
        currentCoroutineContext().ensureActive()
        save(context, print, LocalDateTime.now())
    } finally {
        print.recycle()
    }
}

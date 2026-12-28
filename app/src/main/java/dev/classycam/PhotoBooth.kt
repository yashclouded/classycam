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

internal const val BOOTH_COUNT = 4

// CameraSession saves upright, filtered JPEGs. Decode one at a time at print size.
internal suspend fun saveBooth(context: Context, shots: List<Uri>): Uri = withContext(Dispatchers.IO) {
    require(shots.size == BOOTH_COUNT)
    val print = Bitmap.createBitmap(1440, 2160, Bitmap.Config.ARGB_8888)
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
            fun open() = context.contentResolver.openInputStream(uri) ?: throw IOException("Missing booth frame")
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, options) }
            options.inJustDecodeBounds = false
            while (options.outWidth / options.inSampleSize >= 1440 &&
                options.outHeight / options.inSampleSize >= 2160) options.inSampleSize *= 2
            val photo = open().use { BitmapFactory.decodeStream(it, null, options) }
                ?: throw IOException("Unreadable booth frame")
            try {
                val w = minOf(photo.width, photo.height * 2 / 3)
                val h = minOf(photo.height, photo.width * 3 / 2)
                val x = (photo.width - w) / 2
                val y = (photo.height - h) / 2
                val left = index % 2 * 720
                val top = index / 2 * 1080
                canvas.drawBitmap(photo, Rect(x, y, x + w, y + h),
                    Rect(left + 4, top + 6, left + 716, top + 1074), ink)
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

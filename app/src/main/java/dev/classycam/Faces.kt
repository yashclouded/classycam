package dev.classycam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import java.io.Closeable
import java.util.concurrent.Executors
import kotlin.math.hypot

private const val MAX_FACES = 12

// Ordered contours from MediaPipe's FaceLandmarksConnections.
private val oval = intArrayOf(10,338,297,332,284,251,389,356,454,323,361,288,397,365,379,378,400,377,
    152,148,176,149,150,136,172,58,132,93,234,127,162,21,54,103,67,109)
private val features = arrayOf(
    intArrayOf(33,160,158,133,153,144), intArrayOf(362,385,387,263,373,380),
    intArrayOf(61,40,37,0,267,270,291,321,314,17,84,91),
    intArrayOf(70,63,105,66,107,55,52,46), intArrayOf(336,296,334,293,300,276,282,285)
)

private fun skin(canvas: Canvas, points: List<NormalizedLandmark>) {
    val width = canvas.width.toFloat()
    val height = canvas.height.toFloat()
    val span = hypot((points[454].x() - points[234].x()) * width,
        (points[454].y() - points[234].y()) * height).coerceAtLeast(8f)
    fun outline(indices: IntArray) = Path().apply {
        for ((i, index) in indices.withIndex()) {
            val x = points[index].x() * width
            val y = points[index].y() * height
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        maskFilter = BlurMaskFilter(span * 0.09f, BlurMaskFilter.Blur.INNER)
    }
    canvas.save()
    // Inset the contour toward the nose, away from the hairline and jaw.
    canvas.scale(0.94f, 0.88f, points[1].x() * width, points[1].y() * height)
    canvas.drawPath(outline(oval), paint)
    canvas.restore()
    paint.color = Color.BLACK
    paint.style = Paint.Style.FILL_AND_STROKE
    paint.strokeJoin = Paint.Join.ROUND
    paint.strokeWidth = span * 0.045f
    paint.maskFilter = BlurMaskFilter(span * 0.032f, BlurMaskFilter.Blur.SOLID)
    for (indices in features) canvas.drawPath(outline(indices), paint)
}

class Faces(context: Context, live: Boolean) : Closeable {
    private val worker = if (live) Executors.newSingleThreadExecutor() else null
    private val model = lazy {
        FaceLandmarker.createFromOptions(context, FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
            .setNumFaces(MAX_FACES)
            .build())
    }
    @Volatile private var pending = false
    @Volatile private var latest: Bitmap? = null
    @Volatile private var failed = false
    private var sampledAt = 0L
    @Volatile var count = 0
        private set

    // The short-range detector can miss people in a group until it sees a closer crop.
    private fun landmarks(input: Bitmap) = BitmapImageBuilder(input).build().use { full ->
        val faces = model.value.detect(full).faceLandmarks().toMutableList()
        val w = input.width
        val h = input.height
        val tw = w * 3 / 5
        val th = h * 3 / 5
        if (minOf(tw, th) < 64) return@use faces
        val right = w - tw
        val bottom = h - th
        for ((x, y) in listOf(right / 2 to bottom / 2, 0 to 0, right to 0, 0 to bottom, right to bottom)) {
            if (faces.size >= MAX_FACES) break
            val tile = Bitmap.createBitmap(input, x, y, tw, th)
            val group = BitmapImageBuilder(tile).build().use { model.value.detect(it).faceLandmarks() }
            for (face in group) {
                val nx = x + face[1].x() * tw
                val ny = y + face[1].y() * th
                if (faces.any {
                    val radius = hypot((it[454].x() - it[234].x()) * w, (it[454].y() - it[234].y()) * h) * 0.4f
                    hypot(nx - it[1].x() * w, ny - it[1].y() * h) < radius
                }) continue
                faces.add(face.map { NormalizedLandmark.create((x + it.x() * tw) / w, (y + it.y() * th) / h, it.z()) })
                if (faces.size >= MAX_FACES) break
            }
        }
        faces
    }

    private fun detect(input: Bitmap, previous: Bitmap?): Bitmap? {
        try {
            val width = input.width
            val height = input.height
            val faces = landmarks(input)
            count = faces.size
            if (faces.isEmpty()) return null
            val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(mask)
            canvas.drawColor(Color.BLACK)
            for (face in faces) skin(canvas, face)
            if (previous != null && previous.sameSize(mask)) {
                canvas.drawBitmap(previous, 0f, 0f, Paint().apply { alpha = 62 })
            }
            return mask
        } catch (e: Exception) {
            Log.e("ClassyCam", "Face detection unavailable", e)
        } catch (e: LinkageError) {
            Log.e("ClassyCam", "Face library unavailable", e)
        } finally {
            input.recycle()
        }
        failed = true
        count = -1
        return null
    }

    private fun Bitmap.sameSize(other: Bitmap) = width == other.width && height == other.height

    fun mask(readFrame: () -> Bitmap): Bitmap? {
        if (failed) return null
        if (worker == null) return detect(readFrame(), null)
        val now = SystemClock.elapsedRealtime()
        // Save GPU readbacks and six detection passes when the frame contains no faces.
        if (!pending && now - sampledAt >= if (latest == null) 200 else 100) {
            val input = readFrame()
            val previous = latest.takeIf { now - sampledAt < 350 }
            if (previous == null) latest = null
            sampledAt = now
            pending = true
            worker.execute {
                try { latest = detect(input, previous) } finally { pending = false }
            }
        }
        return latest.takeIf { now - sampledAt < 350 }
    }

    override fun close() {
        fun release() { if (model.isInitialized()) model.value.close() }
        if (worker == null) release() else {
            worker.execute { release() }
            worker.shutdown()
        }
    }
}

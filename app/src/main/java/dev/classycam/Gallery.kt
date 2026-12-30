package dev.classycam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDateTime
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private val previewThread = photos.asCoroutineDispatcher()

private class Original(val bitmap: Bitmap, val flash: Boolean, val rotation: Int = 0, val mirrored: Boolean = false) {
    fun render(renderer: Renderer, settings: Settings, label: String): Bitmap =
        renderer.photo(bitmap, Rect(0, 0, bitmap.width, bitmap.height), rotation, mirrored,
            settings.copy(flashLit = flash), label)
}

private fun decode(look: Look, uri: Uri, preview: Boolean): Original {
    val resolver = look.app.contentResolver
    val limit = if (preview) 1280 else 4096
    val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
    fun open() = resolver.openInputStream(uri) ?: throw IOException("Image unavailable")
    val exif = try { open().use { ExifInterface(it) } } catch (_: IOException) { null }
    val flash = ((exif?.getAttributeInt(ExifInterface.TAG_FLASH, 0) ?: 0) and 1) != 0
    if (Build.VERSION.SDK_INT >= 28) {
        val source = ImageDecoder.createSource(resolver, uri)
        return Original(ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = min(1.0, min(limit.toDouble() / maxOf(w, h), sqrt(look.pixelLimit.toDouble() / w / h)))
            decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(srgb)
        }, flash)
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, options) }
    require(options.outWidth > 0 && options.outHeight > 0)
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    options.inPreferredColorSpace = srgb
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > limit ||
        options.outWidth.toLong() * options.outHeight / options.inSampleSize / options.inSampleSize > look.pixelLimit) {
        options.inSampleSize *= 2
    }
    val bitmap = open().use { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("Cannot decode image")
    val angle = if (exif?.isFlipped == true) -exif.rotationDegrees else exif?.rotationDegrees ?: 0
    return Original(bitmap, flash, angle, exif?.isFlipped == true)
}

fun saveCopy(look: Look, uri: Uri, settings: Settings): Uri {
    val now = LocalDateTime.now()
    val source = decode(look, uri, preview = false)
    val output = try {
        Renderer(look, live = false).use { source.render(it, settings, settings.label(now)) }
    } finally {
        source.bitmap.recycle()
    }
    return try { save(look.app, output, now) } finally { output.recycle() }
}

@Composable
fun GalleryPreview(look: Look, uri: Uri, settings: Settings, label: String, ready: (Boolean) -> Unit) {
    val options by rememberUpdatedState(settings to label)
    var preview by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var error by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(uri) {
        try {
            withContext(previewThread) {
                val source = decode(look, uri, preview = true)
                try {
                    Renderer(look, live = false).use { gl ->
                        snapshotFlow { options }.conflate().collect { (current, stamp) ->
                            preview = source.render(gl, current, stamp)
                            ready(true)
                        }
                    }
                } finally { source.bitmap.recycle() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("ClassyCam", "Cannot preview photo", e)
            error = true
            ready(false)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            error -> Text("Couldn’t open this photo. Try another one.")
            preview == null -> CircularProgressIndicator()
            else -> Image(preview!!.asImageBitmap(), "Filtered photo", Modifier.fillMaxSize())
        }
    }
}

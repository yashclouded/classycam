package dev.classycam

import android.Manifest.permission.RECORD_AUDIO
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.camera.core.MirrorMode
import androidx.camera.video.*
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal class MovieCapture(private val context: Context, rotation: Int, small: Boolean) {
    private val quality = if (small) Quality.SD else Quality.HD
    private val recorder = Recorder.Builder()
        .setAudioMimeType(MediaFormat.MIMETYPE_AUDIO_AAC)
        .setQualitySelector(QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(quality)))
        .build()
    val capture = VideoCapture.Builder(recorder)
        .setTargetRotation(rotation)
        .setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
        .build()

    private var recording by mutableStateOf<Recording?>(null)
    val active get() = recording != null
    var stopping by mutableStateOf(false)
        private set
    var seconds by mutableLongStateOf(0L)
        private set

    private fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    fun start(mic: Boolean, onSaved: (Uri) -> Unit = {}) {
        if (active) return
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("'CC_'yyyyMMdd_HHmmss_SSS'.mp4'", Locale.US)))
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/ClassyCam")
        }
        val output = MediaStoreOutputOptions.Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(values).build()
        seconds = 0
        try {
            val pending = recorder.prepareRecording(context, output)
            if (mic) {
                if (context.checkSelfPermission(RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    message("Microphone access changed. Turn the mic off or allow access.")
                    return
                }
                pending.withAudioEnabled()
            }
            recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                seconds = event.recordingStats.recordedDurationNanos / 1_000_000_000L
                if (event is VideoRecordEvent.Finalize) {
                    recording = null
                    stopping = false
                    val uri = event.outputResults.outputUri
                    if (event.hasError()) Log.e("ClassyCam", "Video ended with error ${event.error}", event.cause)
                    val empty = uri == Uri.EMPTY || event.recordingStats.numBytesRecorded == 0L ||
                        event.error == VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA
                    if (empty && uri != Uri.EMPTY) runCatching { context.contentResolver.delete(uri, null, null) }
                    if (!empty) onSaved(uri)
                    message(when {
                        empty -> "No video saved. Check camera access and free space."
                        event.hasError() -> "Recording was interrupted. Check the clip in your gallery."
                        mic && !event.recordingStats.audioStats.hasAudio() -> "Video saved without sound"
                        Build.VERSION.SDK_INT >= 29 -> "Saved to Movies/ClassyCam"
                        else -> "Video saved"
                    })
                }
            }
        } catch (error: RuntimeException) {
            Log.e("ClassyCam", "Cannot start recording", error)
            message("Couldn’t start video. Check permissions and free space.")
        }
    }

    fun stop() {
        val current = recording ?: return
        if (stopping) return
        stopping = true
        current.stop()
    }
}

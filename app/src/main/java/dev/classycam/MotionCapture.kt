package dev.classycam

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGLSurface
import android.util.Size
import android.view.Surface
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MOTION_HALF_US = 1_500_000L
private const val MAX_MOTION_PREROLL_US = 2_700_000L
internal data class MotionSample(val ptsUs: Long, val key: Boolean, val data: ByteArray)

// Encoded access units only, never a disk recording before shutter. Keep enough
// time for a sync frame and a delayed ImageCapture callback, with a hard byte cap.
internal class MotionRing(private val maxBytes: Int = 6 * 1024 * 1024) {
    private val samples = ArrayDeque<MotionSample>()
    var bytes = 0
        private set
    val latestUs get() = samples.lastOrNull()?.ptsUs
    fun append(sample: MotionSample) {
        if (latestUs?.let { sample.ptsUs <= it } == true) return
        samples.addLast(sample)
        bytes += sample.data.size
        while (samples.isNotEmpty() && (bytes > maxBytes ||
                    sample.ptsUs - samples.first().ptsUs > 6_000_000L)) {
            bytes -= samples.removeFirst().data.size
        }
    }
    fun clear() {
        samples.clear()
        bytes = 0
    }
    fun hasPreroll(shutterUs: Long): Boolean =
        samples.any { it.key && it.ptsUs in (shutterUs - MAX_MOTION_PREROLL_US)..(shutterUs - MOTION_HALF_US) }
    fun window(shutterUs: Long): List<MotionSample>? {
        val end = shutterUs + MOTION_HALF_US
        if ((latestUs ?: Long.MIN_VALUE) < end) return null
        val start = samples.indexOfLast { it.key && it.ptsUs in (shutterUs - MAX_MOTION_PREROLL_US)..(shutterUs - MOTION_HALF_US) }
        if (start < 0) return null
        val result = samples.drop(start).takeWhile { it.ptsUs <= end }
        return result.takeIf { it.isNotEmpty() && it.last().ptsUs >= end - 150_000L }
    }
}

internal class MotionClip(private val format: MediaFormat,
                          private val samples: List<MotionSample>, shutterUs: Long) {
    private val startUs = samples.first().ptsUs
    val presentationUs = samples.minBy { abs(it.ptsUs - shutterUs) }.ptsUs - startUs

    fun writeTo(file: File) {
        val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val track = muxer.addTrack(format)
            muxer.start()
            for (sample in samples) {
                val info = MediaCodec.BufferInfo().apply {
                    set(0, sample.data.size, sample.ptsUs - startUs,
                        if (sample.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                }
                muxer.writeSampleData(track, ByteBuffer.wrap(sample.data), info)
            }
            muxer.stop()
        } finally {
            muxer.release()
        }
    }
}

data class MotionTarget(val window: EGLSurface, val size: Size, val timestamp: Long)

internal fun motionSize(source: Size): Size {
    val scale = minOf(1.0, 640.0 / maxOf(source.width, source.height))
    // AVC surface encoders on older Android devices commonly require aligned dimensions.
    fun dimension(value: Int) = ((value * scale / 16).roundToInt() * 16).coerceAtLeast(16)
    return Size(dimension(source.width), dimension(source.height))
}

// Lives only on the viewfinder GL thread. The EGL window receives the already
// filtered preview, so Motion uses no extra CameraX stream or microphone.
internal class MotionEncoder(val size: Size) : Closeable {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val ring = MotionRing()
    private var format: MediaFormat? = null
    private var lastFrame = Long.MIN_VALUE
    private val info = MediaCodec.BufferInfo()
    val input: Surface
    init {
        input = try {
            val config = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, size.width, size.height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 20)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec.configure(config, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.createInputSurface().also { surface ->
                try { codec.start() } catch (error: Exception) {
                    surface.release()
                    throw error
                }
            }
        } catch (error: Exception) {
            codec.release()
            throw error
        }
    }

    fun wantsFrame(timestamp: Long): Boolean {
        if (timestamp <= 0 || (lastFrame != Long.MIN_VALUE && timestamp - lastFrame < 45_000_000L)) return false
        lastFrame = timestamp
        return true
    }
    fun drain() {
        while (true) {
            when (val index = codec.dequeueOutputBuffer(info, 0L)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> return
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (format != null) ring.clear()
                    format = codec.outputFormat
                }
                else -> if (index >= 0) {
                    try {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            val buffer = checkNotNull(codec.getOutputBuffer(index))
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val bytes = ByteArray(info.size)
                            buffer.get(bytes)
                            ring.append(MotionSample(info.presentationTimeUs,
                                info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0, bytes))
                        }
                    } finally {
                        codec.releaseOutputBuffer(index, false)
                    }
                }
            }
        }
    }
    val latestUs get() = ring.latestUs
    val ready get() = format != null && latestUs?.let(ring::hasPreroll) == true
    fun finished(shutterNs: Long): Boolean = (latestUs ?: Long.MIN_VALUE) >= shutterNs / 1000 + MOTION_HALF_US
    fun clip(shutterNs: Long): MotionClip? {
        val track = format ?: return null
        val samples = ring.window(shutterNs / 1000) ?: return null
        return MotionClip(track, samples, shutterNs / 1000)
    }
    override fun close() {
        ring.clear()
        try { codec.stop() } finally {
            try { codec.release() } finally { input.release() }
        }
    }
}


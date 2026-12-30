package dev.classycam

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.StringReader
import java.time.LocalDateTime

/**
 * Motion Photo 1.0: unmodified JPEG image pixels, an APP1 XMP directory and
 * the complete H.264 MP4 appended at the end. No sidecar is lost when sharing.
 */
object MotionPhoto {
    private const val CAMERA = "http://ns.google.com/photos/1.0/camera/"
    private const val ITEM = "http://ns.google.com/photos/1.0/container/item/"
    private val xmpHeader = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII)

    // The input JPEG is freshly compressed by ClassyCam, without existing XMP.
    internal fun write(jpeg: File, video: File, presentationUs: Long, out: OutputStream) {
        require(video.length() > 0 && presentationUs >= 0)
        val xml = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description rdf:about="" xmlns:Camera="$CAMERA"
                  xmlns:Container="http://ns.google.com/photos/1.0/container/"
                  xmlns:Item="$ITEM" Camera:MotionPhoto="1" Camera:MotionPhotoVersion="1"
                  Camera:MotionPhotoPresentationTimestampUs="$presentationUs">
                  <Container:Directory><rdf:Seq>
                    <rdf:li rdf:parseType="Resource">
                      <Container:Item Item:Mime="image/jpeg" Item:Semantic="Primary" Item:Length="0" Item:Padding="0"/>
                    </rdf:li>
                    <rdf:li rdf:parseType="Resource">
                      <Container:Item Item:Mime="video/mp4" Item:Semantic="MotionPhoto" Item:Length="${video.length()}"/>
                    </rdf:li>
                  </rdf:Seq></Container:Directory>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val size = xmpHeader.size + xml.size + 2
        require(size <= 65535)
        val stream = DataOutputStream(out)
        jpeg.inputStream().buffered().use { image ->
            val data = DataInputStream(image)
            require(data.readUnsignedShort() == 0xffd8)
            stream.writeShort(0xffd8)
            var marker = data.readUnsignedShort()
            // Keep JFIF's APP0 at the start when Bitmap.compress includes it.
            if (marker == 0xffe0) {
                val length = data.readUnsignedShort()
                require(length >= 2)
                stream.writeShort(marker)
                stream.writeShort(length)
                stream.write(ByteArray(length - 2).also(data::readFully))
                marker = data.readUnsignedShort()
            }
            stream.writeShort(0xffe1)
            stream.writeShort(size)
            stream.write(xmpHeader)
            stream.write(xml)
            stream.writeShort(marker)
            data.copyTo(stream)
        }
        video.inputStream().buffered().use { it.copyTo(stream) }
        stream.flush()
    }

    private fun parseXmp(payload: ByteArray): Long? {
        if (payload.size <= xmpHeader.size || !payload.copyOfRange(0, xmpHeader.size).contentEquals(xmpHeader)) return null
        val xml = String(payload, xmpHeader.size, payload.size - xmpHeader.size, Charsets.UTF_8)
        if ("<!DOCTYPE" in xml) return null
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(StringReader(xml))
        }
        var enabled = false
        var length: Long? = null
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                if (parser.getAttributeValue(CAMERA, "MotionPhoto") == "1") enabled = true
                if (parser.getAttributeValue(ITEM, "Semantic") == "MotionPhoto" &&
                    parser.getAttributeValue(ITEM, "Mime") == "video/mp4") {
                    length = parser.getAttributeValue(ITEM, "Length")?.toLongOrNull()
                }
            }
            parser.next()
        }
        return length?.takeIf { enabled && it in 8..32L * 1024 * 1024 }
    }

    // Read only header segments, never scan JPEG entropy or trust filename alone.
    internal fun videoLength(input: InputStream): Long? = runCatching {
        val stream = DataInputStream(input)
        if (stream.readUnsignedShort() != 0xffd8) return@runCatching null
        var scanned = 2
        while (scanned < 1024 * 1024) {
            if (stream.readUnsignedByte() != 0xff) break
            var marker = stream.readUnsignedByte()
            while (marker == 0xff) marker = stream.readUnsignedByte()
            if (marker == 0xda || marker == 0xd9) break
            val length = stream.readUnsignedShort() - 2
            if (length < 0) break
            val payload = ByteArray(length).also(stream::readFully)
            scanned += length + 4
            if (marker == 0xe1) {
                val video = parseXmp(payload)
                if (video != null) return@runCatching video
            }
        }
        null
    }.getOrNull()

    private fun skipExactly(input: InputStream, count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) remaining -= skipped
            else if (input.read() >= 0) remaining-- else throw EOFException("Truncated motion photo")
        }
    }

    private data class Range(val offset: Long, val length: Long)
    private fun range(context: Context, uri: Uri): Range? {
        val resolver = context.contentResolver
        val video = resolver.openInputStream(uri)?.buffered()?.use(::videoLength) ?: return null
        val total = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: return null
        if (total <= video) return null
        return Range(total - video, video)
    }

    private fun readMp4Header(input: InputStream): ByteArray =
        ByteArray(8).also { bytes ->
            DataInputStream(input).readFully(bytes)
            require(bytes.copyOfRange(4, 8).contentEquals("ftyp".toByteArray(Charsets.US_ASCII))) {
                "Motion video is missing"
            }
        }

    fun isMotion(context: Context, uri: Uri): Boolean = runCatching {
        val video = range(context, uri) ?: return false
        val input = context.contentResolver.openInputStream(uri) ?: return false
        input.use {
            skipExactly(it, video.offset)
            readMp4Header(it)
        }
        true
    }.getOrDefault(false)

    /** For VideoView or sharing only the moving portion. Use on a background thread. */
    fun copyVideo(context: Context, uri: Uri, destination: File): Boolean = runCatching {
        val video = range(context, uri) ?: error("Not a Motion Photo")
        val input = checkNotNull(context.contentResolver.openInputStream(uri))
        input.use {
            skipExactly(it, video.offset)
            val header = readMp4Header(it)
            destination.outputStream().buffered().use { stream ->
                stream.write(header)
                val buffer = ByteArray(16 * 1024)
                var remaining = video.length - header.size
                while (remaining > 0) {
                    val count = it.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                    if (count <= 0) throw EOFException("Truncated motion video")
                    stream.write(buffer, 0, count)
                    remaining -= count
                }
            }
        }
        true
    }.getOrElse {
        destination.delete()
        false
    }

    /** Read the embedded MP4 directly, without creating a second shared file. */
    fun setDataSource(player: MediaPlayer, context: Context, uri: Uri): Boolean = runCatching {
        val video = range(context, uri) ?: return false
        val descriptor = context.contentResolver.openAssetFileDescriptor(uri, "r") ?: return false
        descriptor.use {
            player.setDataSource(it.fileDescriptor, it.startOffset + video.offset, video.length)
        }
        true
    }.getOrDefault(false)
}

internal fun saveMotionPhoto(context: Context, photo: Bitmap, now: LocalDateTime, clip: MotionClip): Uri {
    val jpeg = File.createTempFile("classycam-motion-", ".jpg", context.cacheDir)
    var video: File? = null
    try {
        jpeg.outputStream().buffered().use {
            check(photo.compress(Bitmap.CompressFormat.JPEG, 90, it)) { "JPEG write failed" }
        }
        val movie = File.createTempFile("classycam-motion-", ".mp4", context.cacheDir)
        video = movie
        clip.writeTo(movie)
        return publish(context, now, "_MP") { uri ->
            checkNotNull(context.contentResolver.openOutputStream(uri)).buffered().use {
                MotionPhoto.write(jpeg, movie, clip.presentationUs, it)
            }
        }
    } finally {
        jpeg.delete()
        video?.delete()
    }
}


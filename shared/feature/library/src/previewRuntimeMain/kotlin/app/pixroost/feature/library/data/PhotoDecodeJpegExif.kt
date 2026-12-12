package app.pixroost.feature.library.data

import kotlinx.io.Buffer
import kotlinx.io.Source
import kotlinx.io.readByteArray

/** Reads only the EXIF APP1 segment, before JPEG scan data. Segment lengths are unsigned 16-bit. */
internal object PhotoDecodeJpegExif {
    private const val SOI = 0xffd8
    private const val MARKER_PREFIX = 0xff
    private const val APP1 = 0xe1
    private const val SOS = 0xda
    private const val EOI = 0xd9
    private const val JPEG_WRAPPER_SHORTS = 4
    private val prefix = byteArrayOf(0x45, 0x78, 0x69, 0x66, 0, 0)
    val prefixLength: Int get() = prefix.size

    fun boundedJpeg(exif: ByteArray): ByteArray = Buffer().apply {
        writeShort(SOI.toShort())
        writeShort(((MARKER_PREFIX shl Byte.SIZE_BITS) or APP1).toShort())
        writeShort((exif.size + Short.SIZE_BYTES).toShort())
        write(exif)
        writeShort(((MARKER_PREFIX shl Byte.SIZE_BITS) or EOI).toShort())
    }.readByteArray(exif.size + Short.SIZE_BYTES * JPEG_WRAPPER_SHORTS)

    fun read(input: Source): ByteArray? {
        check(input.readShort().toUShort().toInt() == SOI) { "Invalid JPEG start marker" }
        var marker = readMarker(input)
        var exif: ByteArray? = null
        while (exif == null && marker != SOS && marker != EOI) {
            val length = input.readShort().toUShort().toInt() - Short.SIZE_BYTES
            check(length >= 0) { "Invalid JPEG segment length" }
            if (marker == APP1 && length >= prefix.size) {
                val identifier = input.readByteArray(prefix.size)
                val payloadLength = length - prefix.size
                if (identifier.contentEquals(prefix)) {
                    exif = identifier + input.readByteArray(payloadLength)
                } else {
                    input.skip(payloadLength.toLong())
                }
            } else {
                input.skip(length.toLong())
            }
            if (exif == null) marker = readMarker(input)
        }
        return exif
    }

    private fun readMarker(input: Source): Int {
        check(input.readByte().toUByte().toInt() == MARKER_PREFIX) { "Invalid JPEG segment marker" }
        var marker = input.readByte().toUByte().toInt()
        while (marker == MARKER_PREFIX) marker = input.readByte().toUByte().toInt()
        return marker
    }
}

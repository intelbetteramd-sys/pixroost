package app.pixroost.feature.library.data

import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal enum class PhotoDecodeExif {
    NORMAL,
    FLIP_HORIZONTAL,
    ROTATE_180,
    FLIP_VERTICAL,
    TRANSPOSE,
    ROTATE_90,
    TRANSVERSE,
    ROTATE_270,
    ;

    fun toArgb(image: BufferedImage): BufferedImage {
        if (this == NORMAL && image.type == BufferedImage.TYPE_INT_ARGB) return image
        val swapsAxes = this >= TRANSPOSE
        val width = if (swapsAxes) image.height else image.width
        val height = if (swapsAxes) image.width else image.height
        val oriented = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = oriented.createGraphics()
        try {
            graphics.drawImage(image, transform(image.width.toDouble(), image.height.toDouble()), null)
        } finally {
            graphics.dispose()
        }
        return oriented
    }

    private fun transform(width: Double, height: Double): AffineTransform = when (this) {
        NORMAL -> AffineTransform()
        FLIP_HORIZONTAL -> AffineTransform(-1.0, 0.0, 0.0, 1.0, width, 0.0)
        ROTATE_180 -> AffineTransform(-1.0, 0.0, 0.0, -1.0, width, height)
        FLIP_VERTICAL -> AffineTransform(1.0, 0.0, 0.0, -1.0, 0.0, height)
        TRANSPOSE -> AffineTransform(0.0, 1.0, 1.0, 0.0, 0.0, 0.0)
        ROTATE_90 -> AffineTransform(0.0, 1.0, -1.0, 0.0, height, 0.0)
        TRANSVERSE -> AffineTransform(0.0, -1.0, -1.0, 0.0, height, width)
        ROTATE_270 -> AffineTransform(0.0, -1.0, 1.0, 0.0, 0.0, width)
    }

    companion object {
        private const val TIFF_HEADER_BYTES = 8
        private const val LITTLE_ENDIAN = 0x4949
        private const val BIG_ENDIAN = 0x4d4d
        private const val TIFF_MAGIC = 42
        private const val ENTRY_BYTES = 12
        private const val ORIENTATION_TAG = 0x0112
        private const val TYPE_OFFSET = 2
        private const val COUNT_OFFSET = 4
        private const val VALUE_OFFSET = 8
        private const val UNSIGNED_SHORT_TYPE = 3

        fun read(exif: ByteArray?): PhotoDecodeExif {
            val start = PhotoDecodeJpegExif.prefixLength
            if (exif == null || exif.size < start + TIFF_HEADER_BYTES) return NORMAL
            val tiff = ByteBuffer.wrap(exif, start, exif.size - start).slice()
            return readTiffOrientation(tiff) ?: NORMAL
        }

        private fun readTiffOrientation(tiff: ByteBuffer): PhotoDecodeExif? {
            val order = when (tiff.short.toInt()) {
                LITTLE_ENDIAN -> ByteOrder.LITTLE_ENDIAN
                BIG_ENDIAN -> ByteOrder.BIG_ENDIAN
                else -> null
            }
            return order?.let {
                tiff.order(it)
                val magic = tiff.short.toInt()
                val directory = tiff.int
                val validDirectory = directory in TIFF_HEADER_BYTES..tiff.limit() - Short.SIZE_BYTES
                if (magic == TIFF_MAGIC && validDirectory) readEntries(tiff, directory) else null
            }
        }

        private fun readEntries(tiff: ByteBuffer, directory: Int): PhotoDecodeExif? {
            val count = tiff.getShort(directory).toUShort().toInt()
            val start = directory + Short.SIZE_BYTES
            val available = (tiff.limit() - start) / ENTRY_BYTES
            return (0 until minOf(count, available)).firstNotNullOfOrNull { index ->
                val offset = start + index * ENTRY_BYTES
                val isOrientation = tiff.getShort(offset).toInt() == ORIENTATION_TAG &&
                    tiff.getShort(offset + TYPE_OFFSET).toInt() == UNSIGNED_SHORT_TYPE &&
                    tiff.getInt(offset + COUNT_OFFSET) == 1
                val value = tiff.getShort(offset + VALUE_OFFSET).toInt()
                if (isOrientation) entries.getOrNull(value - 1) else null
            }
        }
    }
}

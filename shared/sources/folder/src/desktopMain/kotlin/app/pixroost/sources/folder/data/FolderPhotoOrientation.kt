package app.pixroost.sources.folder.data

import java.awt.geom.AffineTransform
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageReader
import javax.imageio.metadata.IIOMetadataNode
import javax.imageio.plugins.tiff.TIFFDirectory

internal enum class FolderPhotoOrientation(private val tiffValue: Int) {
    NORMAL(FolderExifConstants.NORMAL),
    FLIP_HORIZONTAL(FolderExifConstants.FLIP_HORIZONTAL),
    ROTATE_180(FolderExifConstants.ROTATE_180),
    FLIP_VERTICAL(FolderExifConstants.FLIP_VERTICAL),
    TRANSPOSE(FolderExifConstants.TRANSPOSE),
    ROTATE_90(FolderExifConstants.ROTATE_90),
    TRANSVERSE(FolderExifConstants.TRANSVERSE),
    ROTATE_270(FolderExifConstants.ROTATE_270),
    ;

    fun dimensions(width: Int, height: Int): Pair<Int, Int> =
        if (this >= TRANSPOSE) height to width else width to height

    fun transform(width: Double, height: Double): AffineTransform = when (this) {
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
        fun read(reader: ImageReader, format: String): FolderPhotoOrientation {
            val value = when (format) {
                "jpeg" -> jpegOrientation(reader)

                "tiff" -> TIFFDirectory.createFromMetadata(reader.getImageMetadata(0))
                    .getTIFFField(FolderExifConstants.ORIENTATION_TAG)?.getAsInt(0)

                else -> null
            }
            return entries.firstOrNull { it.tiffValue == value } ?: NORMAL
        }

        private fun jpegOrientation(reader: ImageReader): Int? {
            val metadata = reader.getImageMetadata(0)
            val root = metadata?.getAsTree(metadata.nativeMetadataFormatName) as? IIOMetadataNode ?: return null
            val nodes = root.getElementsByTagName("unknown")
            return (0 until nodes.length).firstNotNullOfOrNull { index ->
                val bytes = (nodes.item(index) as? IIOMetadataNode)?.userObject as? ByteArray
                bytes?.let(::readExif)
            }
        }

        private fun readExif(bytes: ByteArray): Int? {
            val prefix = FolderExifConstants.EXIF_PREFIX
            val headerSize = FolderExifConstants.TIFF_HEADER_BYTES
            val validHeader = bytes.size >= prefix.size + headerSize &&
                prefix.indices.all { bytes[it] == prefix[it] }
            return if (validHeader) {
                val tiff = ByteBuffer.wrap(bytes, prefix.size, bytes.size - prefix.size).slice()
                readDirectory(tiff)
            } else {
                null
            }
        }

        private fun readDirectory(tiff: ByteBuffer): Int? {
            val order = when (tiff.short.toInt()) {
                FolderExifConstants.LITTLE_ENDIAN -> ByteOrder.LITTLE_ENDIAN
                FolderExifConstants.BIG_ENDIAN -> ByteOrder.BIG_ENDIAN
                else -> null
            }
            return order?.let {
                tiff.order(it)
                val magic = tiff.short.toInt()
                val offset = tiff.int
                val validOffset = offset in tiff.position()..(tiff.limit() - Short.SIZE_BYTES)
                if (magic == FolderExifConstants.TIFF_MAGIC && validOffset) {
                    tiff.position(offset)
                    readEntries(tiff)
                } else {
                    null
                }
            }
        }

        private fun readEntries(tiff: ByteBuffer): Int? {
            val count = tiff.short.toUShort().toInt()
            val start = tiff.position()
            val available = tiff.remaining() / FolderExifConstants.ENTRY_BYTES
            return (0 until minOf(count, available)).firstNotNullOfOrNull { index ->
                val offset = start + index * FolderExifConstants.ENTRY_BYTES
                val isOrientation = tiff.getShort(offset).toInt() == FolderExifConstants.ORIENTATION_TAG &&
                    tiff.getShort(offset + FolderExifConstants.TYPE_OFFSET).toInt() == FolderExifConstants.SHORT_TYPE &&
                    tiff.getInt(offset + FolderExifConstants.COUNT_OFFSET) == 1
                tiff.getShort(offset + FolderExifConstants.VALUE_OFFSET).toInt().takeIf { isOrientation }
            }
        }
    }
}

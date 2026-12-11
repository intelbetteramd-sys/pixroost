package app.pixroost.sources.folder.data

import app.pixroost.sources.previews.domain.PreviewConstants
import kotlinx.coroutines.ensureActive
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.IIOException
import javax.imageio.ImageIO
import javax.imageio.ImageReader
import javax.imageio.stream.ImageInputStream
import kotlin.coroutines.CoroutineContext

internal object FolderPreviewDecoder {
    fun decode(input: ImageInputStream, bound: Int, context: CoroutineContext): ByteArray {
        val readers = ImageIO.getImageReaders(input)
        if (!readers.hasNext()) throw IIOException("Unrecognized image data")
        val reader = readers.next()
        try {
            return decode(reader, input, bound, context)
        } finally {
            reader.dispose()
        }
    }

    private fun decode(reader: ImageReader, input: ImageInputStream, bound: Int, context: CoroutineContext): ByteArray {
        val format = configureReader(reader, input)
        val longest = validateDimensions(reader)
        val orientation = FolderPhotoOrientation.read(reader, format)
        val sample = (longest / bound).coerceAtLeast(1)
        val parameters = reader.defaultReadParam.apply { setSourceSubsampling(sample, sample, 0, 0) }
        context.ensureActive()
        val decoded = reader.read(0, parameters) ?: throw IIOException("Image decode failed")
        context.ensureActive()
        check(maxOf(decoded.width, decoded.height) < bound * 2) { "Image reader ignored subsampling" }
        return encode(render(decoded, orientation, bound), context)
    }

    private fun configureReader(reader: ImageReader, input: ImageInputStream): String {
        val format = reader.formatName.lowercase()
        if (format !in FolderPreviewConstants.READERS) throw UnsupportedOperationException("Unsupported image format")
        reader.setInput(input, false, format != "jpeg" && format != "tiff")
        reader.addIIOReadWarningListener { _, _ -> throw IIOException("Incomplete or corrupt image data") }
        return format
    }

    private fun validateDimensions(reader: ImageReader): Int {
        val longest = maxOf(reader.getWidth(0), reader.getHeight(0))
        val shortest = minOf(reader.getWidth(0), reader.getHeight(0))
        if (shortest <= 0 || longest > FolderPreviewConstants.MAX_IMAGE_SIDE_PX ||
            shortest.toLong() * longest > FolderPreviewConstants.MAX_IMAGE_PIXELS
        ) {
            throw IIOException("Image dimensions exceed the folder preview limits")
        }
        return longest
    }

    private fun render(image: BufferedImage, orientation: FolderPhotoOrientation, bound: Int): BufferedImage {
        val (width, height) = orientation.dimensions(image.width, image.height)
        val longest = maxOf(width, height)
        val previewWidth = if (longest <= bound) width else (width.toLong() * bound / longest).toInt().coerceAtLeast(1)
        val previewHeight = if (longest <= bound) {
            height
        } else {
            (height.toLong() * bound / longest).toInt().coerceAtLeast(1)
        }
        val preview = BufferedImage(previewWidth, previewHeight, BufferedImage.TYPE_INT_ARGB)
        val transform = AffineTransform.getScaleInstance(
            previewWidth.toDouble() / width,
            previewHeight.toDouble() / height,
        )
        transform.concatenate(orientation.transform(image.width.toDouble(), image.height.toDouble()))
        val graphics = preview.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            graphics.drawImage(image, transform, null)
        } finally {
            graphics.dispose()
        }
        return preview
    }

    private fun encode(preview: BufferedImage, context: CoroutineContext): ByteArray {
        context.ensureActive()
        val output = ByteArrayOutputStream()
        if (!ImageIO.write(preview, "png", output) || output.size() > PreviewConstants.MAX_BYTES) {
            throw IIOException("Could not encode a bounded PNG preview")
        }
        context.ensureActive()
        return output.toByteArray()
    }
}

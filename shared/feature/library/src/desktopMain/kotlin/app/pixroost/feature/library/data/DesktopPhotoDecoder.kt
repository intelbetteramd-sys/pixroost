package app.pixroost.feature.library.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.asInputStream
import kotlinx.io.asSource
import kotlinx.io.buffered
import org.jetbrains.skia.Image
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.AccessDeniedException
import java.nio.file.NoSuchFileException
import javax.imageio.IIOException
import javax.imageio.ImageIO
import javax.imageio.ImageReader
import javax.imageio.stream.ImageInputStream
import javax.imageio.stream.MemoryCacheImageInputStream
import javax.imageio.stream.MemoryCacheImageOutputStream
import kotlin.coroutines.CoroutineContext

internal object DesktopPhotoDecoder {
    suspend fun decode(reader: OriginalPhotoReader): ImageBitmap {
        val context = currentCoroutineContext()
        return try {
            val (pixels, orientation) = reader.read { source ->
                MemoryCacheImageInputStream(source.buffered().asInputStream()).use { input ->
                    decodePhotoPixels(input, context)
                }
            }
            context.ensureActive()
            val png = ByteArrayOutputStream()
            MemoryCacheImageOutputStream(png).use { output ->
                check(ImageIO.write(orientation.toArgb(pixels), "png", output)) { "PNG encoder unavailable" }
            }
            check(png.size() <= OriginalPhotoConstants.MAX_DECODED_PNG_BYTES) { "Decoded PNG exceeded its byte limit" }
            context.ensureActive()
            Image.makeFromEncoded(png.toByteArray()).use { it.toComposeImageBitmap() }
        } catch (error: SecurityException) {
            throw OriginalPhotoFailure(PermissionDeniedError(error))
        } catch (error: IOException) {
            val failure = when (error) {
                is AccessDeniedException -> PermissionDeniedError(error)
                is NoSuchFileException -> NotFoundError(error)
                else -> StorageError(error)
            }
            throw OriginalPhotoFailure(failure)
        }
    }

    private fun decodePhotoPixels(
        input: ImageInputStream,
        context: CoroutineContext,
    ): Pair<BufferedImage, PhotoDecodeExif> {
        val readers = ImageIO.getImageReaders(input)
        if (!readers.hasNext()) throw UnsupportedOperationException("Unrecognized original image format")
        val decoder = readers.next()
        try {
            val format = configureReader(decoder)
            input.seek(0)
            val orientation = if (format == "jpeg") {
                val header = object : InputStream() {
                    override fun read(): Int = input.read()
                    override fun read(bytes: ByteArray, offset: Int, length: Int): Int =
                        input.read(bytes, offset, length)
                }
                PhotoDecodeExif.read(PhotoDecodeJpegExif.read(header.asSource().buffered()))
            } else {
                PhotoDecodeExif.NORMAL
            }
            input.seek(0)
            decoder.setInput(input, true, true)
            val width = decoder.getWidth(0)
            val height = decoder.getHeight(0)
            OriginalPhotoConstants.validateSourceDimensions(width, height)
            val bound = OriginalPhotoConstants.MAX_SIDE_PX
            val sample = (maxOf(width, height) + bound - 1) / bound
            val params = decoder.defaultReadParam.apply { setSourceSubsampling(sample, sample, 0, 0) }
            context.ensureActive()
            val pixels = checkNotNull(decoder.read(0, params))
            OriginalPhotoConstants.validateOutputDimensions(pixels.width, pixels.height)
            context.ensureActive()
            return pixels to orientation
        } finally {
            decoder.dispose()
        }
    }

    private fun configureReader(decoder: ImageReader): String {
        val format = decoder.formatName.lowercase()
        if (format != "jpeg" && format != "png") {
            throw UnsupportedOperationException("Unsupported original image format")
        }
        decoder.addIIOReadWarningListener { _, _ -> throw IIOException("Incomplete or corrupt original image") }
        return format
    }
}

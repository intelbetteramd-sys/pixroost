package app.pixroost.feature.library.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.pixroost.core.result.PermissionDeniedError
import kotlinx.io.asSource
import kotlinx.io.buffered
import java.io.BufferedInputStream
import java.io.IOException

internal object AndroidPhotoDecoder {
    suspend fun decode(reader: OriginalPhotoReader): ImageBitmap = try {
        // Keep ownership outside read() so a failed EOF check or close also recycles the decoded bitmap.
        var bitmap: Bitmap? = null
        try {
            val (decoded, orientation) = reader.read { input ->
                val header = AndroidPhotoHeaderInputStream(input)
                val stream = BufferedInputStream(header)
                stream.mark(OriginalPhotoConstants.MAX_ANDROID_HEADER_BYTES)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                try {
                    BitmapFactory.decodeStream(stream, null, bounds)
                } finally {
                    header.checkHeaders()
                    input.checkRead()
                }
                val format = bounds.outMimeType
                if (format != "image/jpeg" && format != "image/png") {
                    throw UnsupportedOperationException("Unsupported original image format")
                }
                OriginalPhotoConstants.validateSourceDimensions(bounds.outWidth, bounds.outHeight)
                stream.resetPhotoHeader()
                val orientation = if (format == "image/jpeg") {
                    val value = readAndroidPhotoOrientation(stream)
                    stream.resetPhotoHeader()
                    value
                } else {
                    ExifInterface.ORIENTATION_NORMAL
                }
                input.checkRead()
                header.finishHeaders()
                val options = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    inSampleSize = photoSampleSize(maxOf(bounds.outWidth, bounds.outHeight))
                }
                val pixels = checkNotNull(BitmapFactory.decodeStream(stream, null, options))
                    .also { bitmap = it }
                pixels to orientation
            }
            OriginalPhotoConstants.validateOutputDimensions(decoded.width, decoded.height)
            val oriented = orientPhoto(decoded, orientation)
            if (oriented === decoded) bitmap = null
            oriented.asImageBitmap()
        } finally {
            bitmap?.recycle()
        }
    } catch (error: SecurityException) {
        throw OriginalPhotoFailure(PermissionDeniedError(error))
    }

    private fun BufferedInputStream.resetPhotoHeader() {
        try {
            reset()
        } catch (error: IOException) {
            throw UnsupportedOperationException("Original image header exceeds the replay limit", error)
        }
    }

    private fun readAndroidPhotoOrientation(stream: BufferedInputStream): Int {
        val segment = PhotoDecodeJpegExif.read(stream.asSource().buffered())
        return if (segment == null) {
            ExifInterface.ORIENTATION_NORMAL
        } else {
            // Framework ExifInterface relies on available(). Give it one real APP1 segment in a minimal JPEG
            // so the InputStream constructor works on API 26–29 as well.
            PhotoDecodeJpegExif.boundedJpeg(segment).inputStream().use { exif ->
                ExifInterface(exif).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }
    }

    private fun photoSampleSize(longest: Int): Int {
        var sample = 1
        while (longest > OriginalPhotoConstants.MAX_SIDE_PX * sample) sample *= 2
        return sample
    }

    private fun orientPhoto(bitmap: Bitmap, orientation: Int): Bitmap {
        val transform = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> transform.setScale(-1f, 1f)

            ExifInterface.ORIENTATION_ROTATE_180 -> transform.setScale(-1f, -1f)

            ExifInterface.ORIENTATION_FLIP_VERTICAL -> transform.setScale(1f, -1f)

            ExifInterface.ORIENTATION_TRANSPOSE -> {
                transform.setSinCos(1f, 0f)
                transform.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_90 -> transform.setSinCos(1f, 0f)

            ExifInterface.ORIENTATION_TRANSVERSE -> {
                transform.setSinCos(1f, 0f)
                transform.postScale(1f, -1f)
            }

            ExifInterface.ORIENTATION_ROTATE_270 -> transform.setSinCos(-1f, 0f)
        }
        return if (transform.isIdentity) {
            bitmap
        } else {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, transform, false)
        }
    }
}

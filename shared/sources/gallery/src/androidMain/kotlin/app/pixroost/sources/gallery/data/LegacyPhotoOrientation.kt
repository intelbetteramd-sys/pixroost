package app.pixroost.sources.gallery.data

import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import java.io.BufferedInputStream
import java.io.FileDescriptor
import java.io.IOException

internal object LegacyPhotoOrientation {
    fun apply(bitmap: Bitmap, orientation: Int, signal: CancellationSignal): Bitmap {
        var result: Bitmap? = null
        try {
            signal.throwIfCanceled()
            val matrix = transform(orientation)
            result = if (matrix.isIdentity) {
                bitmap
            } else {
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
            return result
        } finally {
            if (result !== bitmap) bitmap.recycle()
        }
    }

    fun read(file: FileDescriptor): Int = try {
        val duplicate = ParcelFileDescriptor.dup(file)
        ParcelFileDescriptor.AutoCloseInputStream(duplicate).use { stream ->
            // dup shares its offset with the decoder's descriptor. Restore it before closing our duplicate.
            val position = stream.channel.position()
            try {
                stream.channel.position(0)
                val exif = ExifInterface(BufferedInputStream(stream))
                exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } finally {
                stream.channel.position(position)
            }
        }
    } catch (_: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun transform(orientation: Int): Matrix = Matrix().apply {
        val quarter = LegacyGalleryThumbnailConstants.QUARTER_TURN
        val half = LegacyGalleryThumbnailConstants.HALF_TURN
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)

            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(half)

            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)

            ExifInterface.ORIENTATION_TRANSPOSE -> {
                setRotate(quarter)
                postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(quarter)

            ExifInterface.ORIENTATION_TRANSVERSE -> {
                setRotate(-quarter)
                postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-quarter)
        }
    }
}

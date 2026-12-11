package app.pixroost.sources.gallery.data

import android.graphics.Bitmap
import android.os.CancellationSignal
import java.io.ByteArrayOutputStream
import java.io.IOException

internal object GalleryPreviewPng {
    fun encode(bitmap: Bitmap, bound: Int, signal: CancellationSignal): ByteArray {
        var preview = bitmap
        try {
            signal.throwIfCanceled()
            val longest = maxOf(bitmap.width, bitmap.height)
            if (longest > bound) {
                val width = (bitmap.width.toLong() * bound / longest).toInt().coerceAtLeast(1)
                val height = (bitmap.height.toLong() * bound / longest).toInt().coerceAtLeast(1)
                preview = Bitmap.createScaledBitmap(bitmap, width, height, true)
            }
            val output = ByteArrayOutputStream()
            if (!preview.compress(Bitmap.CompressFormat.PNG, LegacyGalleryThumbnailConstants.PNG_QUALITY, output)) {
                throw IOException("PNG encoding failed")
            }
            signal.throwIfCanceled()
            return output.toByteArray()
        } finally {
            if (preview !== bitmap) preview.recycle()
            bitmap.recycle()
        }
    }
}

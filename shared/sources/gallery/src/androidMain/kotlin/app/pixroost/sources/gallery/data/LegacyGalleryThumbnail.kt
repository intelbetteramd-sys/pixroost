package app.pixroost.sources.gallery.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.CancellationSignal
import app.pixroost.sources.api.domain.model.MediaType
import java.io.FileDescriptor
import java.io.FileNotFoundException
import java.io.IOException

internal class LegacyGalleryThumbnail(private val resolver: ContentResolver) {
    fun load(key: MediaStoreKey, bound: Int, signal: CancellationSignal): Bitmap {
        val descriptor = resolver.openFileDescriptor(key.uri(), "r", signal) ?: throw FileNotFoundException()
        var owned: Bitmap? = null
        try {
            val result = descriptor.use {
                signal.throwIfCanceled()
                when (key.type) {
                    MediaType.PHOTO -> photo(it.fileDescriptor, bound, signal)
                    MediaType.VIDEO -> video(it.fileDescriptor, bound, signal)
                    MediaType.LIVE_PHOTO -> throw GalleryMissingException()
                }.also { bitmap -> owned = bitmap }
            }
            owned = null
            return result
        } finally {
            owned?.recycle()
        }
    }

    private fun photo(file: FileDescriptor, bound: Int, signal: CancellationSignal): Bitmap {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFileDescriptor(file, null, options)
        val largest = maxOf(options.outWidth, options.outHeight)
        if (minOf(options.outWidth, options.outHeight) <= 0 ||
            largest > LegacyGalleryThumbnailConstants.MAX_PHOTO_SIDE_PX
        ) {
            throw IOException("Invalid legacy photo dimensions")
        }
        signal.throwIfCanceled()
        val orientation = if (options.outMimeType == "image/jpeg") {
            LegacyPhotoOrientation.read(file)
        } else {
            ExifInterface.ORIENTATION_NORMAL
        }
        signal.throwIfCanceled()
        // BitmapFactory rounds down to a power of two. Keep the intermediate bitmap within twice the bound.
        options.inSampleSize = Integer.highestOneBit((largest / bound).coerceAtLeast(1))
        options.inJustDecodeBounds = false
        val bitmap = BitmapFactory.decodeFileDescriptor(file, null, options)
            ?: throw IOException("Thumbnail decode failed")
        return LegacyPhotoOrientation.apply(bitmap, orientation, signal)
    }

    private fun video(file: FileDescriptor, bound: Int, signal: CancellationSignal): Bitmap {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file)
            signal.throwIfCanceled()
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    LegacyGalleryThumbnailConstants.REPRESENTATIVE_FRAME,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    bound,
                    bound,
                )
            } else {
                checkFrameSize(retriever)
                retriever.getFrameAtTime(
                    LegacyGalleryThumbnailConstants.REPRESENTATIVE_FRAME,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                )
            }
            return frame ?: throw IOException("Video thumbnail unavailable")
        } finally {
            retriever.release()
        }
    }

    private fun checkFrameSize(retriever: MediaMetadataRetriever) {
        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        if (minOf(width, height) <= 0 || width.toLong() * height > LegacyGalleryThumbnailConstants.MAX_FRAME_PIXELS) {
            throw IOException("Legacy video frame exceeds the decode limit")
        }
    }
}

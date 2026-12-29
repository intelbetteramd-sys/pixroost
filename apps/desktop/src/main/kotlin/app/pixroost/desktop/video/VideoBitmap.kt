package app.pixroost.desktop.video

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

internal fun DesktopVideo.Frame.toVideoBitmap(scratch: ByteArray? = null): ImageBitmap {
    val bytesPerPixel = Int.SIZE_BYTES
    require(width > 0 && height > 0) { "Invalid video dimensions" }
    require(pitch >= width.toLong() * bytesPerPixel) { "Video row exceeds pitch" }
    val source = requireNotNull(bgra)
    require(pitch.toLong() * height == source.size.toLong()) { "Invalid video buffer size" }

    // Both products fit in Int because the complete padded frame fits in source.
    val rowBytes = width * bytesPerPixel
    val pixels = scratch ?: ByteArray(rowBytes * height)
    require(pixels.size == rowBytes * height)
    if (rowBytes == pitch) {
        source.copyInto(pixels)
    } else {
        for (row in 0 until height) {
            val start = row * pitch
            source.copyInto(pixels, row * rowBytes, start, start + rowBytes)
        }
    }
    // RV32 leaves the fourth byte undefined. Skia's OPAQUE flag assumes it is already opaque.
    for (alpha in bytesPerPixel - 1 until pixels.size step bytesPerPixel) {
        pixels[alpha] = -1
    }

    val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
    val bitmap = Bitmap()
    if (!bitmap.installPixels(info, pixels, rowBytes)) {
        bitmap.close()
        error("Unable to install video pixels")
    }
    return bitmap.setImmutable().asComposeImageBitmap()
}

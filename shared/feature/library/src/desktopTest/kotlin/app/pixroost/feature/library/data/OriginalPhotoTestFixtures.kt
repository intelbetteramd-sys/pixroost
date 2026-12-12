package app.pixroost.feature.library.data

import app.pixroost.library.domain.model.LibraryOriginal
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

internal object OriginalPhotoTestFixtures {
    fun TestScope.loader(source: OriginalPhotoTestSource) =
        OriginalPhotoLoader(PreviewSourceResolver { source }, StandardTestDispatcher(testScheduler))

    fun original(source: OriginalPhotoTestSource) = LibraryOriginal(1, source.pinned, MediaType.PHOTO, "a.jpg")

    fun encoded(format: String, width: Int, height: Int): ByteArray =
        encode(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format)

    fun rotatedJpeg(orientation: Int = 6): ByteArray {
        val image = BufferedImage(24, 12, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = Color.RED
            graphics.fillRect(0, 0, 12, 12)
            graphics.color = Color.BLUE
            graphics.fillRect(12, 0, 12, 12)
        } finally {
            graphics.dispose()
        }
        val jpeg = encode(image, "jpeg")
        val exifSegment = byteArrayOf(
            0xff.toByte(), 0xe1.toByte(), 0, 34, 69, 120, 105, 102, 0, 0,
            73, 73, 42, 0, 8, 0, 0, 0, 1, 0, 0x12, 1, 3, 0,
            1, 0, 0, 0, orientation.toByte(), 0, 0, 0, 0, 0, 0, 0,
        )
        check(jpeg[3].toUByte().toInt() == 0xe0)
        val app0Length = (jpeg[4].toUByte().toInt() shl 8) or jpeg[5].toUByte().toInt()
        val app0End = 4 + app0Length
        return jpeg.copyOfRange(0, app0End) + exifSegment + jpeg.copyOfRange(app0End, jpeg.size)
    }

    private fun encode(image: BufferedImage, format: String): ByteArray = ByteArrayOutputStream().use { output ->
        check(ImageIO.write(image, format, output))
        output.toByteArray()
    }
}

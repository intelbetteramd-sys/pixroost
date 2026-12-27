package app.pixroost.feature.library.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.roundToInt

internal object LibraryVisualFrame {
    private const val SAMPLE_DIVISIONS = 7

    fun hasPictureInEveryTile(image: ImageBitmap, tiles: List<Rect>): Boolean {
        val bitmap = image.asSkiaBitmap()
        return tiles.all { tile ->
            // The center excludes the top-left source marks and bottom-right duration badge.
            val left = tile.left.roundToInt()
            val top = tile.top.roundToInt()
            val firstPixel = bitmap.getColor(
                left + tile.width.toInt() / SAMPLE_DIVISIONS,
                top + tile.height.toInt() / 3,
            )
            (2..5).any { column ->
                (2..4).any { row ->
                    val x = left + (tile.width * column / SAMPLE_DIVISIONS).toInt()
                    val y = top + (tile.height * row / SAMPLE_DIVISIONS).toInt()
                    bitmap.getColor(x, y) != firstPixel
                }
            }
        }
    }

    fun writePng(
        bitmap: ImageBitmap,
        name: String,
        outputDirectory: String = System.getProperty(
            LibraryVisualConstants.OUTPUT_PROPERTY,
            LibraryVisualConstants.DEFAULT_OUTPUT_DIRECTORY,
        ),
    ) {
        val directory = Path.of(outputDirectory).toAbsolutePath().normalize()
        Files.createDirectories(directory)
        val output = directory.resolve("$name.png")
        Image.makeFromBitmap(bitmap.asSkiaBitmap()).use { image ->
            checkNotNull(image.encodeToData(EncodedImageFormat.PNG)) { "Could not encode $name" }.use { png ->
                Files.write(output, png.bytes)
            }
        }
        println("Compose feed screenshot: $output")
    }
}

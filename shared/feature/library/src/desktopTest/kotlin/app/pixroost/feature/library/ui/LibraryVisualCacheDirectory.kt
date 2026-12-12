package app.pixroost.feature.library.ui

import java.io.IOException
import java.nio.file.Files

/** Owns a new test cache and allows Windows a bounded interval to release outstanding file handles. */
internal class LibraryVisualCacheDirectory : AutoCloseable {
    val path = Files.createTempDirectory("pixroost-visual-cache-")

    override fun close() {
        repeat(LibraryVisualConstants.CACHE_DELETE_ATTEMPTS) { attempt ->
            if (path.toFile().deleteRecursively()) return
            if (attempt < LibraryVisualConstants.CACHE_DELETE_ATTEMPTS - 1) {
                Thread.sleep(LibraryVisualConstants.CACHE_DELETE_DELAY_MILLIS)
            }
        }
        throw IOException("Could not remove the test preview cache: $path")
    }
}

package app.pixroost.feature.library.ui

import com.sun.nio.file.ExtendedOpenOption
import org.junit.Assume.assumeTrue
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LibraryVisualCacheDirectoryTest {
    @Test
    fun `close removes only its owned nested cache`() {
        val cache = LibraryVisualCacheDirectory()
        val unrelated = LibraryVisualCacheDirectory()
        try {
            Files.writeString(Files.createDirectories(cache.path.resolve("entries")).resolve("image"), "preview")
            Files.writeString(unrelated.path.resolve("keep"), "other cache")
            cache.close()
            assertFalse(Files.exists(cache.path))
            assertTrue(Files.exists(unrelated.path.resolve("keep")))
            cache.close()
        } finally {
            cache.close()
            unrelated.close()
        }
    }

    @Test
    fun `Windows cleanup waits for an outstanding read to release its file`() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        val cache = LibraryVisualCacheDirectory()
        val file = Files.writeString(cache.path.resolve("preview"), "image")
        val reader = FileChannel.open(file, StandardOpenOption.READ, ExtendedOpenOption.NOSHARE_DELETE)
        val release = Executors.newSingleThreadScheduledExecutor()
        try {
            assertFalse(file.toFile().delete(), "The real Windows handle must prevent deletion")
            release.schedule({
                reader.close()
            }, LibraryVisualConstants.LOCK_RELEASE_DELAY_MILLIS, TimeUnit.MILLISECONDS)
            cache.close()
            assertFalse(Files.exists(cache.path))
        } finally {
            reader.close()
            release.shutdownNow()
            cache.close()
        }
    }

    @Test
    fun `Windows persistent lock is reported without replacing the capture failure`() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        val cache = LibraryVisualCacheDirectory()
        val file = Files.writeString(cache.path.resolve("preview"), "image")
        val original = IllegalStateException("capture failed")
        try {
            FileChannel.open(file, StandardOpenOption.READ, ExtendedOpenOption.NOSHARE_DELETE).use {
                val failure = assertFailsWith<IllegalStateException> { cache.use { throw original } }
                assertSame(original, failure)
                assertIs<IOException>(failure.suppressed.single())
                assertTrue(Files.exists(file))
            }
        } finally {
            cache.close()
        }
    }
}

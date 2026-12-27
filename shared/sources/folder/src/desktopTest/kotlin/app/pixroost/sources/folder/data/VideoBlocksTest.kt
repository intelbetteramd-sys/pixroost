package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class VideoBlocksTest {
    @Test
    fun `loss of attachment stops the initial pass before the next block`() {
        var reads = 0
        val handle = object : VideoHandle {
            override val identity = VideoIdentity(emptyList(), "test", VideoBlockConstants.BYTES * 2L, 0)
            override fun read(offset: Long, destination: ByteBuffer): Int {
                reads++
                val count = destination.remaining()
                destination.position(destination.limit())
                return count
            }
            override fun close() = Unit
        }
        val blocks = VideoBlocks(handle, EmptyCoroutineContext)
        assertFailsWith<IOException> { blocks.index { if (reads > 0) throw IOException() } }
        assertEquals(1, reads)
    }

    @Test
    fun `revocation interrupts a pending read and discards late bytes`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val revoked = CountDownLatch(1)
        var calls = 0
        val handle = object : VideoHandle {
            override val identity = VideoIdentity(emptyList(), "test", 1, 0)
            override fun read(offset: Long, destination: ByteBuffer): Int {
                if (calls++ > 0) {
                    pending.complete(Unit)
                    check(revoked.await(10, TimeUnit.SECONDS))
                }
                destination.put(1)
                return 1
            }
            override fun close() = revoked.countDown()
        }
        val blocks = VideoBlocks(handle, EmptyCoroutineContext)
        blocks.index {}
        val video = VerifiedFolderVideo(handle, blocks) {}
        val output = ByteBuffer.allocate(1)
        val reading = async(DefaultDispatcherProvider.io) {
            assertFailsWith<IOException> { video.read(0, output) }
        }
        pending.await()
        video.close()
        reading.await()
        assertTrue(revoked.count == 0L)
        assertEquals(0, output.position())
    }
}

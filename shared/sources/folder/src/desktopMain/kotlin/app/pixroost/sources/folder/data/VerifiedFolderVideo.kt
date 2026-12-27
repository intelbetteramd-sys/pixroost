package app.pixroost.sources.folder.data

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.ClosedChannelException

internal class VerifiedFolderVideo(
    private val handle: VideoHandle,
    private val blocks: VideoBlocks,
    private val verify: () -> Unit,
) : FolderVideo {
    override val size = handle.size
    private val delivery = Any()

    @Volatile
    private var closed = false

    @Synchronized
    override fun read(offset: Long, destination: ByteBuffer): Int {
        require(offset >= 0 && !destination.isReadOnly)
        return guarded {
            when {
                !destination.hasRemaining() -> 0

                offset >= size -> -1

                else -> {
                    val bytes = blocks.verified(offset)
                    checkAccess()
                    val count = minOf(destination.remaining(), bytes.remaining())
                    synchronized(delivery) {
                        if (closed) throw ClosedChannelException()
                        destination.put(bytes.limit(bytes.position() + count))
                    }
                    count
                }
            }
        }
    }

    @Synchronized
    override fun validate() = guarded { Unit }

    override fun close() {
        synchronized(delivery) {
            if (closed) return
            closed = true
        }
        handle.close()
    }

    private fun checkAccess() {
        if (closed) throw ClosedChannelException()
        verify()
        if (closed) throw ClosedChannelException()
    }

    private inline fun <T> guarded(action: () -> T): T {
        var success = false
        try {
            checkAccess()
            return action().also { success = true }
        } catch (error: IOException) {
            throw FolderErrors.streamFailure(error)
        } catch (error: SecurityException) {
            throw FolderErrors.streamFailure(error)
        } finally {
            if (!success) close()
        }
    }
}

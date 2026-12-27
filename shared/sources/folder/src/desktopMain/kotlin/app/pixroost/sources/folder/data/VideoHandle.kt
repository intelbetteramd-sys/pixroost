package app.pixroost.sources.folder.data

import java.nio.ByteBuffer

/** The identity and size belong to the handle that supplies the bytes. Close must interrupt an active read. */
internal interface VideoHandle : AutoCloseable {
    val identity: VideoIdentity
    val size: Long get() = identity.size
    fun read(offset: Long, destination: ByteBuffer): Int
    override fun close()
}

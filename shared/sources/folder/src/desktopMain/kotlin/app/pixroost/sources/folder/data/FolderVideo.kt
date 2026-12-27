package app.pixroost.sources.folder.data

import java.nio.ByteBuffer

/** A revocable view of one indexed revision. No path, native handle or unverified bytes cross this boundary. */
interface FolderVideo : AutoCloseable {
    val size: Long

    /** Blocking, serialized and positional. Returns a short read at a block boundary or -1 at EOF. */
    fun read(offset: Long, destination: ByteBuffer): Int

    /** Recheck the attachment while paused or playing buffered frames. */
    fun validate()

    /** Also safe from a different thread while read is active. */
    override fun close()
}

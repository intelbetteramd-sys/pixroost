package app.pixroost.sources.folder.data

import java.nio.ByteBuffer
import java.nio.channels.FileChannel

internal class LinuxVideoHandle(override val identity: VideoIdentity, private val channel: FileChannel) : VideoHandle {
    override fun read(offset: Long, destination: ByteBuffer) = channel.read(destination, offset)
    override fun close() = channel.close()
}

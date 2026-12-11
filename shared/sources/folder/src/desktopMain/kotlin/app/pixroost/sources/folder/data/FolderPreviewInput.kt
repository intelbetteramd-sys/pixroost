package app.pixroost.sources.folder.data

import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import javax.imageio.stream.ImageInputStreamImpl
import kotlin.coroutines.CoroutineContext

/** Gives ImageIO random access to the caller-owned private snapshot without copying it again. */
internal class FolderPreviewInput(private val channel: SeekableByteChannel, private val context: CoroutineContext) :
    ImageInputStreamImpl() {
    private val singleByte = ByteArray(1)

    override fun read(): Int = if (read(singleByte, 0, singleByte.size) < 0) -1 else singleByte[0].toUByte().toInt()

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
        checkClosed()
        context.ensureActive()
        bitOffset = 0
        channel.position(streamPos)
        val count = channel.read(ByteBuffer.wrap(bytes, offset, length))
        if (count > 0) streamPos += count
        return count
    }

    override fun length(): Long = channel.size()
}

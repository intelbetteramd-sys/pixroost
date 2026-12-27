package app.pixroost.sources.folder.data

import java.io.IOException
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.ref.Reference
import java.nio.ByteBuffer
import java.nio.channels.ClosedChannelException

internal class WindowsVideoHandle(private val handle: MemorySegment, override val identity: VideoIdentity) :
    VideoHandle {
    private val reader = Any()
    private val lifecycle = Any()
    private var closed = false
    private var active = false

    // Exactly one outstanding operation, so the file handle itself can signal completion.
    override fun read(offset: Long, destination: ByteBuffer): Int = synchronized(reader) {
        require(offset >= 0 && destination.isDirect && !destination.isReadOnly)
        synchronized(lifecycle) {
            if (closed) throw ClosedChannelException()
            active = true
        }
        try {
            val count = when {
                !destination.hasRemaining() -> 0
                offset >= size -> -1
                else -> transfer(offset, destination)
            }
            synchronized(lifecycle) {
                if (closed) throw ClosedChannelException()
                if (count > 0) destination.position(destination.position() + count)
                count
            }
        } finally {
            Reference.reachabilityFence(destination)
            synchronized(lifecycle) {
                active = false
                if (closed) WindowsFileIdentity.closeHandle(handle)
            }
        }
    }

    override fun close() {
        synchronized(lifecycle) {
            if (!closed) {
                closed = true
                if (active) cancel() else WindowsFileIdentity.closeHandle(handle)
            }
        }
    }

    private fun cancel() {
        WindowsVideoNative.cancel.invokeWithArguments(handle, MemorySegment.NULL)
    }

    private fun transfer(offset: Long, destination: ByteBuffer): Int = Arena.ofConfined().use { arena ->
        val state = arena.allocate(WindowsVideoNative.stateLayout)
        val operation = arena.allocate(WindowsVideoConstants.OVERLAPPED_SIZE, WindowsFileIdentityConstants.ALIGNMENT)
        operation.set(JAVA_LONG, WindowsVideoConstants.READ_OFFSET, offset)
        val bytes = arena.allocate(JAVA_INT)
        val length = minOf(destination.remaining().toLong(), size - offset).toInt()
        val success = WindowsVideoNative.read.invokeWithArguments(
            state,
            handle,
            MemorySegment.ofBuffer(destination),
            length,
            MemorySegment.NULL,
            operation,
        ) as Int
        val error = if (success == 0) state.get(JAVA_INT, WindowsVideoNative.errorOffset) else 0
        when (error) {
            0, WindowsVideoConstants.ERROR_IO_PENDING -> complete(operation, bytes, state)
            WindowsVideoConstants.ERROR_HANDLE_EOF -> -1
            else -> throw IOException()
        }
    }

    private fun complete(operation: MemorySegment, bytes: MemorySegment, state: MemorySegment): Int {
        // Close may have tried to cancel before ReadFile submitted the request. Even after cancellation,
        // wait for terminal completion before releasing OVERLAPPED or returning the buffer to the caller.
        synchronized(lifecycle) {
            if (closed) cancel()
        }
        val success = WindowsVideoNative.result.invokeWithArguments(state, handle, operation, bytes, 1) as Int
        val error = if (success == 0) state.get(JAVA_INT, WindowsVideoNative.errorOffset) else 0
        return when (error) {
            0 -> bytes.get(JAVA_INT, 0).takeIf { it > 0 } ?: -1
            WindowsVideoConstants.ERROR_HANDLE_EOF -> -1
            else -> throw IOException()
        }
    }
}

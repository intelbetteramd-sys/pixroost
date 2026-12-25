package app.pixroost.desktop.library

import app.pixroost.desktop.DesktopConstants
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/** Keep the file in place: unlinking it would let another process lock a different inode. */
internal class DesktopProfileLock private constructor(private val path: Path, private val lock: FileLock) :
    AutoCloseable {
    override fun close() {
        synchronized(held) {
            if (lock.channel().isOpen) {
                try {
                    lock.channel().close()
                } finally {
                    held.remove(path)
                }
            }
        }
    }

    companion object {
        // On POSIX, closing even a second descriptor for this file can drop the first process lock.
        private val held = mutableSetOf<Path>()

        fun tryAcquire(directory: Path): DesktopProfileLock? = synchronized(held) {
            val path = directory.toRealPath().resolve(DesktopConstants.PROFILE_LOCK_FILE)
            if (path in held) return@synchronized null
            val channel = FileChannel.open(
                path,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS,
            )
            try {
                channel.tryLock()?.let { lock ->
                    held.add(path)
                    DesktopProfileLock(path, lock)
                }
            } catch (_: OverlappingFileLockException) {
                null
            } finally {
                if (path !in held) channel.close()
            }
        }
    }
}

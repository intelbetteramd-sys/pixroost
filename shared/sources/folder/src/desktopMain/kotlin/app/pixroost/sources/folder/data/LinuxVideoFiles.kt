package app.pixroost.sources.folder.data

import java.io.IOException
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemoryLayout.PathElement.groupElement
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.nio.channels.FileChannel
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.TimeUnit
import app.pixroost.sources.folder.data.LinuxVideoConstants as Linux

/** Walk from / without following links. Only the already inspected O_PATH descriptor is reopened for reading. */
internal object LinuxVideoFiles {
    private val linker = Linker.nativeLinker()
    private val libc = linker.defaultLookup()
    private val stateLayout = Linker.Option.captureStateLayout()
    private val errorOffset = stateLayout.byteOffset(groupElement("errno"))
    private val openAt = linker.downcallHandle(
        libc.find("openat").orElseThrow(),
        FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT),
        Linker.Option.firstVariadicArg(3),
        Linker.Option.captureCallState("errno"),
    )
    private val close = linker.downcallHandle(
        libc.find("close").orElseThrow(),
        FunctionDescriptor.of(JAVA_INT, JAVA_INT),
    )
    private val stat = linker.downcallHandle(
        libc.find("fstatfs").orElseThrow(),
        FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS),
    )
    private val localTypes = setOf(
        Linux.EXT,
        Linux.XFS,
        Linux.BTRFS,
        Linux.TMPFS,
        Linux.F2FS,
        Linux.EXFAT,
        Linux.MSDOS,
        Linux.NTFS,
    )

    fun open(videoPath: VideoPath): VideoHandle = Arena.ofConfined().use { arena ->
        val directories = mutableListOf<String>()
        val path = videoPath.path
        var fd = component(arena, Linux.AT_FDCWD, "/", directory = true)
        try {
            for ((index, name) in path.withIndex()) {
                val id = identity(attributes(fd))
                videoPath.checkDirectory(index, id)
                directories.add(id)
                val parent = fd
                fd = component(arena, parent, name.toString(), index < path.nameCount - 1)
                close.invokeWithArguments(parent)
            }
            val attrs = attributes(fd)
            if (!attrs.isRegularFile) throw AccessDeniedException(null)
            val id = identity(attrs)
            videoPath.checkFile(id)
            val modified = attrs.lastModifiedTime().to(TimeUnit.NANOSECONDS)
            val identity = VideoIdentity(directories, id, attrs.size(), modified)
            reader(arena, fd, identity)
        } finally {
            close.invokeWithArguments(fd)
        }
    }

    private fun attributes(fd: Int) =
        Files.readAttributes(Path.of("/proc/self/fd/$fd"), BasicFileAttributes::class.java)

    private fun identity(attributes: BasicFileAttributes): String =
        attributes.fileKey()?.toString() ?: throw UnsupportedOperationException()

    private fun reader(arena: Arena, fd: Int, identity: VideoIdentity): VideoHandle {
        // O_NONBLOCK refuses an outstanding write lease. Keep this read descriptor until FileChannel owns
        // the same inode so that a new exclusive lease cannot be established between the two opens.
        val state = arena.allocate(stateLayout)
        val name = arena.allocateFrom("/proc/self/fd/$fd")
        val data = openAt.invokeWithArguments(state, Linux.AT_FDCWD, name, Linux.READ_NONBLOCK_CLOEXEC) as Int
        if (data < 0) openFailed(state.get(JAVA_INT, errorOffset))
        try {
            val path = Path.of("/proc/self/fd/$data")
            return LinuxVideoHandle(identity, FileChannel.open(path, StandardOpenOption.READ))
        } finally {
            close.invokeWithArguments(data)
        }
    }

    private fun openFailed(error: Int): Nothing {
        if (error == Linux.ACCESS_DENIED) throw AccessDeniedException(null)
        throw NoSuchFileException(null)
    }

    private fun component(arena: Arena, parent: Int, name: String, directory: Boolean): Int {
        val flags = Linux.PATH_NOFOLLOW_CLOEXEC or if (directory) Linux.DIRECTORY else 0
        val state = arena.allocate(stateLayout)
        val fd = openAt.invokeWithArguments(state, parent, arena.allocateFrom(name), flags) as Int
        if (fd < 0) openFailed(state.get(JAVA_INT, errorOffset))
        var accepted = false
        try {
            val info = arena.allocate(Linux.STATFS_BYTES, JAVA_LONG.byteAlignment())
            if (stat.invokeWithArguments(fd, info) as Int != 0) throw IOException()
            if (info.get(JAVA_LONG, 0) !in localTypes) throw UnsupportedOperationException()
            accepted = true
            return fd
        } finally {
            if (!accepted) close.invokeWithArguments(fd)
        }
    }
}

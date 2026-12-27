package app.pixroost.sources.folder.data

import java.io.IOException
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.foreign.ValueLayout.JAVA_SHORT
import java.nio.file.AccessDeniedException
import java.nio.file.FileSystems
import java.nio.file.Path
import app.pixroost.sources.folder.data.WindowsVideoConstants as Win

internal object WindowsVideoFiles {
    private val driveRoot = Regex("""[A-Za-z]:\\""")
    private val localVolume = Regex("""\\Device\\HarddiskVolume[0-9]+""", RegexOption.IGNORE_CASE)

    // Resolve the drive once. Check each directory before using its handle to open the next name.
    fun open(videoPath: VideoPath): VideoHandle = Arena.ofConfined().use { arena ->
        val path = videoPath.path
        if (path.nameCount == 0) throw AccessDeniedException(null)
        val volume = resolveVolume(path, arena)
        val directories = ArrayList<String>(path.nameCount)
        val names = arena.allocate((path.toString().length + 1L) * WindowsFileIdentityConstants.WCHAR_SIZE)
        var current = openComponent(MemorySegment.NULL, "$volume\\", arena, video = false)
        var transferred = false
        try {
            for ((index, component) in path.withIndex()) {
                videoPath.checkDirectory(index, current.id)
                directories += current.id
                val name = component.toString()
                checkName(name)
                val parent = current.handle
                current = openComponent(parent, name, arena, video = index == path.nameCount - 1)
                WindowsFileIdentity.closeHandle(parent)
                checkOpenedName(current.handle, name, names)
            }
            videoPath.checkFile(current.id)
            val size = arena.allocate(JAVA_LONG)
            if (WindowsVideoNative.fileSize.invokeWithArguments(current.handle, size) as Int == 0) throw IOException()
            val identity = VideoIdentity(directories, current.id, size.get(JAVA_LONG, 0), current.lastWriteTime)
            WindowsVideoHandle(current.handle, identity).also { transferred = true }
        } finally {
            if (!transferred) WindowsFileIdentity.closeHandle(current.handle)
        }
    }

    private fun checkName(name: String) {
        if (name.endsWith('.') || name.endsWith(' ') || ':' in name) throw AccessDeniedException(null)
        if (!Charsets.UTF_16LE.newEncoder().canEncode(name)) throw AccessDeniedException(null)
    }

    // A short DOS alias may still resolve to the expected ID. Compare the normalized long name on the handle.
    private fun checkOpenedName(handle: MemorySegment, name: String, buffer: MemorySegment) {
        val capacity = (buffer.byteSize() / WindowsFileIdentityConstants.WCHAR_SIZE).toInt()
        val length = WindowsVideoNative.finalName.invokeWithArguments(
            handle,
            buffer,
            capacity,
            Win.VOLUME_NAME_NONE,
        ) as Int
        if (length !in 1 until capacity) throw AccessDeniedException(null)
        val actual = buffer.getString(0, Charsets.UTF_16LE).substringAfterLast('\\')
        if (!actual.equals(name, ignoreCase = true)) throw AccessDeniedException(null)
    }

    private fun resolveVolume(path: Path, arena: Arena): String {
        if (path.fileSystem != FileSystems.getDefault() || !path.isAbsolute ||
            !driveRoot.matches(path.root.toString())
        ) {
            throw AccessDeniedException(null)
        }
        val drive = path.root.toString().take(Win.DRIVE_NAME_LENGTH)
        val name = arena.allocateFrom(drive, Charsets.UTF_16LE)
        val output = arena.allocate(Win.DEVICE_CHARS * WindowsFileIdentityConstants.WCHAR_SIZE)
        val count = WindowsVideoNative.queryDevice.invokeWithArguments(name, output, Win.DEVICE_CHARS) as Int
        // Reject redirectors and SUBST targets before issuing any filesystem request.
        val volume = if (count == 0) "" else output.getString(0, Charsets.UTF_16LE)
        if (!localVolume.matches(volume)) throw AccessDeniedException(null)
        return volume
    }

    private fun openComponent(parent: MemorySegment, name: String, arena: Arena, video: Boolean): Component {
        val handle = create(parent, name, arena, video)
        var accepted = false
        try {
            val info = WindowsFileIdentity.basicInfo(handle, arena) ?: throw IOException()
            checkAttributes(handle, info.attributes, video)
            val id = WindowsFileIdentity.read(handle, arena) ?: throw IOException()
            return Component(handle, id, info.lastWriteTime).also { accepted = true }
        } finally {
            if (!accepted) WindowsFileIdentity.closeHandle(handle)
        }
    }

    private fun checkAttributes(handle: MemorySegment, attributes: Int, video: Boolean) {
        val disk = WindowsVideoNative.fileType.invokeWithArguments(handle) as Int == Win.FILE_TYPE_DISK
        val directory = attributes and Win.DIRECTORY != 0
        if (!disk || attributes and Win.EXCLUDED != 0 || directory == video) throw AccessDeniedException(null)
    }

    private fun create(parent: MemorySegment, name: String, arena: Arena, video: Boolean): MemorySegment {
        val result = arena.allocate(ADDRESS)
        val access = WindowsFileIdentityConstants.FILE_READ_ATTRIBUTES or Win.SYNCHRONIZE
        val flags = Win.FILE_OPEN_REPARSE_POINT or Win.FILE_OPEN_NO_RECALL or Win.FILE_COMPLETE_IF_OPLOCKED
        val status = WindowsVideoNative.create.invokeWithArguments(
            result,
            if (video) access or Win.FILE_READ_DATA else access,
            objectAttributes(parent, name, arena),
            arena.allocate(Win.IO_STATUS_BLOCK_SIZE, WindowsFileIdentityConstants.ALIGNMENT),
            MemorySegment.NULL,
            0,
            WindowsFileIdentityConstants.SHARE_READ_WRITE_DELETE,
            Win.FILE_OPEN,
            if (video) flags or Win.FILE_NON_DIRECTORY_FILE else flags,
            MemorySegment.NULL,
            0,
        ) as Int
        if (status < 0) WindowsFileIdentity.fail(WindowsVideoNative.dosError.invokeWithArguments(status) as Int)
        val handle = result.get(ADDRESS, 0)
        if (handle.address() == 0L || handle.address() == -1L) throw IOException()
        // STATUS_OPLOCK_BREAK_IN_PROGRESS and other informational successes can still transfer ownership.
        if (status > 0) {
            WindowsFileIdentity.closeHandle(handle)
            throw IOException()
        }
        return handle
    }

    private fun objectAttributes(parent: MemorySegment, name: String, arena: Arena): MemorySegment {
        val length = name.length * WindowsFileIdentityConstants.WCHAR_SIZE
        if (length > UShort.MAX_VALUE.toLong()) throw AccessDeniedException(null)
        val text = arena.allocate(Win.UNICODE_STRING_SIZE, WindowsFileIdentityConstants.ALIGNMENT)
        text.set(JAVA_SHORT, 0, length.toShort())
        text.set(JAVA_SHORT, Win.MAX_LENGTH_OFFSET, length.toShort())
        text.set(ADDRESS, Win.BUFFER_OFFSET, arena.allocateFrom(name, Charsets.UTF_16LE))
        return arena.allocate(Win.OBJECT_ATTRIBUTES_SIZE, WindowsFileIdentityConstants.ALIGNMENT).apply {
            set(JAVA_INT, 0, Win.OBJECT_ATTRIBUTES_SIZE.toInt())
            set(ADDRESS, Win.ROOT_OFFSET, parent)
            set(ADDRESS, Win.NAME_OFFSET, text)
            set(JAVA_INT, Win.FLAGS_OFFSET, Win.OBJ_CASE_INSENSITIVE or Win.OBJ_DONT_REPARSE)
        }
    }

    private class Component(val handle: MemorySegment, val id: String, val lastWriteTime: Long)
}

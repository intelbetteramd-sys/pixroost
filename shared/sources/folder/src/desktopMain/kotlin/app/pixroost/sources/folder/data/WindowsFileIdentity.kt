package app.pixroost.sources.folder.data

import java.io.IOException
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemoryLayout.PathElement.groupElement
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.nio.file.AccessDeniedException
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.util.HexFormat

/** Windows BasicFileAttributes.fileKey is null; FILE_ID_INFO supplies a volume ID and the 128-bit file ID. */
internal object WindowsFileIdentity {
    private val linker = Linker.nativeLinker()
    private val symbols = SymbolLookup.libraryLookup("Kernel32.dll", Arena.global())
    private val stateLayout = Linker.Option.captureStateLayout()
    private val errorOffset = stateLayout.byteOffset(groupElement("GetLastError"))
    private val create = linker.downcallHandle(
        symbols.find("CreateFileW").orElseThrow(),
        FunctionDescriptor.of(
            ValueLayout.ADDRESS,
            ValueLayout.ADDRESS,
            ValueLayout.JAVA_INT,
            ValueLayout.JAVA_INT,
            ValueLayout.ADDRESS,
            ValueLayout.JAVA_INT,
            ValueLayout.JAVA_INT,
            ValueLayout.ADDRESS,
        ),
        Linker.Option.captureCallState("GetLastError"),
    )
    private val information = linker.downcallHandle(
        symbols.find("GetFileInformationByHandleEx").orElseThrow(),
        FunctionDescriptor.of(
            ValueLayout.JAVA_INT,
            ValueLayout.ADDRESS,
            ValueLayout.JAVA_INT,
            ValueLayout.ADDRESS,
            ValueLayout.JAVA_INT,
        ),
        Linker.Option.captureCallState("GetLastError"),
    )
    private val close = linker.downcallHandle(
        symbols.find("CloseHandle").orElseThrow(),
        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS),
    )

    fun read(path: Path): String? = readPath(path, null)

    fun archiveDirectory(path: Path, onCloud: () -> Unit): String? = readPath(path, onCloud)

    private fun readPath(path: Path, onCloud: (() -> Unit)?): String? = Arena.ofConfined().use { arena ->
        val text = path.toAbsolutePath().normalize().toString()
        val extended = when {
            text.startsWith("\\\\?\\") -> text
            text.startsWith("\\\\") -> "\\\\?\\UNC\\" + text.drop(2)
            else -> "\\\\?\\$text"
        }
        val wide = arena.allocate(
            (extended.length + 1) * WindowsFileIdentityConstants.WCHAR_SIZE,
            WindowsFileIdentityConstants.WCHAR_SIZE,
        )
        extended.forEachIndexed { index, char -> wide.setAtIndex(ValueLayout.JAVA_CHAR, index.toLong(), char) }
        wide.setAtIndex(ValueLayout.JAVA_CHAR, extended.length.toLong(), '\u0000')
        val state = arena.allocate(stateLayout)
        val handle = create.invokeWithArguments(
            state,
            wide,
            WindowsFileIdentityConstants.FILE_READ_ATTRIBUTES,
            WindowsFileIdentityConstants.SHARE_READ_WRITE_DELETE,
            MemorySegment.NULL,
            WindowsFileIdentityConstants.OPEN_EXISTING,
            WindowsFileIdentityConstants.OPEN_REPARSE_WITH_BACKUP_SEMANTICS,
            MemorySegment.NULL,
        ) as MemorySegment
        if (handle.address() == -1L || handle.address() == 0L) fail(state.get(ValueLayout.JAVA_INT, errorOffset))
        try {
            val attributes = basicInfo(handle, arena)?.attributes ?: return@use null
            if (onCloud != null && attributes and WindowsFileIdentityConstants.DIRECTORY == 0) throw IOException()
            if (attributes and WindowsFileIdentityConstants.REPARSE_POINT != 0) {
                if (onCloud == null || !cloudDirectory(handle, arena)) throw IOException()
                onCloud()
            }
            read(handle, arena)
        } finally {
            closeHandle(handle)
        }
    }

    private fun cloudDirectory(handle: MemorySegment, arena: Arena): Boolean {
        val buffer = arena.allocate(WindowsFileIdentityConstants.TAG_INFO_SIZE, WindowsFileIdentityConstants.ALIGNMENT)
        val state = arena.allocate(stateLayout)
        if (!query(handle, WindowsFileIdentityConstants.FILE_ATTRIBUTE_TAG_INFO, buffer, state)) return false
        val tag = buffer.get(ValueLayout.JAVA_INT, WindowsFileIdentityConstants.TAG_OFFSET).toUInt()
        return ArchiveDirectoryIdentity.cloudTag(tag)
    }

    fun closeHandle(handle: MemorySegment) {
        close.invokeWithArguments(handle)
    }

    fun basicInfo(handle: MemorySegment, arena: Arena): BasicInfo? {
        val basic = arena.allocate(
            WindowsFileIdentityConstants.FILE_BASIC_INFO_SIZE,
            WindowsFileIdentityConstants.ALIGNMENT,
        )
        val state = arena.allocate(stateLayout)
        if (!query(handle, WindowsFileIdentityConstants.FILE_BASIC_INFO, basic, state)) return null
        return BasicInfo(
            attributes = basic.get(ValueLayout.JAVA_INT, WindowsFileIdentityConstants.ATTRIBUTES_OFFSET),
            lastWriteTime = basic.get(ValueLayout.JAVA_LONG, WindowsFileIdentityConstants.LAST_WRITE_TIME_OFFSET),
        )
    }

    fun read(handle: MemorySegment, arena: Arena): String? {
        val identity = arena.allocate(
            WindowsFileIdentityConstants.FILE_ID_INFO_SIZE,
            WindowsFileIdentityConstants.ALIGNMENT,
        )
        val state = arena.allocate(stateLayout)
        if (!query(handle, WindowsFileIdentityConstants.FILE_ID_INFO, identity, state)) return null
        return "windows:" + HexFormat.of().formatHex(identity.toArray(ValueLayout.JAVA_BYTE))
    }

    private fun query(handle: MemorySegment, kind: Int, result: MemorySegment, state: MemorySegment): Boolean {
        val success = information.invokeWithArguments(state, handle, kind, result, result.byteSize().toInt()) as Int
        if (success == 0) {
            val error = state.get(ValueLayout.JAVA_INT, errorOffset)
            if (error == WindowsFileIdentityConstants.ERROR_INVALID_FUNCTION ||
                error == WindowsFileIdentityConstants.ERROR_NOT_SUPPORTED ||
                error == WindowsFileIdentityConstants.ERROR_INVALID_PARAMETER
            ) {
                return false
            }
            fail(error)
        }
        return true
    }

    fun fail(error: Int): Nothing {
        val failure = when (error) {
            WindowsFileIdentityConstants.ERROR_ACCESS_DENIED -> AccessDeniedException(null)

            WindowsFileIdentityConstants.ERROR_FILE_NOT_FOUND, WindowsFileIdentityConstants.ERROR_PATH_NOT_FOUND ->
                NoSuchFileException(null)

            else -> IOException()
        }
        throw failure
    }

    internal data class BasicInfo(val attributes: Int, val lastWriteTime: Long)
}

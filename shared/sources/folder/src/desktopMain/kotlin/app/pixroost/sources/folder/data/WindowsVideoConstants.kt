package app.pixroost.sources.folder.data

internal object WindowsVideoConstants {
    const val DRIVE_NAME_LENGTH = 2
    const val DEVICE_CHARS = 512
    const val FILE_TYPE_DISK = 1
    const val VOLUME_NAME_NONE = 0x4
    const val DIRECTORY = 0x10
    const val DEVICE = 0x40
    const val OFFLINE = 0x1000
    const val RECALL_ON_OPEN = 0x40000
    const val RECALL_ON_DATA_ACCESS = 0x400000
    const val EXCLUDED = WindowsFileIdentityConstants.REPARSE_POINT or DEVICE or OFFLINE or
        RECALL_ON_OPEN or RECALL_ON_DATA_ACCESS

    const val FILE_OPEN = 1
    const val FILE_READ_DATA = 1
    const val SYNCHRONIZE = 0x100000
    const val FILE_NON_DIRECTORY_FILE = 0x40
    const val FILE_COMPLETE_IF_OPLOCKED = 0x100
    const val FILE_OPEN_REPARSE_POINT = 0x200000
    const val FILE_OPEN_NO_RECALL = 0x400000
    const val OBJ_CASE_INSENSITIVE = 0x40
    const val OBJ_DONT_REPARSE = 0x1000

    // Native x64 layouts (byte offsets).
    const val UNICODE_STRING_SIZE = 16L
    const val MAX_LENGTH_OFFSET = 2L
    const val BUFFER_OFFSET = 8L
    const val OBJECT_ATTRIBUTES_SIZE = 48L
    const val ROOT_OFFSET = 8L
    const val NAME_OFFSET = 16L
    const val FLAGS_OFFSET = 24L
    const val IO_STATUS_BLOCK_SIZE = 16L
    const val OVERLAPPED_SIZE = 32L
    const val READ_OFFSET = 16L
    const val ERROR_HANDLE_EOF = 38
    const val ERROR_IO_PENDING = 997
}

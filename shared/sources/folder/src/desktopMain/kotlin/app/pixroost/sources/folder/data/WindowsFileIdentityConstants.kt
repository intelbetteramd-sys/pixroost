package app.pixroost.sources.folder.data

internal object WindowsFileIdentityConstants {
    const val FILE_READ_ATTRIBUTES = 0x80
    const val SHARE_READ_WRITE_DELETE = 7
    const val OPEN_EXISTING = 3
    const val OPEN_REPARSE_WITH_BACKUP_SEMANTICS = 0x02200000
    const val FILE_ID_INFO = 18
    const val FILE_ID_INFO_SIZE = 24L
    const val FILE_BASIC_INFO = 0
    const val FILE_BASIC_INFO_SIZE = 40L
    const val LAST_WRITE_TIME_OFFSET = 16L
    const val ATTRIBUTES_OFFSET = 32L
    const val REPARSE_POINT = 0x400
    const val DIRECTORY = 0x10
    const val FILE_ATTRIBUTE_TAG_INFO = 9
    const val TAG_INFO_SIZE = 8L
    const val TAG_OFFSET = 4L
    const val CLOUD_TAG = 0x9000001Au
    const val CLOUD_VARIANT = 0x0000F000u
    const val WCHAR_SIZE = 2L
    const val ALIGNMENT = 8L
    const val ERROR_INVALID_FUNCTION = 1
    const val ERROR_FILE_NOT_FOUND = 2
    const val ERROR_PATH_NOT_FOUND = 3
    const val ERROR_ACCESS_DENIED = 5
    const val ERROR_NOT_SUPPORTED = 50
    const val ERROR_INVALID_PARAMETER = 87
}

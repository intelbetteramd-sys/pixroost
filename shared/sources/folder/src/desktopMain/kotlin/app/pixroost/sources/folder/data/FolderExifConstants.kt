package app.pixroost.sources.folder.data

internal object FolderExifConstants {
    const val NORMAL = 1
    const val FLIP_HORIZONTAL = 2
    const val ROTATE_180 = 3
    const val FLIP_VERTICAL = 4
    const val TRANSPOSE = 5
    const val ROTATE_90 = 6
    const val TRANSVERSE = 7
    const val ROTATE_270 = 8
    const val ORIENTATION_TAG = 0x0112
    const val SHORT_TYPE = 3
    const val TIFF_HEADER_BYTES = 8
    const val LITTLE_ENDIAN = 0x4949
    const val BIG_ENDIAN = 0x4d4d
    const val TIFF_MAGIC = 42
    const val ENTRY_BYTES = 12
    const val TYPE_OFFSET = 2
    const val COUNT_OFFSET = 4
    const val VALUE_OFFSET = 8
    val EXIF_PREFIX = "Exif\u0000\u0000".encodeToByteArray()
}

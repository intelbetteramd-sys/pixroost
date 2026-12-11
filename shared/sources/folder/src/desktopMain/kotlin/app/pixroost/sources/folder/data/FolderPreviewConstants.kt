package app.pixroost.sources.folder.data

internal object FolderPreviewConstants {
    const val MAX_ORIGINAL_BYTES = 32L * 1024 * 1024
    const val MAX_IMAGE_SIDE_PX = 16_384
    const val MAX_IMAGE_PIXELS = 64L * 1024 * 1024
    const val MAX_VALIDATED_FILES = 1_024
    val EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "bmp", "tif", "tiff")
    val READERS = setOf("jpeg", "png", "gif", "bmp", "tiff")
}

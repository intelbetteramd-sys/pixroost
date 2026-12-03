package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.MediaType
import java.nio.file.LinkOption
import java.nio.file.OpenOption
import java.nio.file.StandardOpenOption

internal object NioFolderConstants {
    const val HASH_ALGORITHM = "SHA-256"
    const val HASH_BUFFER_BYTES = 64 * 1024
    const val TEMP_DIRECTORY_PROPERTY = "java.io.tmpdir"
    const val SNAPSHOT_PREFIX = "pixroost-original-"
    const val SNAPSHOT_SUFFIX = ".tmp"
    val READ_NOFOLLOW: Set<OpenOption> = setOf(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)
    val SNAPSHOT_OPTIONS: Set<OpenOption> = setOf(
        StandardOpenOption.READ,
        StandardOpenOption.WRITE,
        StandardOpenOption.DELETE_ON_CLOSE,
        LinkOption.NOFOLLOW_LINKS,
    )

    data class MediaFormat(val type: MediaType, val mimeType: String)

    val FORMATS = mapOf(
        "jpg" to MediaFormat(MediaType.PHOTO, "image/jpeg"),
        "jpeg" to MediaFormat(MediaType.PHOTO, "image/jpeg"),
        "png" to MediaFormat(MediaType.PHOTO, "image/png"),
        "gif" to MediaFormat(MediaType.PHOTO, "image/gif"),
        "webp" to MediaFormat(MediaType.PHOTO, "image/webp"),
        "bmp" to MediaFormat(MediaType.PHOTO, "image/bmp"),
        "tif" to MediaFormat(MediaType.PHOTO, "image/tiff"),
        "tiff" to MediaFormat(MediaType.PHOTO, "image/tiff"),
        "heic" to MediaFormat(MediaType.PHOTO, "image/heic"),
        "heif" to MediaFormat(MediaType.PHOTO, "image/heif"),
        "avif" to MediaFormat(MediaType.PHOTO, "image/avif"),
        "mp4" to MediaFormat(MediaType.VIDEO, "video/mp4"),
        "m4v" to MediaFormat(MediaType.VIDEO, "video/mp4"),
        "mov" to MediaFormat(MediaType.VIDEO, "video/quicktime"),
        "mkv" to MediaFormat(MediaType.VIDEO, "video/x-matroska"),
        "webm" to MediaFormat(MediaType.VIDEO, "video/webm"),
        "avi" to MediaFormat(MediaType.VIDEO, "video/x-msvideo"),
        "3gp" to MediaFormat(MediaType.VIDEO, "video/3gpp"),
        "mpeg" to MediaFormat(MediaType.VIDEO, "video/mpeg"),
        "mpg" to MediaFormat(MediaType.VIDEO, "video/mpeg"),
    )
}

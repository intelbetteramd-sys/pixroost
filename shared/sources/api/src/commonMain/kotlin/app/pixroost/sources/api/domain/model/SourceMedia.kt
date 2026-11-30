package app.pixroost.sources.api.domain.model

import kotlin.time.Instant

/**
 * Metadata of one physical source copy. Missing metadata stays null; it is not replaced by guessed values.
 * Reported hashes are provider metadata, never a locally verified keeper proof. A null [inSharedFolder]
 * means unknown and must be treated conservatively by cleanup. File names, keys and hashes are not log output.
 */
data class SourceMedia(
    val ref: RemoteRef,
    val type: MediaType,
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationMillis: Long? = null,
    val takenAt: Instant? = null,
    val modifiedAt: Instant? = null,
    val fileId: String? = null,
    val md5: String? = null,
    val sha256: String? = null,
    val providerHash: String? = null,
    val quality: MediaQuality = MediaQuality.UNKNOWN,
    val inSharedFolder: Boolean? = null,
) {
    init {
        require(sizeBytes == null || sizeBytes >= 0) { "Size must be non-negative" }
        require(durationMillis == null || durationMillis >= 0) { "Duration must be non-negative" }
        require(width == null || width > 0) { "Width must be positive" }
        require(height == null || height > 0) { "Height must be positive" }
    }

    override fun toString(): String = "SourceMedia(sourceId=${ref.sourceId}, type=$type)"
}

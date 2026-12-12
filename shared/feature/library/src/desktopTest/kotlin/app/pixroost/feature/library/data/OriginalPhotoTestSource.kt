package app.pixroost.feature.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.sources.api.domain.OriginalSource
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceQuota
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.previews.domain.PreviewSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.io.Buffer
import kotlinx.io.RawSource

internal class OriginalPhotoTestSource(private val encoded: ByteArray, private val trailingBytes: Long = 0) :
    PreviewSource,
    OriginalSource {
    override val id = 1L
    override val kind = SourceKind.LOCAL_FOLDER
    override val capabilities = setOf(Capability.READ)
    val pinned = RemoteRef(id, "original", "r1")
    val events = mutableListOf<String>()
    var validation: suspend (RemoteRef) -> AppResult<RemoteRef> = { AppResult.Success(it) }
    var readStarted: () -> Unit = {}
    var endOfInput: (Long) -> Unit = {}
    var readBytes = 0L
        private set
    var openingFailure: AppResult.Failure? = null

    override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = emptyFlow()

    override suspend fun quota(): AppResult<SourceQuota?> = AppResult.Success(null)

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): AppResult<ByteArray> =
        error("Original loading must never request a thumbnail")

    override suspend fun validatePreview(ref: RemoteRef): AppResult<RemoteRef> =
        error("Original loading must use validateOriginal")

    override suspend fun open(ref: RemoteRef): AppResult<RawSource> = error("Original loading must use openOriginal")

    override suspend fun validateOriginal(ref: RemoteRef, maxBytes: Long): AppResult<RemoteRef> {
        check(maxBytes == OriginalPhotoConstants.MAX_ENCODED_BYTES)
        events += "validate"
        return validation(ref)
    }

    override suspend fun openOriginal(ref: RemoteRef, maxBytes: Long): AppResult<RawSource> {
        check(maxBytes == OriginalPhotoConstants.MAX_ENCODED_BYTES)
        check(ref == pinned)
        events += "open"
        return openingFailure ?: AppResult.Success(object : RawSource {
            private val bytes = Buffer().apply { write(encoded) }
            private val padding = ByteArray(8192)
            private var remaining = trailingBytes

            override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
                readStarted()
                val count = if (bytes.size > 0) {
                    bytes.readAtMostTo(sink, byteCount)
                } else if (remaining > 0) {
                    val size = minOf(byteCount, remaining, padding.size.toLong()).toInt()
                    sink.write(padding, endIndex = size)
                    remaining -= size
                    size.toLong()
                } else {
                    endOfInput(byteCount)
                    -1L
                }
                if (count > 0) readBytes += count
                return count
            }

            override fun close() {
                events += "close"
            }
        })
    }
}

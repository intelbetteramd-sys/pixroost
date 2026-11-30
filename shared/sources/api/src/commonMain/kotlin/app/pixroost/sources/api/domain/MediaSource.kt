package app.pixroost.sources.api.domain

import app.pixroost.core.result.AppResult
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceQuota
import app.pixroost.sources.api.domain.model.SyncCursor
import kotlinx.coroutines.flow.Flow
import kotlinx.io.RawSource

/**
 * Read contract for one connected source. Providers own dispatching and translate expected opening/listing
 * errors into [AppResult]; coroutine cancellation always propagates. This interface grants no deletion rights.
 */
interface MediaSource {
    /** Stable local ID of the connected source, allocated before indexing starts. */
    val id: Long

    val kind: SourceKind

    /** Static supported features, including READ; current authorization is reported as an operation result. */
    val capabilities: Set<Capability>

    /**
     * Cold, finite and ordered scan. Null starts a FULL inventory; a cursor resumes or requests a DELTA.
     * Each collection is independent. A Failure is terminal; no pages follow a complete successful page.
     * Foreign, expired or unknown cursors fail with InvalidCursorError, requiring a new full scan.
     * Flow completion without a complete page is not successful synchronization.
     */
    fun changes(cursor: SyncCursor? = null): Flow<AppResult<ChangeBatch>>

    /** Unknown or unavailable quota is Success(null), including sources without the QUOTA capability. */
    suspend fun quota(): AppResult<SourceQuota?>

    /**
     * Encoded preview bounded by [sizePx], which must be positive. Without THUMBNAILS returns
     * UnsupportedOperationError; an unknown or foreign reference returns NotFoundError.
     */
    suspend fun thumbnail(ref: RemoteRef, sizePx: Int): AppResult<ByteArray>

    /**
     * Fresh original stream, never the whole file in a byte array. The caller owns and closes it in finally/use,
     * including after cancellation. Reads may block or throw I/O errors: consume on the I/O dispatcher and
     * handle them there. Unknown/foreign references return NotFoundError. Opening is cancellable.
     */
    suspend fun open(ref: RemoteRef): AppResult<RawSource>
}

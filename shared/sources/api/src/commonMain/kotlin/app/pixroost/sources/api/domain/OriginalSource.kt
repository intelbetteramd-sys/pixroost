package app.pixroost.sources.api.domain

import app.pixroost.core.result.AppResult
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.io.RawSource

/** Optional bounded, read-only path for photo viewing, without temporary copies of the original. */
interface OriginalSource : MediaSource {
    /** Rechecks live access and the pinned revision without using a thumbnail's cached fingerprint. */
    suspend fun validateOriginal(ref: RemoteRef, maxBytes: Long): AppResult<RemoteRef>

    /**
     * Caller owns and closes the stream, consumes it on I/O and reads through EOF before publishing pixels.
     * Providers may reject changed contents at EOF. [maxBytes] bounds preparatory work as well as reading;
     * providers without a known size rely on the caller's bounded reader, which may probe one byte for EOF.
     * Never creates an original snapshot.
     */
    suspend fun openOriginal(ref: RemoteRef, maxBytes: Long): AppResult<RawSource>
}

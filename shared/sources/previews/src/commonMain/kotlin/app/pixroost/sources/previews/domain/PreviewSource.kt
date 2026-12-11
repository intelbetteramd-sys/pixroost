package app.pixroost.sources.previews.domain

import app.pixroost.core.result.AppResult
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.RemoteRef

/** A source of bounded PNG previews with live access and revision validation. */
interface PreviewSource : MediaSource {
    /** Checks access and identity without producing a preview. An unpinned reference resolves to the current one. */
    suspend fun validatePreview(ref: RemoteRef): AppResult<RemoteRef>
}

package app.pixroost.sources.previews.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.previews.domain.PreviewLoadException
import app.pixroost.sources.previews.domain.PreviewSource
import app.pixroost.sources.previews.domain.PreviewSourceResolver

/** Live source and revision checks shared by delivery and disk publication. */
internal class PreviewAccess(private val resolver: PreviewSourceResolver) {
    suspend fun resolve(ref: RemoteRef): PreviewSource =
        resolver.resolve(ref.sourceId)?.takeIf { it.id == ref.sourceId }
            ?: throw PreviewLoadException(NotFoundError())

    suspend fun validate(source: PreviewSource, ref: RemoteRef): RemoteRef {
        requireConnected(source, ref.sourceId)
        val current = when (val result = source.validatePreview(ref)) {
            is AppResult.Success -> result.value
            is AppResult.Failure -> throw PreviewLoadException(result.error)
        }
        if (!matches(ref, current)) throw PreviewLoadException(NotFoundError())
        requireConnected(source, ref.sourceId)
        return current
    }

    private suspend fun requireConnected(source: PreviewSource, sourceId: Long) {
        if (resolver.resolve(sourceId) !== source) throw PreviewLoadException(NotFoundError())
    }

    private fun matches(requested: RemoteRef, current: RemoteRef): Boolean {
        val sameItem = current.sourceId == requested.sourceId && current.key == requested.key
        val sameRevision = requested.revision == null || current.revision == requested.revision
        return sameItem && sameRevision
    }
}

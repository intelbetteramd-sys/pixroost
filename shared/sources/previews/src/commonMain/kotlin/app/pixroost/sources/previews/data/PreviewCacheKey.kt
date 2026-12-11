package app.pixroost.sources.previews.data

import app.pixroost.sources.previews.domain.PreviewRequest

internal object PreviewCacheKey {
    fun of(request: PreviewRequest): String? {
        val ref = request.ref
        val revision = ref.revision ?: return null
        val item = "${ref.sourceId}:${ref.key.length}:${ref.key}"
        return "png-v1:$item:${revision.length}:$revision:${request.boundedSizePx}"
    }
}

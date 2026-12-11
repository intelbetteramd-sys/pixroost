package app.pixroost.sources.previews.domain

import app.pixroost.sources.api.domain.model.RemoteRef

/** Coil request data. The positive square bound is clamped to [PreviewConstants.MAX_SIDE_PX]. */
data class PreviewRequest(val ref: RemoteRef, val sizePx: Int) {
    init {
        require(sizePx > 0) { "Preview size must be positive" }
    }

    internal val boundedSizePx: Int get() = sizePx.coerceAtMost(PreviewConstants.MAX_SIDE_PX)
}

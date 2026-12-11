package app.pixroost.sources.previews.data

import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.previews.domain.PreviewSource

internal class ResolvedPreview(val source: PreviewSource, val ref: RemoteRef, val sizePx: Int, val cacheKey: String?)

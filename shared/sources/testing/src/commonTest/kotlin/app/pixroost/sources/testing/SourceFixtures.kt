package app.pixroost.sources.testing

import app.pixroost.core.result.AppResult
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode

internal object SourceFixtures {
    const val SOURCE_ID = 1L
    val FIRST = RemoteRef(SOURCE_ID, "first", revision = "v1")
    val SECOND = RemoteRef(SOURCE_ID, "second", revision = "v1")
    val PAGE_CURSOR = SyncCursor(SOURCE_ID, "next-page")
    val DELTA_CURSOR = SyncCursor(SOURCE_ID, "delta-base")
    val NEXT_DELTA_CURSOR = SyncCursor(SOURCE_ID, "next-delta")

    fun fullPage(complete: Boolean): ChangeBatch = ChangeBatch(
        sourceId = SOURCE_ID,
        mode = SyncMode.FULL,
        upserts = listOf(SourceMedia(if (complete) SECOND else FIRST, MediaType.PHOTO)),
        removed = emptyList(),
        nextCursor = if (complete) DELTA_CURSOR else PAGE_CURSOR,
        isComplete = complete,
    )

    fun <T> value(result: AppResult<T>): T = when (result) {
        is AppResult.Success -> result.value
        is AppResult.Failure -> error("Expected success, got ${result.error}")
    }
}

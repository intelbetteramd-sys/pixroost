package app.pixroost.sources.api.domain

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlin.test.Test
import kotlin.test.assertFalse

class SourcePrivacyTest {
    @Test
    fun `logging a result never exposes filenames keys hashes cursor tokens or error causes`() {
        val privateValue = "private-source-value"
        val ref = RemoteRef(1, "/$privateValue/photo.jpg", revision = privateValue)
        val cursor = SyncCursor(1, "https://cloud.example/delta?token=$privateValue")
        val media = SourceMedia(ref, MediaType.PHOTO, fileName = privateValue, sha256 = privateValue)
        val batch = ChangeBatch(1, SyncMode.FULL, listOf(media), emptyList(), cursor, isComplete = true)
        val cause = IllegalStateException(privateValue)
        val loggedValues = listOf(
            ref,
            cursor,
            media,
            AppResult.Success(batch),
            AppResult.Failure(InvalidCursorError(cause)),
            AppResult.Failure(UnsupportedOperationError(cause)),
        )

        for (value in loggedValues) {
            assertFalse(value.toString().contains(privateValue), value::class.simpleName)
        }
    }
}

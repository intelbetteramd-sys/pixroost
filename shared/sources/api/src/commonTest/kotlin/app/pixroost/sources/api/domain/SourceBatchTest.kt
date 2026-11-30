package app.pixroost.sources.api.domain

import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlin.test.Test
import kotlin.test.assertFailsWith

class SourceBatchTest {
    @Test
    fun `a page cannot mix items removals or a cursor from another connected account`() {
        val foreign = RemoteRef(2, "same-key")
        assertFailsWith<IllegalArgumentException> {
            ChangeBatch(1, SyncMode.FULL, listOf(SourceMedia(foreign, MediaType.PHOTO)), emptyList(), null, true)
        }
        assertFailsWith<IllegalArgumentException> {
            ChangeBatch(1, SyncMode.DELTA, emptyList(), listOf(foreign), null, true)
        }
        assertFailsWith<IllegalArgumentException> {
            ChangeBatch(1, SyncMode.DELTA, emptyList(), emptyList(), SyncCursor(2, "same-token"), true)
        }
    }

    @Test
    fun `an inventory page cannot encode inferred removals or an unresumable intermediate checkpoint`() {
        assertFailsWith<IllegalArgumentException> {
            ChangeBatch(1, SyncMode.FULL, emptyList(), listOf(RemoteRef(1, "unseen")), null, true)
        }
        assertFailsWith<IllegalArgumentException> {
            ChangeBatch(1, SyncMode.FULL, emptyList(), emptyList(), null, false)
        }
    }
}

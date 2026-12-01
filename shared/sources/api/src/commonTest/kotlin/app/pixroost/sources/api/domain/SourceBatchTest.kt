package app.pixroost.sources.api.domain

import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class SourceBatchTest {
    @Test
    fun `limited inventory preserves coverage when copied and cannot encode removals`() {
        val batch = ChangeBatch(
            1,
            SyncMode.FULL,
            emptyList(),
            emptyList(),
            null,
            true,
            coverage = InventoryCoverage.ACCESSIBLE_ONLY,
        )
        assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, batch.copy().coverage)
        assertFailsWith<IllegalArgumentException> {
            batch.copy(mode = SyncMode.DELTA, removed = listOf(RemoteRef(1, "hidden")))
        }
    }

    @Test
    fun `changing constructor lists cannot invalidate a published batch`() {
        val media = SourceMedia(RemoteRef(1, "first"), MediaType.PHOTO)
        val items = mutableListOf(media)
        val removed = mutableListOf<RemoteRef>()
        val batch = ChangeBatch(1, SyncMode.FULL, items, removed, null, true)
        items.clear()
        removed.add(RemoteRef(2, "foreign"))

        assertEquals(listOf(media), batch.upserts)
        assertEquals(emptyList(), batch.removed)
        assertFalse(batch.upserts is MutableList<*>)
        assertFalse(batch.removed is MutableList<*>)
        assertEquals(batch, batch.copy())
        assertEquals(batch.hashCode(), batch.copy().hashCode())
    }

    @Test
    fun `copy snapshots new lists and validates its namespace`() {
        val batch = ChangeBatch(1, SyncMode.DELTA, emptyList(), emptyList(), null, true)
        val removals = mutableListOf(RemoteRef(1, "gone"))
        val copy = batch.copy(removed = removals)
        removals.clear()

        assertEquals(listOf(RemoteRef(1, "gone")), copy.removed)
        assertFailsWith<IllegalArgumentException> { copy.copy(sourceId = 2) }
    }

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

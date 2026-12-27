package app.pixroost.library.data

import app.pixroost.library.domain.LibraryConstants
import app.pixroost.sources.api.domain.model.MediaType
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class LibraryBatchInsertTest {
    private val fixture = LibraryFixture()

    @AfterTest
    fun close() = fixture.close()

    @Test
    fun `a single matching hash in the next otherwise unique chunk reuses its asset`() = runTest {
        val id = fixture.connect()
        val size = LibraryConstants.WRITE_BATCH_SIZE
        val rows = List(size * 2) { index ->
            val number = if (index == size + 1) 15 else index
            val hash = number.toString(16).padStart(64, '0')
            fixture.media(id, "key-$index").copy(sha256 = if (index > size) hash.uppercase() else hash)
        }
        fixture.full(id, *rows.toTypedArray())
        val original = fixture.copy(id, "key-15")
        val duplicate = fixture.copy(id, "key-${size + 1}")
        assertEquals(original.assetId, duplicate.assetId)
        assertNotEquals(original.id, duplicate.id)
        assertEquals(2, fixture.database.instanceDao().getByAsset(original.assetId).size)
        assertNotEquals(original.assetId, fixture.copy(id, "key-$size").assetId)
    }

    @Test
    fun `new chunks reconcile equal hashes within and across boundaries without transferring verification`() = runTest {
        val id = fixture.connect()
        val size = LibraryConstants.WRITE_BATCH_SIZE
        val rows = List(size + 4) {
            fixture.media(id, "key-$it").copy(sha256 = it.toString(16).padStart(64, '0'))
        }.toMutableList()
        val hash = checkNotNull(rows[19].sha256)
        rows[size] = rows[size].copy(sha256 = hash.uppercase())
        rows[size + 1] = rows[size + 1].copy(sha256 = hash, type = MediaType.VIDEO)
        rows[size + 2] = rows[size + 2].copy(sha256 = "ab".repeat(32))
        rows[size + 3] = rows[size + 3].copy(sha256 = "AB".repeat(32))
        fixture.full(id, *rows.toTypedArray())
        val original = fixture.copy(id, "key-19")
        assertEquals(original.assetId, fixture.copy(id, "key-$size").assetId)
        assertNotEquals(original.assetId, fixture.copy(id, "key-${size + 1}").assetId)
        assertEquals(fixture.copy(id, "key-${size + 2}").assetId, fixture.copy(id, "key-${size + 3}").assetId)
        assertNull(original.verifiedAt)
        assertEquals(original.id, fixture.database.assetDao().getById(original.assetId)?.bestInstanceId)
        val count = fixture.database.instanceDao().countBySource(id)
        fixture.full(id, *rows.toTypedArray())
        assertEquals(count, fixture.database.instanceDao().countBySource(id))
        assertEquals(original.id, fixture.copy(id, "key-19").id)
    }
}

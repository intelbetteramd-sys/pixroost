package app.pixroost.database

import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.SourceStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AssetDaoTest {
    private val temporary = TemporaryDatabase()
    private val database = temporary.database
    private val dao = database.assetDao()
    private val feed = database.assetFeedDao()

    @AfterTest
    fun tearDown() = temporary.close()

    @Test
    fun feedIsNewestFirstAndUndatedLast() = runTest {
        val sourceId = database.sourceDao().insert(source())
        val old = insertVisible(sourceId, takenAt = 100)
        val undated = insertVisible(sourceId, takenAt = null)
        val new = insertVisible(sourceId, takenAt = 300)

        val page = feed.getFeedPage(limit = 10)

        assertEquals(listOf(new, old, undated), page.map { it.id })
    }

    @Test
    fun feedContinuesAcrossTiesAndNullsAfterAnInsertion() = runTest {
        val sourceId = database.sourceDao().insert(source())
        val unknown = List(3) { insertVisible(sourceId, takenAt = null) }
        val tied = List(3) { insertVisible(sourceId, takenAt = 100) }

        val first = feed.getFeedPage(limit = 2)
        insertVisible(sourceId, takenAt = 200)
        val second = first.last().let {
            feed.getSameDateFeedPageAfter(limit = 2, afterTakenAt = checkNotNull(it.takenAt), afterId = it.id)
        }
        val third = feed.getUndatedFeedPage(limit = 2)
        val fourth = feed.getUndatedFeedPageAfter(limit = 2, afterId = third.last().id)

        assertEquals(listOf(2, 1, 2, 1), listOf(first.size, second.size, third.size, fourth.size))
        assertEquals(tied.reversed() + unknown.reversed(), (first + second + third + fourth).map { it.id })
    }

    @Test
    fun feedRequiresAPresentCopyInAnEnabledSource() = runTest {
        val sourceId = database.sourceDao().insert(source())
        val disabledId = database.sourceDao().insert(source().copy(status = SourceStatus.DISABLED))
        val visible = insertVisible(sourceId, takenAt = null)
        insertVisible(disabledId, takenAt = 400)
        dao.insert(asset(takenAt = 300))
        for (state in listOf(InstanceState.MISSING, InstanceState.TRASHED)) {
            val id = dao.insert(asset(takenAt = 200))
            database.instanceDao().insert(instance(id, sourceId, remoteKey = state.name).copy(state = state))
        }

        assertEquals(listOf(visible), feed.getFeedPage(limit = 10).map { it.id })
    }

    @Test
    fun assetsWithoutPhashAreQueuedUntilHashed() = runTest {
        val id = dao.insert(asset())
        assertEquals(listOf(id), dao.getWithoutPhash(limit = 10).map { it.id })
        dao.setPhash(id, phash = -1L, isBlank = true)
        assertEquals(emptyList(), dao.getWithoutPhash(limit = 10))
        assertEquals(true, dao.getById(id)?.isBlank)
        assertEquals(-1L, dao.getById(id)?.phash)
    }

    @Test
    fun countFollowsInserts() = runTest {
        dao.insert(asset())
        dao.insert(asset())
        assertEquals(2, dao.observeCount().first())
    }

    private suspend fun insertVisible(sourceId: Long, takenAt: Long?): Long {
        val assetId = dao.insert(asset(takenAt))
        database.instanceDao().insert(instance(assetId, sourceId, remoteKey = "copy-$assetId"))
        return assetId
    }
}

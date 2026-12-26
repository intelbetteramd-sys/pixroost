package app.pixroost.database

import app.pixroost.database.model.SourceStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SourceDaoTest {
    private val temporary = TemporaryDatabase()
    private val dao = temporary.database.sourceDao()

    @AfterTest
    fun tearDown() = temporary.close()

    @Test
    fun insertedSourceIsReadBackWithDefaults() = runTest {
        val id = dao.insert(source(title = "Dropbox"))

        val stored = dao.getById(id)

        assertEquals("Dropbox", stored?.title)
        assertEquals("{}", stored?.configJson)
        assertEquals(false, stored?.isTrusted)
    }

    @Test
    fun syncTransitionsOnlyChangeStatusAndRespectDisable() = runTest {
        val id = dao.insert(source().copy(status = SourceStatus.ERROR))
        val initial = checkNotNull(dao.getById(id))
        assertEquals(1, dao.beginSync(id))
        val syncing = initial.copy(status = SourceStatus.SYNCING)
        assertEquals(syncing, dao.getById(id))

        val updated = syncing.copy(configJson = """{"receipt":true}""", syncCursor = "latest", lastSyncAt = 1L)
        dao.update(updated)
        dao.finishSyncStatus(id, SourceStatus.OK)
        assertEquals(updated.copy(status = SourceStatus.OK), dao.getById(id))

        assertEquals(1, dao.beginSync(id))
        val disabled = updated.copy(status = SourceStatus.DISABLED)
        dao.update(disabled)
        dao.finishSyncStatus(id, SourceStatus.ERROR)
        assertEquals(0, dao.beginSync(id))
        assertEquals(disabled, dao.getById(id))
    }

    @Test
    fun recoveryOnlyChangesInterruptedSources() = runTest {
        for (status in SourceStatus.entries) {
            dao.insert(source().copy(status = status, syncCursor = "saved", lastSyncAt = 1L))
        }
        val expected = dao.getAll().map {
            if (it.status == SourceStatus.SYNCING) it.copy(status = SourceStatus.ERROR) else it
        }

        dao.recoverInterruptedSyncs()
        dao.recoverInterruptedSyncs()

        assertEquals(expected, dao.getAll())
    }

    @Test
    fun deletedSourceIsGone() = runTest {
        val id = dao.insert(source())

        dao.delete(checkNotNull(dao.getById(id)))

        assertNull(dao.getById(id))
    }

    @Test
    fun observedListFollowsInserts() = runTest {
        dao.insert(source(title = "A"))
        val both = async { dao.observeAll().first { it.size == 2 } }

        dao.insert(source(title = "B"))

        assertEquals(listOf("A", "B"), both.await().map { it.title })
    }
}

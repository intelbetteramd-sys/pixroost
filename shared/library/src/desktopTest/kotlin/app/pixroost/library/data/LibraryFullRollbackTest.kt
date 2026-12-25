package app.pixroost.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.database.model.InstanceState
import app.pixroost.sources.api.domain.model.SyncCursor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class LibraryFullRollbackTest {
    private val fixture = LibraryFixture()

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `failed later full page rolls back both upserts and retains earlier pages`() = runTest {
        val source = fixture.connect()
        val known = fixture.media(source, "known")
        val stored = SyncCursor(source, "old-checkpoint")
        fixture.full(source, known, cursor = stored)
        val knownBefore = fixture.copy(source, "known")
        val sourceBefore = assertNotNull(fixture.database.sourceDao().getById(source))
        val prior = fixture.media(source, "prior-page")
        val accepted = fixture.media(source, "accepted")
        val rejected = fixture.media(source, "rejected")
        val final = SyncCursor(source, "new-final")
        val pages = listOf(
            fixture.batch(source, listOf(known, prior), SyncCursor(source, "partial"), complete = false),
            fixture.batch(source, listOf(accepted, rejected), final),
        )
        fixture.execute(
            """
            CREATE TRIGGER reject_full_page_insert BEFORE INSERT ON instance
            WHEN NEW.remote_key = 'rejected'
            BEGIN SELECT RAISE(ABORT, 'fixture rejection'); END
            """.trimIndent(),
        )

        val result = fixture.library.synchronize(fixture.fake(source, stored to pages))

        assertIs<AppResult.Failure>(result)
        assertEquals(knownBefore, fixture.copy(source, "known"))
        val priorCopy = fixture.copy(source, "prior-page")
        assertEquals(InstanceState.PRESENT, priorCopy.state)
        assertFalse(priorCopy.isAccessible)
        assertEquals(listOf("known"), fixture.keys())
        assertNull(fixture.database.instanceDao().findBySourceAndKey(source, "accepted"))
        assertNull(fixture.database.instanceDao().findBySourceAndKey(source, "rejected"))
        assertEquals(2, fixture.database.instanceDao().countBySource(source))
        assertEquals(2, fixture.database.assetDao().observeCount().first())
        val afterFailure = assertNotNull(fixture.database.sourceDao().getById(source))
        // The committed first FULL page clears the old checkpoint before the later page fails.
        assertNull(afterFailure.syncCursor)
        assertEquals(sourceBefore.lastSyncAt, afterFailure.lastSyncAt)

        fixture.execute("DROP TRIGGER reject_full_page_insert")
        assertIs<AppResult.Success<Unit>>(fixture.library.synchronize(fixture.fake(source, null to pages)))

        assertEquals(knownBefore.id, fixture.copy(source, "known").id)
        assertEquals(priorCopy.id, fixture.copy(source, "prior-page").id)
        assertEquals(setOf("known", "prior-page", "accepted", "rejected"), fixture.keys().toSet())
        assertEquals(4, fixture.database.instanceDao().countBySource(source))
        assertEquals(4, fixture.database.assetDao().observeCount().first())
        assertEquals(final.value, fixture.database.sourceDao().getById(source)?.syncCursor)
    }

    @Test
    fun `failed full checkpoint rolls back absence best copy and last sync time`() = runTest {
        val source = fixture.connect()
        val known = fixture.media(source, "known")
        val retained = fixture.media(source, "retained")
        val stored = SyncCursor(source, "old-checkpoint")
        fixture.full(source, known, retained, cursor = stored)
        val knownBefore = fixture.copy(source, "known")
        val retainedBefore = fixture.copy(source, "retained")
        val bestBefore = assertNotNull(fixture.database.assetDao().getById(knownBefore.assetId)).bestInstanceId
        assertEquals(knownBefore.id, bestBefore)
        val sourceBefore = assertNotNull(fixture.database.sourceDao().getById(source))
        assertEquals(fixture.now.toEpochMilliseconds(), sourceBefore.lastSyncAt)
        val scanTime = Instant.fromEpochMilliseconds(99)
        val library = LibraryRepository(
            fixture.database,
            object : Clock {
                override fun now(): Instant = scanTime
            },
        )
        val final = SyncCursor(source, "new-final")
        val pages = listOf(fixture.batch(source, listOf(retained), final))
        fixture.execute(
            """
            CREATE TRIGGER reject_full_checkpoint BEFORE UPDATE OF last_sync_at ON source
            WHEN NEW.sync_cursor = 'new-final'
            BEGIN SELECT RAISE(ABORT, 'fixture rejection'); END
            """.trimIndent(),
        )

        val result = library.synchronize(fixture.fake(source, stored to pages))

        assertIs<AppResult.Failure>(result)
        assertEquals(InstanceState.PRESENT, fixture.copy(source, "known").state)
        assertEquals(knownBefore, fixture.copy(source, "known"))
        assertEquals(bestBefore, fixture.database.assetDao().getById(knownBefore.assetId)?.bestInstanceId)
        val afterFailure = assertNotNull(fixture.database.sourceDao().getById(source))
        // FULL page data and its safe checkpoint clear were committed before final reconciliation.
        assertNull(afterFailure.syncCursor)
        assertEquals(sourceBefore.lastSyncAt, afterFailure.lastSyncAt)
        assertEquals(scanTime.toEpochMilliseconds(), fixture.copy(source, "retained").lastSeenAt)

        fixture.execute("DROP TRIGGER reject_full_checkpoint")
        assertIs<AppResult.Success<Unit>>(library.synchronize(fixture.fake(source, null to pages)))

        assertEquals(InstanceState.MISSING, fixture.copy(source, "known").state)
        assertFalse(fixture.copy(source, "known").isAccessible)
        assertNull(fixture.database.assetDao().getById(knownBefore.assetId)?.bestInstanceId)
        assertEquals(knownBefore.id, fixture.copy(source, "known").id)
        assertEquals(retainedBefore.id, fixture.copy(source, "retained").id)
        assertEquals(listOf("retained"), fixture.keys())
        assertEquals(2, fixture.database.instanceDao().countBySource(source))
        assertEquals(2, fixture.database.assetDao().observeCount().first())
        val afterRetry = assertNotNull(fixture.database.sourceDao().getById(source))
        assertEquals(final.value, afterRetry.syncCursor)
        assertEquals(scanTime.toEpochMilliseconds(), afterRetry.lastSyncAt)
    }
}

package app.pixroost.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.database.model.InstanceState
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibrarySyncSafetyTest {
    private val fixture = LibraryFixture()

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `revoked failed incomplete or empty streams cannot establish absence`() = runTest {
        val source = fixture.connect()
        val known = fixture.media(source, "known")
        fixture.full(source, known)
        val new = fixture.media(source, "new")
        val partial = fixture.batch(source, listOf(new), SyncCursor(source, "partial"), complete = false)
        val denied = AppResult.Failure(PermissionDeniedError())
        val scripts = listOf(emptyList(), listOf(partial), listOf(partial, denied))

        for (pages in scripts) {
            val result = fixture.library.synchronize(fixture.fake(source, null to pages))
            assertIs<AppResult.Failure>(result)
            if (pages.lastOrNull() == denied) assertEquals(denied, result)
            assertEquals(InstanceState.PRESENT, fixture.copy(source, "known").state)
            assertNull(fixture.database.sourceDao().getById(source)?.syncCursor)
        }
        assertEquals(listOf("known"), fixture.keys())
        assertFalse(fixture.copy(source, "new").isAccessible)
    }

    @Test
    fun `limited earlier full page updates visibility without establishing absence or checkpoint`() = runTest {
        val source = fixture.connect()
        val other = fixture.connect()
        fixture.full(source, fixture.media(source, "known"))
        fixture.full(other, fixture.media(other, "other"))
        val pages = listOf(
            fixture.batch(
                source,
                listOf(fixture.media(source, "visible")),
                SyncCursor(source, "partial"),
                complete = false,
                coverage = InventoryCoverage.ACCESSIBLE_ONLY,
            ),
            fixture.batch(source, emptyList(), SyncCursor(source, "would-be-final")),
        )

        assertIs<AppResult.Success<Unit>>(fixture.library.synchronize(fixture.fake(source, null to pages)))
        assertNull(fixture.database.sourceDao().getById(source)?.syncCursor)
        assertEquals(setOf("visible", "other"), fixture.keys().toSet())
        assertEquals(InstanceState.PRESENT, fixture.copy(source, "known").state)
        assertFalse(fixture.copy(source, "known").isAccessible)

        fixture.full(source)
        assertEquals(InstanceState.MISSING, fixture.copy(source, "known").state)
        assertEquals(listOf("other"), fixture.keys())
    }

    @Test
    fun `cancellation after a terminal packet still cannot reconcile a full scan`() = runTest {
        val source = fixture.connect()
        val known = fixture.media(source, "known")
        fixture.full(source, known)
        val finalPageApplied = CompletableDeferred<Unit>()
        val final = fixture.batch(source, emptyList(), SyncCursor(source, "final"))
        val connector = object : MediaSource by fixture.fake(source) {
            override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
                emit(final)
                finalPageApplied.complete(Unit)
                awaitCancellation()
            }
        }

        val scan = launch { fixture.library.synchronize(connector) }
        finalPageApplied.await()
        scan.cancelAndJoin()

        assertTrue(scan.isCancelled)
        assertEquals(InstanceState.PRESENT, fixture.copy(source, "known").state)
        assertNull(fixture.database.sourceDao().getById(source)?.syncCursor)
    }

    @Test
    fun `invalid persisted cursor restarts one full scan and partial full restarts from null`() = runTest {
        val source = fixture.connect()
        val old = fixture.media(source, "old")
        val updated = fixture.media(source, "updated")
        val expired = SyncCursor(source, "expired")
        fixture.full(source, old, cursor = expired)
        fixture.reopen()
        val invalid = AppResult.Failure(InvalidCursorError())
        val intermediate = fixture.batch(source, listOf(updated), SyncCursor(source, "partial"), complete = false)
        val connector = fixture.fake(source, expired to listOf(invalid), null to listOf(intermediate))

        assertIs<AppResult.Failure>(fixture.library.synchronize(connector))
        assertEquals(listOf("old"), fixture.keys())
        assertFalse(fixture.copy(source, "updated").isAccessible)
        assertNull(fixture.database.sourceDao().getById(source)?.syncCursor)

        fixture.reopen()
        val final = SyncCursor(source, "final")
        fixture.full(source, updated, cursor = final)
        assertEquals(listOf("updated"), fixture.keys())
        assertEquals(final.value, fixture.database.sourceDao().getById(source)?.syncCursor)
    }

    @Test
    fun `invalid cursor on restart is returned without a third collection`() = runTest {
        val source = fixture.connect()
        val cursor = SyncCursor(source, "expired")
        fixture.full(source, fixture.media(source, "original"), cursor = cursor)
        val requests = mutableListOf<SyncCursor?>()
        val invalid = AppResult.Failure(InvalidCursorError())
        val connector = object : MediaSource by fixture.fake(source) {
            override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
                requests.add(cursor)
                emit(invalid)
            }
        }

        assertEquals(invalid, fixture.library.synchronize(connector))
        assertEquals(listOf(cursor, null), requests)
        assertEquals(listOf("original"), fixture.keys())
    }

    @Test
    fun `failed delta stream and failed delta write retain the same indexed data and checkpoint`() = runTest {
        val source = fixture.connect()
        val old = fixture.media(source, "old")
        val addition = fixture.media(source, "addition")
        val stored = SyncCursor(source, "base")
        fixture.full(source, old, cursor = stored)
        val first = fixture.batch(
            source,
            listOf(addition),
            SyncCursor(source, "partial"),
            complete = false,
            mode = SyncMode.DELTA,
            removed = listOf(old.ref),
        )
        val revoked = AppResult.Failure(PermissionDeniedError())
        assertEquals(revoked, fixture.library.synchronize(fixture.fake(source, stored to listOf(first, revoked))))
        assertEquals(listOf("old"), fixture.keys())

        fixture.execute(
            """
            CREATE TRIGGER reject_test_insert BEFORE INSERT ON instance
            WHEN NEW.remote_key = 'reject'
            BEGIN SELECT RAISE(ABORT, 'fixture rejection'); END
            """.trimIndent(),
        )
        val reject = fixture.batch(
            source,
            listOf(fixture.media(source, "reject")),
            SyncCursor(source, "next"),
            mode = SyncMode.DELTA,
        )
        assertIs<AppResult.Failure>(fixture.library.synchronize(fixture.fake(source, stored to listOf(first, reject))))
        assertEquals(listOf("old"), fixture.keys())
        assertEquals(stored.value, fixture.database.sourceDao().getById(source)?.syncCursor)
    }

    @Test
    fun `calls on one repository finish collecting in sequence`() = runTest {
        val source = fixture.connect()
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val first = object : MediaSource by fixture.fake(source) {
            override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
                firstStarted.complete(Unit)
                releaseFirst.await()
                emit(fixture.batch(source, listOf(fixture.media(source, "first"))))
            }
        }
        val second = object : MediaSource by fixture.fake(source) {
            override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
                secondStarted.complete(Unit)
                emit(fixture.batch(source, listOf(fixture.media(source, "second"))))
            }
        }

        val firstResult = async { fixture.library.synchronize(first) }
        firstStarted.await()
        val secondResult = async(start = CoroutineStart.UNDISPATCHED) { fixture.library.synchronize(second) }
        assertFalse(secondStarted.isCompleted)
        releaseFirst.complete(Unit)

        assertIs<AppResult.Success<Unit>>(firstResult.await())
        assertIs<AppResult.Success<Unit>>(secondResult.await())
        assertEquals(listOf("second"), fixture.keys())
    }
}

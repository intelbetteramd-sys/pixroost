package app.pixroost.sources.testing

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.NetworkError
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FakeMediaSourceSyncTest {
    @Test
    fun `an unconfigured fake starts with a complete empty inventory`() = runTest {
        val source = FakeMediaSource(1, SourceKind.LOCAL_FOLDER)
        val batch = SourceFixtures.value(source.changes().toList().single())

        assertEquals(SyncMode.FULL, batch.mode)
        assertTrue(batch.isComplete)
        assertTrue(batch.upserts.isEmpty())
        assertTrue(batch.removed.isEmpty())
    }

    @Test
    fun `a resumed script cannot switch synchronization mode before completion`() {
        val first = SourceFixtures.fullPage(complete = false)
        val last = SourceFixtures.fullPage(complete = true).copy(mode = SyncMode.DELTA)
        assertFailsWith<IllegalArgumentException> {
            FakeMediaSource(
                1,
                SourceKind.LOCAL_FOLDER,
                setOf(Capability.READ, Capability.DELTA),
                FakeMediaSource.Seed(
                    scans = mapOf(
                        SourceFixtures.PAGE_CURSOR to listOf(AppResult.Success(first), AppResult.Success(last)),
                    ),
                ),
            )
        }
    }

    @Test
    fun `a mode change beyond completion or failure is unreachable and ignored`() = runTest {
        val last = SourceFixtures.fullPage(complete = true)
        val unreachable = last.copy(mode = SyncMode.DELTA)
        assertEquals(
            listOf(AppResult.Success(last)),
            sourceWith(listOf(AppResult.Success(last), AppResult.Success(unreachable))).changes().toList(),
        )
        val failure = AppResult.Failure(NetworkError())
        assertEquals(listOf(failure), sourceWith(listOf(failure, AppResult.Success(unreachable))).changes().toList())
    }

    @Test
    fun `full scan has ordered pages and resumption reads only its remaining page`() = runTest {
        val first = SourceFixtures.fullPage(complete = false)
        val last = SourceFixtures.fullPage(complete = true)
        val delta = ChangeBatch(
            SourceFixtures.SOURCE_ID,
            SyncMode.DELTA,
            emptyList(),
            listOf(SourceFixtures.FIRST),
            SourceFixtures.NEXT_DELTA_CURSOR,
            isComplete = true,
        )
        val source = FakeMediaSource(
            SourceFixtures.SOURCE_ID,
            SourceKind.LOCAL_FOLDER,
            setOf(Capability.READ, Capability.DELTA),
            FakeMediaSource.Seed(
                scans = mapOf(
                    null to listOf(AppResult.Success(first), AppResult.Success(last)),
                    SourceFixtures.PAGE_CURSOR to listOf(AppResult.Success(last)),
                    SourceFixtures.DELTA_CURSOR to listOf(AppResult.Success(delta)),
                ),
            ),
        )

        assertEquals(listOf(first, last), source.changes().toList().map(SourceFixtures::value))
        assertEquals(listOf(last), source.changes(SourceFixtures.PAGE_CURSOR).toList().map(SourceFixtures::value))
        assertEquals(listOf(delta), source.changes(SourceFixtures.DELTA_CURSOR).toList().map(SourceFixtures::value))
    }

    @Test
    fun `each collection replays a cold scan and an early stop does not complete it`() = runTest {
        val pages = listOf(
            AppResult.Success(SourceFixtures.fullPage(complete = false)),
            AppResult.Success(SourceFixtures.fullPage(complete = true)),
        )
        val source = sourceWith(pages)
        val flow = source.changes()

        assertFalse(SourceFixtures.value(flow.take(1).toList().single()).isComplete)
        assertEquals(pages, flow.toList())
        assertEquals(pages, flow.toList())
    }

    @Test
    fun `failure and completion both stop later scripted pages`() = runTest {
        val failure = AppResult.Failure(NetworkError())
        val first = AppResult.Success(SourceFixtures.fullPage(complete = false))
        val last = AppResult.Success(SourceFixtures.fullPage(complete = true))

        assertEquals(listOf(first, failure), sourceWith(listOf(first, failure, last)).changes().toList())
        assertEquals(listOf(last), sourceWith(listOf(last, first)).changes().toList())
    }

    @Test
    fun `unknown and foreign cursors fail without replaying a full snapshot`() = runTest {
        val source = sourceWith(listOf(AppResult.Success(SourceFixtures.fullPage(complete = true))))
        val expected = listOf(AppResult.Failure(InvalidCursorError()))

        assertEquals(expected, source.changes(SyncCursor(SourceFixtures.SOURCE_ID, "expired")).toList())
        assertEquals(expected, source.changes(SyncCursor(2, "delta-base")).toList())
    }

    @Test
    fun `cancelling a collector stops before the next page and does not produce failure data`() = runTest {
        val source = sourceWith(
            listOf(
                AppResult.Success(SourceFixtures.fullPage(complete = false)),
                AppResult.Success(SourceFixtures.fullPage(complete = true)),
            ),
        )
        val observed = mutableListOf<AppResult<ChangeBatch>>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            source.changes().collect { page ->
                observed.add(page)
                currentCoroutineContext().cancel()
            }
        }
        job.join()

        assertTrue(job.isCancelled)
        assertEquals(1, observed.size)
        assertFalse(SourceFixtures.value(observed.single()).isComplete)
    }

    @Test
    fun `mutating the seed after construction cannot replace or extend a scan`() = runTest {
        val first = SourceFixtures.fullPage(complete = false)
        val items = first.upserts.toMutableList()
        val pages = mutableListOf<AppResult<ChangeBatch>>(AppResult.Success(first.copy(upserts = items)))
        val scripts = mutableMapOf<SyncCursor?, List<AppResult<ChangeBatch>>>(null to pages)
        val capabilities = mutableSetOf(Capability.READ, Capability.DELTA)
        val source = FakeMediaSource(
            SourceFixtures.SOURCE_ID,
            SourceKind.LOCAL_FOLDER,
            capabilities,
            FakeMediaSource.Seed(scans = scripts),
        )
        items.clear()
        pages.clear()
        scripts.clear()
        capabilities.clear()

        assertEquals(listOf(AppResult.Success(first)), source.changes().toList())
        assertTrue(Capability.READ in source.capabilities)
    }

    @Test
    fun `scripts cannot mix source namespaces or claim unsupported delta mode`() {
        val foreign = ChangeBatch(2, SyncMode.FULL, emptyList(), emptyList(), null, isComplete = true)
        assertFailsWith<IllegalArgumentException> { sourceWith(listOf(AppResult.Success(foreign))) }
        val delta = ChangeBatch(1, SyncMode.DELTA, emptyList(), emptyList(), null, isComplete = true)
        assertFailsWith<IllegalArgumentException> {
            FakeMediaSource(
                1,
                SourceKind.LOCAL_FOLDER,
                seed = FakeMediaSource.Seed(
                    scans = mapOf(SourceFixtures.DELTA_CURSOR to listOf(AppResult.Success(delta))),
                ),
            )
        }
    }

    private fun sourceWith(pages: List<AppResult<ChangeBatch>>): FakeMediaSource = FakeMediaSource(
        SourceFixtures.SOURCE_ID,
        SourceKind.LOCAL_FOLDER,
        seed = FakeMediaSource.Seed(scans = mapOf(null to pages)),
    )
}

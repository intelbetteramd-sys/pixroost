package app.pixroost.sources.testing

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NetworkError
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceQuota
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FakeMediaSourceReadTest {
    @Test
    fun `each open has an independent position and snapshots the original fixture`() = runTest {
        val original = byteArrayOf(1, 2, 3)
        val originals = mutableMapOf(SourceFixtures.FIRST to original)
        val source = source(FakeMediaSource.Seed(originals = originals))
        original.fill(9)
        originals.clear()

        SourceFixtures.value(source.open(SourceFixtures.FIRST)).buffered().use { first ->
            assertEquals(1.toByte(), first.readByte())
            SourceFixtures.value(source.open(SourceFixtures.FIRST)).buffered().use { second ->
                assertContentEquals(byteArrayOf(1, 2, 3), second.readByteArray())
            }
            assertContentEquals(byteArrayOf(2, 3), first.readByteArray())
        }
    }

    @Test
    fun `thumbnail arrays do not alias fixtures or later reads`() = runTest {
        val bytes = byteArrayOf(1, 2, 3)
        val source = source(
            FakeMediaSource.Seed(thumbnails = mapOf(SourceFixtures.FIRST to bytes)),
            setOf(Capability.READ, Capability.THUMBNAILS),
        )
        bytes.fill(9)
        SourceFixtures.value(source.thumbnail(SourceFixtures.FIRST, 128)).fill(7)

        assertContentEquals(byteArrayOf(1, 2, 3), SourceFixtures.value(source.thumbnail(SourceFixtures.FIRST, 128)))
    }

    @Test
    fun `unknown references foreign sources and mismatched revisions cannot open seeded content`() = runTest {
        val source = source(
            FakeMediaSource.Seed(
                originals = mapOf(SourceFixtures.FIRST to byteArrayOf(1)),
                thumbnails = mapOf(SourceFixtures.FIRST to byteArrayOf(2)),
            ),
            setOf(Capability.READ, Capability.THUMBNAILS),
        )
        for (ref in listOf(
            RemoteRef(2, "first", "v1"),
            SourceFixtures.FIRST.copy(revision = "v2"),
            SourceFixtures.SECOND,
        )) {
            assertEquals(AppResult.Failure(NotFoundError()), source.open(ref))
            assertEquals(AppResult.Failure(NotFoundError()), source.thumbnail(ref, 128))
        }
    }

    @Test
    fun `optional capabilities distinguish unsupported thumbnails unknown quota and quota errors`() = runTest {
        val quotaFailure = AppResult.Failure(NetworkError())
        val seed = FakeMediaSource.Seed(quota = quotaFailure)
        val unsupported = source(seed)
        val supported = source(seed, setOf(Capability.READ, Capability.QUOTA))

        assertEquals(AppResult.Failure(UnsupportedOperationError()), unsupported.thumbnail(SourceFixtures.FIRST, 128))
        assertEquals(AppResult.Success(null), unsupported.quota())
        assertEquals(quotaFailure, supported.quota())
        assertEquals(
            AppResult.Success(null),
            source(FakeMediaSource.Seed(), setOf(Capability.READ, Capability.QUOTA)).quota(),
        )
        val exceeded = SourceQuota(totalBytes = 10, usedBytes = 20)
        assertEquals(
            AppResult.Success(exceeded),
            source(
                FakeMediaSource.Seed(quota = AppResult.Success(exceeded)),
                setOf(Capability.READ, Capability.QUOTA),
            ).quota(),
        )
    }

    @Test
    fun `cancelled calls propagate cancellation before returning values or typed failures`() = runTest {
        val source = source(FakeMediaSource.Seed())
        var checked = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            currentCoroutineContext().cancel()
            assertFailsWith<CancellationException> { source.open(SourceFixtures.FIRST) }
            assertFailsWith<CancellationException> { source.thumbnail(SourceFixtures.FIRST, 128) }
            assertFailsWith<CancellationException> { source.quota() }
            assertFailsWith<CancellationException> { source.changes().toList() }
            checked = true
        }
        job.join()
        assertTrue(checked)
    }

    private fun source(
        seed: FakeMediaSource.Seed,
        capabilities: Set<Capability> = setOf(Capability.READ),
    ): FakeMediaSource = FakeMediaSource(SourceFixtures.SOURCE_ID, SourceKind.LOCAL_FOLDER, capabilities, seed)
}

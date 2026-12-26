package app.pixroost.app.library

import app.pixroost.app.library.LibraryConnectionFixture.assertReceipt
import app.pixroost.app.library.LibraryConnectionFixture.persistReceipt
import app.pixroost.app.library.LibraryConnectionFixture.register
import app.pixroost.app.library.LibraryConnectionFixture.withDatabase
import app.pixroost.app.library.LibraryConnectionFixture.withStorage
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.database.model.SourceStatus
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.previews.domain.PreviewSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LibraryConnectionsTest {
    @Test
    fun `receipt is persisted before any indexed copy or checkpoint`() = runBlocking {
        withStorage { directory ->
            withDatabase(directory) { database ->
                val source = register(database)
                val connections = LibraryConnections(database, DefaultDispatcherProvider)
                connections.activate(source)
                var beforeCalls = 0
                connections.refresh(beforePage = {
                    beforeCalls++
                    assertEquals(0, database.instanceDao().countBySource(it.id))
                    assertNull(database.sourceDao().getById(it.id)?.syncCursor)
                    persistReceipt(database, it.id)
                }) {
                    assertEquals(1, database.instanceDao().countBySource(it.id))
                    assertReceipt(database, it.id)
                }
                assertEquals(1, beforeCalls)
                assertNull(connections.state.value.error)
                assertEquals("complete", database.sourceDao().getById(source.id)?.syncCursor)
            }
        }
    }

    @Test
    fun `failed receipt persistence prevents indexing and checkpoint publication`() = runBlocking {
        withStorage { directory ->
            withDatabase(directory) { database ->
                val source = register(database)
                val connections = LibraryConnections(database, DefaultDispatcherProvider)
                connections.activate(source)
                connections.refresh(beforePage = { error("Fixture receipt write rejected") })
                assertNotNull(connections.state.value.error)
                assertEquals(0, database.instanceDao().countBySource(source.id))
                val row = assertNotNull(database.sourceDao().getById(source.id))
                assertNull(row.syncCursor)
                assertNull(row.lastSyncAt)
                assertEquals(SourceStatus.ERROR, row.status)
            }
        }
    }

    @Test
    fun `source failure wins over receipt failure and the next source still completes`() =
        verifySimultaneousFailures { error("Receipt rejected") }

    @Test
    fun `a local receipt timeout preserves the source error and does not cancel the next scan`() =
        verifySimultaneousFailures { withTimeout(0L) { error("Unreachable") } }

    private fun verifySimultaneousFailures(reject: suspend () -> Unit) = runBlocking {
        withStorage { directory ->
            withDatabase(directory) { database ->
                val first = register(database)
                val second = register(database)
                val denied = PermissionDeniedError()
                val unavailable = object : PreviewSource by first {
                    override fun changes(cursor: SyncCursor?) = flowOf(AppResult.Failure(denied))
                }
                val connections = LibraryConnections(database, DefaultDispatcherProvider)
                connections.activate(unavailable)
                connections.activate(second)
                val callbacks = mutableListOf<Long>()

                connections.refresh { source ->
                    callbacks.add(source.id)
                    if (source.id == first.id) reject()
                }

                assertEquals(listOf(first.id, second.id), callbacks)
                assertSame(denied, connections.state.value.error)
                assertEquals(SourceStatus.AUTH_REQUIRED, database.sourceDao().getById(first.id)?.status)
                assertEquals(SourceStatus.OK, database.sourceDao().getById(second.id)?.status)
                assertEquals("complete", database.sourceDao().getById(second.id)?.syncCursor)
            }
        }
    }

    @Test
    fun `failed final receipt keeps the published checkpoint and allows retry`() = runBlocking {
        withStorage { directory ->
            withDatabase(directory) { database ->
                val source = register(database)
                val connections = LibraryConnections(database, DefaultDispatcherProvider)
                connections.activate(source)
                val rejected = IllegalStateException("Receipt rejected")

                connections.refresh(beforePage = { persistReceipt(database, it.id) }) { throw rejected }

                assertEquals(StorageError(rejected), connections.state.value.error)
                val failed = assertNotNull(database.sourceDao().getById(source.id))
                assertEquals(SourceStatus.ERROR, failed.status)
                assertEquals("complete", failed.syncCursor)
                assertNotNull(failed.lastSyncAt)
                assertReceipt(database, source.id)

                connections.refresh()
                assertNull(connections.state.value.error)
                assertEquals(SourceStatus.OK, database.sourceDao().getById(source.id)?.status)
            }
        }
    }

    @Test
    fun `cancelling the worker during the final receipt closes only the running scan`() = runBlocking {
        withStorage { directory ->
            withDatabase(directory) { database ->
                val first = register(database)
                val second = register(database)
                val connections = LibraryConnections(database, DefaultDispatcherProvider)
                connections.activate(first)
                connections.activate(second)
                val worker = launch {
                    connections.refresh { currentCoroutineContext().cancel() }
                }
                worker.join()

                assertTrue(worker.isCancelled)
                assertFalse(connections.state.value.isSynchronizing)
                assertNull(connections.state.value.error)
                assertEquals(SourceStatus.ERROR, database.sourceDao().getById(first.id)?.status)
                assertEquals(SourceStatus.OK, database.sourceDao().getById(second.id)?.status)
                assertNull(database.sourceDao().getById(second.id)?.lastSyncAt)
            }
        }
    }

    @Test
    fun `caller timeout during a receipt is cancellation and stops the scan loop`() = runBlocking {
        withStorage { directory ->
            withDatabase(directory) { database ->
                val first = register(database)
                val second = register(database)
                val connections = LibraryConnections(database, DefaultDispatcherProvider)
                connections.activate(first)
                connections.activate(second)
                val receipts = mutableListOf<Long>()

                val finished = withTimeoutOrNull(2_000) {
                    connections.refresh {
                        receipts.add(it.id)
                        awaitCancellation()
                    }
                }

                assertNull(finished)
                assertEquals(listOf(first.id), receipts)
                assertNull(connections.state.value.error)
                assertFalse(connections.state.value.isSynchronizing)
                assertEquals(SourceStatus.ERROR, database.sourceDao().getById(first.id)?.status)
                assertEquals(SourceStatus.OK, database.sourceDao().getById(second.id)?.status)
                assertNull(database.sourceDao().getById(second.id)?.lastSyncAt)
            }
        }
    }

    @Test
    fun `disabling during a page prevents publication and survives completion and retry`() = runBlocking {
        withStorage { directory ->
            withDatabase(directory) { database ->
                val source = register(database)
                val connections = LibraryConnections(database, DefaultDispatcherProvider)
                connections.activate(source)
                val dao = database.sourceDao()
                val disabled = assertNotNull(dao.getById(source.id)).copy(status = SourceStatus.DISABLED)

                connections.refresh(beforePage = {
                    assertEquals(SourceStatus.SYNCING, dao.getById(it.id)?.status)
                    dao.update(disabled)
                })

                assertEquals(disabled, dao.getById(source.id))
                assertEquals(0, database.instanceDao().countBySource(source.id))
                connections.refresh()
                assertEquals(0, connections.state.value.connectedSources)
                assertEquals(disabled, dao.getById(source.id))
            }
        }
    }

    @Test
    fun `restart after a published page retains its boundary even without after-scan callback`() = runBlocking {
        withStorage { directory ->
            var sourceId = 0L
            withDatabase(directory) { database ->
                val source = register(database, interruptAfterPage = true)
                sourceId = source.id
                val connections = LibraryConnections(database, DefaultDispatcherProvider)
                connections.activate(source)
                assertFailsWith<CancellationException> {
                    connections.refresh(beforePage = { persistReceipt(database, it.id) })
                }
                assertEquals(1, database.instanceDao().countBySource(source.id))
                assertEquals(SourceStatus.ERROR, database.sourceDao().getById(source.id)?.status)
                assertNull(database.sourceDao().getById(source.id)?.lastSyncAt)
            }
            withDatabase(directory) { database ->
                assertReceipt(database, sourceId)
                assertEquals(1, database.instanceDao().countBySource(sourceId))
                assertNull(database.sourceDao().getById(sourceId)?.syncCursor)
            }
        }
    }
}

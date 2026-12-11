package app.pixroost.app.library

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.SourceStatus
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import app.pixroost.sources.previews.domain.PreviewSource
import app.pixroost.sources.testing.FakeMediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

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
                assertNull(database.sourceDao().getById(source.id)?.lastSyncAt)
            }
            withDatabase(directory) { database ->
                assertReceipt(database, sourceId)
                assertEquals(1, database.instanceDao().countBySource(sourceId))
                assertNull(database.sourceDao().getById(sourceId)?.syncCursor)
            }
        }
    }

    private suspend fun register(database: PixroostDatabase, interruptAfterPage: Boolean = false): PreviewSource {
        val id = database.sourceDao().insert(
            SourceEntity(
                kind = app.pixroost.database.model.SourceKind.LOCAL_FOLDER,
                title = "Fixture",
                status = SourceStatus.OK,
            ),
        )
        val delegate = FakeMediaSource(id, SourceKind.LOCAL_FOLDER)
        return object : PreviewSource, MediaSource by delegate {
            override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
                val page = ChangeBatch(
                    sourceId = id,
                    mode = SyncMode.FULL,
                    upserts = listOf(SourceMedia(RemoteRef(id, "photo.png", "r1"), MediaType.PHOTO)),
                    removed = emptyList(),
                    nextCursor = SyncCursor(id, "complete"),
                    isComplete = !interruptAfterPage,
                )
                emit(AppResult.Success(page))
                if (interruptAfterPage) throw CancellationException("Fixture process interruption")
            }

            override suspend fun validatePreview(ref: RemoteRef): AppResult<RemoteRef> = AppResult.Success(ref)
        }
    }

    private suspend fun persistReceipt(database: PixroostDatabase, id: Long) {
        val row = assertNotNull(database.sourceDao().getById(id))
        val receipt = LibrarySourceConfig(rootIdentity = "fixture-root", knownVolumes = setOf("fixture-volume"))
        database.sourceDao().update(row.copy(configJson = LibrarySourceConfigs.encode(receipt)))
    }

    private suspend fun assertReceipt(database: PixroostDatabase, id: Long) {
        val config = LibrarySourceConfigs.decode(assertNotNull(database.sourceDao().getById(id)).configJson)
        assertEquals("fixture-root", config.rootIdentity)
        assertEquals(setOf("fixture-volume"), config.knownVolumes)
    }

    private suspend fun withDatabase(directory: Path, block: suspend (PixroostDatabase) -> Unit) {
        val database = pixroostDatabaseBuilder(directory.toFile())
            .applyPixroostDefaults(DefaultDispatcherProvider).build()
        try {
            block(database)
        } finally {
            database.close()
        }
    }

    private suspend fun withStorage(block: suspend (Path) -> Unit) {
        val directory = Files.createTempDirectory("pixroost-receipt-tests-")
        try {
            block(directory)
        } finally {
            check(directory.toFile().deleteRecursively())
        }
    }
}

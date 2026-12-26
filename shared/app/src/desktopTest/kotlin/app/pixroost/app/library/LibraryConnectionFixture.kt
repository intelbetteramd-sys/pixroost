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
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

internal object LibraryConnectionFixture {
    suspend fun register(database: PixroostDatabase, interruptAfterPage: Boolean = false): PreviewSource {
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

    suspend fun persistReceipt(database: PixroostDatabase, id: Long) {
        val row = assertNotNull(database.sourceDao().getById(id))
        val receipt = LibrarySourceConfig(rootIdentity = "fixture-root", knownVolumes = setOf("fixture-volume"))
        database.sourceDao().update(row.copy(configJson = LibrarySourceConfigs.encode(receipt)))
    }

    suspend fun assertReceipt(database: PixroostDatabase, id: Long) {
        val config = LibrarySourceConfigs.decode(assertNotNull(database.sourceDao().getById(id)).configJson)
        assertEquals("fixture-root", config.rootIdentity)
        assertEquals(setOf("fixture-volume"), config.knownVolumes)
    }

    suspend fun withDatabase(directory: Path, block: suspend (PixroostDatabase) -> Unit) {
        val database = pixroostDatabaseBuilder(directory.toFile())
            .applyPixroostDefaults(DefaultDispatcherProvider).build()
        try {
            block(database)
        } finally {
            database.close()
        }
    }

    suspend fun withStorage(block: suspend (Path) -> Unit) {
        val directory = Files.createTempDirectory("pixroost-receipt-tests-")
        try {
            block(directory)
        } finally {
            check(directory.toFile().deleteRecursively())
        }
    }
}

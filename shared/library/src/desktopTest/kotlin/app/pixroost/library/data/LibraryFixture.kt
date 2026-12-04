package app.pixroost.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.SourceStatus
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import app.pixroost.sources.testing.FakeMediaSource
import kotlinx.datetime.TimeZone
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Clock
import kotlin.time.Instant
import app.pixroost.database.model.SourceKind as DbSourceKind

internal class LibraryFixture : AutoCloseable {
    private val temporary = TemporaryDatabase()
    val now = Instant.fromEpochMilliseconds(42)
    private val clock = object : Clock {
        override fun now(): Instant = this@LibraryFixture.now
    }
    val database get() = temporary.database
    var library = LibraryRepository(database, clock)
        private set

    suspend fun connect(kind: DbSourceKind = DbSourceKind.LOCAL_FOLDER): Long =
        database.sourceDao().insert(SourceEntity(kind = kind, title = "Test source", status = SourceStatus.OK))

    fun media(sourceId: Long, key: String, takenAt: Instant? = null, revision: String? = "r1"): SourceMedia =
        SourceMedia(RemoteRef(sourceId, key, revision), MediaType.PHOTO, takenAt = takenAt)

    fun fake(
        id: Long,
        vararg scripts: Pair<SyncCursor?, List<AppResult<ChangeBatch>>>,
        kind: SourceKind = SourceKind.LOCAL_FOLDER,
    ): FakeMediaSource = FakeMediaSource(
        id,
        kind,
        capabilities = setOf(Capability.READ, Capability.DELTA),
        seed = FakeMediaSource.Seed(scans = mapOf(*scripts)),
    )

    fun batch(
        sourceId: Long,
        upserts: List<SourceMedia>,
        cursor: SyncCursor? = null,
        complete: Boolean = true,
        mode: SyncMode = SyncMode.FULL,
        removed: List<RemoteRef> = emptyList(),
        coverage: InventoryCoverage = InventoryCoverage.COMPLETE,
    ): AppResult.Success<ChangeBatch> =
        AppResult.Success(ChangeBatch(sourceId, mode, upserts, removed, cursor, complete, coverage))

    suspend fun full(id: Long, vararg media: SourceMedia, cursor: SyncCursor? = null) {
        val page = batch(id, media.toList(), cursor)
        assertIs<AppResult.Success<Unit>>(library.synchronize(fake(id, null to listOf(page))))
    }

    suspend fun copy(sourceId: Long, key: String) =
        assertNotNull(database.instanceDao().findBySourceAndKey(sourceId, key))

    suspend fun page(size: Int = 20, cursor: LibraryCursor? = null): LibraryPage =
        library.getPage(size, cursor, TimeZone.UTC)

    suspend fun keys(): List<String> = page().groups.flatMap { group -> group.items.map { it.bestCopy.key } }

    fun reopen() {
        temporary.reopen()
        library = LibraryRepository(database, clock)
    }

    suspend fun execute(sql: String) = temporary.execute(sql)

    override fun close() = temporary.close()
}

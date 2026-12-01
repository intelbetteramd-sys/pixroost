package app.pixroost.sources.testing

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.core.result.map
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceQuota
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.io.Buffer
import kotlinx.io.RawSource

/**
 * Scripted [MediaSource] for tests. It keeps original and thumbnail bytes in memory and never accesses
 * disk or network or mutates user files. Keep it out of runtime dependency injection.
 *
 * Construction snapshots [seed] and [capabilities]. Each collection replays the script for its exact
 * cursor from the beginning. Each successful open supplies a fresh in-memory [Buffer].
 */
class FakeMediaSource(
    override val id: Long,
    override val kind: SourceKind,
    capabilities: Set<Capability> = setOf(Capability.READ),
    seed: Seed = Seed(),
) : MediaSource {
    /**
     * Scripts keyed by the requested cursor. A null key supplies the initial FULL scan. Thumbnail bytes
     * are pre-encoded fixtures and should already fit the sizes requested by the tests.
     */
    data class Seed(
        val scans: Map<SyncCursor?, List<AppResult<ChangeBatch>>> = emptyMap(),
        val originals: Map<RemoteRef, ByteArray> = emptyMap(),
        val thumbnails: Map<RemoteRef, ByteArray> = emptyMap(),
        val quota: AppResult<SourceQuota?> = AppResult.Success(null),
    )

    private val supportedCapabilities = capabilities.toSet()

    init {
        require(id > 0) { "Source ID must be positive" }
        require(Capability.READ in supportedCapabilities) { "A media source must support reading" }
    }

    override val capabilities: Set<Capability>
        get() = supportedCapabilities.toSet()

    private val scans = seed.scans.mapValues { (cursor, pages) ->
        require(cursor == null || cursor.sourceId == id) { "Script cursor must belong to the source" }
        copyScript(cursor, pages)
    }
    private val originals = copyBytes(seed.originals)
    private val thumbnails = copyBytes(seed.thumbnails)
    private val quotaResult = seed.quota

    override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
        val context = currentCoroutineContext()
        context.ensureActive()
        val pages = scans[cursor]
        if (pages == null) {
            emit(
                if (cursor == null) {
                    AppResult.Success(ChangeBatch(id, SyncMode.FULL, emptyList(), emptyList(), null, true))
                } else {
                    AppResult.Failure(InvalidCursorError())
                },
            )
            return@flow
        }

        for (page in pages) {
            context.ensureActive()
            emit(page.map(::copyBatch))
            val isTerminal = when (page) {
                is AppResult.Failure -> true
                is AppResult.Success -> page.value.isComplete
            }
            if (isTerminal) break
        }
    }

    private fun copyScript(cursor: SyncCursor?, pages: List<AppResult<ChangeBatch>>): List<AppResult<ChangeBatch>> {
        val script = mutableListOf<AppResult<ChangeBatch>>()
        var mode: SyncMode? = null
        for (page in pages) {
            val copied = page.map { batch ->
                require(mode == null || batch.mode == mode) { "A scan must keep the same synchronization mode" }
                mode = batch.mode
                validateAndCopyBatch(cursor, batch)
            }
            script.add(copied)
            if (copied is AppResult.Failure || (copied is AppResult.Success && copied.value.isComplete)) break
        }
        return script
    }

    override suspend fun quota(): AppResult<SourceQuota?> {
        currentCoroutineContext().ensureActive()
        return if (Capability.QUOTA in supportedCapabilities) quotaResult else AppResult.Success(null)
    }

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): AppResult<ByteArray> {
        currentCoroutineContext().ensureActive()
        require(sizePx > 0) { "Thumbnail size must be positive" }
        if (Capability.THUMBNAILS !in supportedCapabilities) {
            return AppResult.Failure(UnsupportedOperationError())
        }
        return thumbnails[ref]?.let { AppResult.Success(it.copyOf()) } ?: AppResult.Failure(NotFoundError())
    }

    override suspend fun open(ref: RemoteRef): AppResult<RawSource> {
        currentCoroutineContext().ensureActive()
        return originals[ref]?.let { bytes ->
            AppResult.Success(Buffer().apply { write(bytes) })
        } ?: AppResult.Failure(NotFoundError())
    }

    private fun validateAndCopyBatch(cursor: SyncCursor?, batch: ChangeBatch): ChangeBatch {
        require(batch.sourceId == id) { "Script batch must belong to the source" }
        require(cursor != null || batch.mode == SyncMode.FULL) { "The null cursor starts a full scan" }
        require(batch.mode != SyncMode.DELTA || Capability.DELTA in supportedCapabilities) {
            "Delta scripts require the DELTA capability"
        }
        return copyBatch(batch)
    }

    private fun copyBatch(batch: ChangeBatch): ChangeBatch =
        batch.copy(upserts = batch.upserts.toList(), removed = batch.removed.toList())

    private fun copyBytes(values: Map<RemoteRef, ByteArray>): Map<RemoteRef, ByteArray> =
        values.mapValues { (ref, bytes) ->
            require(ref.sourceId == id) { "Seeded content must belong to the source" }
            bytes.copyOf()
        }
}

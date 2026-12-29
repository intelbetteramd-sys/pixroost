package app.pixroost.desktop.archive

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.desktop.archive.ArchiveCheck.Ready
import app.pixroost.sources.folder.data.ArchiveDirectoryIdentity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path

/** Entry point for desktop setup. Opening a library alone never probes disks or chooses an archive. */
internal class DesktopArchive(
    private val store: ArchiveStore,
    private val inspector: ArchiveInspector,
    private val dispatchers: DispatcherProvider,
    private val locations: () -> ArchiveLocations = ArchiveLocations.Companion::discover,
) {
    private val mutex = Mutex()

    suspend fun inspect(path: Path?): ArchiveCheck = withContext(dispatchers.io) {
        if (path == null) ArchiveCheck.Cancelled else inspector.inspect(path)
    }

    suspend fun suggest(): Ready? = withContext(dispatchers.io) {
        val options = locations()
        val best = options.candidates.mapNotNull { eligible(it) }.maxByOrNull { it.usableBytes }
        best ?: options.fallback?.let { eligible(it) }
    }

    private suspend fun eligible(path: Path): Ready? =
        (inspector.inspect(path) as? Ready)?.takeIf { it.detectedCloud == null }

    suspend fun restore(): AppResult<ArchiveProfile?> = withContext(dispatchers.io) {
        mutex.withLock {
            appCatching({ StorageError() }) {
                store.read()?.let { ArchiveProfile(it, inspector.inspect(it.path, it.identity)) }
            }
        }
    }

    /** Recheck the reviewed proposal before creating the last directory or replacing any preferences. */
    suspend fun confirm(
        choice: Ready,
        layout: ArchiveLayout = ArchiveLayout.default,
        answer: ArchiveSettings.Answer? = null,
    ): AppResult<ArchiveSettings> = withContext(dispatchers.io) {
        mutex.withLock {
            appCatching({ StorageError() }) {
                val current = inspector.inspect(choice.path) as Ready
                check(current.anchor == choice.anchor && current.identity == choice.identity)
                check(current.sameWarnings(choice))
                currentCoroutineContext().ensureActive()
                val identity = if (current.needsCreation) create(current) else current.identity
                val settings = ArchiveSettings(choice.path, identity, layout, answer)
                currentCoroutineContext().ensureActive()
                store.write(settings) {
                    check(ArchiveDirectoryIdentity.inspect(settings.path).id == settings.identity)
                }
                settings
            }
        }
    }

    private suspend fun create(choice: Ready): String {
        var parent = choice.anchor
        var identity = choice.identity
        for (part in choice.anchor.relativize(choice.path)) {
            check(ArchiveDirectoryIdentity.inspect(parent).id == identity)
            val child = Files.createDirectory(parent.resolve(part))
            check(ArchiveDirectoryIdentity.inspect(parent).id == identity)
            parent = child
            identity = ArchiveDirectoryIdentity.inspect(child).id
        }
        val created = inspector.inspect(choice.path) as Ready
        check(created.identity == identity && !created.needsCreation && created.sameWarnings(choice))
        return created.identity
    }

    private fun Ready.sameWarnings(other: Ready): Boolean = detectedCloud == other.detectedCloud &&
        overlapsSource == other.overlapsSource && nonEmpty == other.nonEmpty && lowSpace == other.lowSpace
}

package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.IOException
import java.nio.file.Path
import java.nio.file.WatchKey
import java.nio.file.WatchService
import java.util.concurrent.TimeUnit

/** Events are invalidations, never proof that a file disappeared. Every subscription owns its watcher. */
internal class FolderWatcher(
    root: Path,
    private val dispatchers: DispatcherProvider,
    private val access: NioFolderAccess = NioFolderAccess(),
) {
    private class Registration(val key: WatchKey, val identity: String?) {
        fun matches(currentIdentity: String?): Boolean =
            currentIdentity != null && identity == currentIdentity && key.isValid
    }

    private val root = root.toAbsolutePath().normalize()

    fun events(expected: FolderRootIdentity = FolderRootIdentity(null)): Flow<AppResult<Unit>> = flow<AppResult<Unit>> {
        val context = currentCoroutineContext()
        val boundary = NioFolderBoundary(root, context)
        expected.verify(boundary.rootIdentity)
        root.fileSystem.newWatchService().use { service ->
            val keys = mutableMapOf<Path, Registration>()
            register(service, keys, boundary)
            emit(AppResult.Success(Unit))
            while (true) {
                context.ensureActive()
                boundary.directory(root)
                expected.verify(boundary.rootIdentity)
                if (pollChanged(service, keys)) {
                    // Re-register the current tree before handing off the signal, including newly created directories.
                    register(service, keys, boundary)
                    emit(AppResult.Success(Unit))
                }
            }
        }
    }.catch { error ->
        if (error is Exception) emit(AppResult.Failure(FolderErrors.map(error))) else throw error
    }.flowOn(dispatchers.io)

    private fun pollChanged(service: WatchService, keys: MutableMap<Path, Registration>): Boolean {
        val key = service.poll(FolderConstants.WATCH_POLL_MILLIS, TimeUnit.MILLISECONDS)
        return if (key == null || keys.values.none { it.key === key }) {
            false
        } else {
            val events = key.pollEvents()
            val valid = key.reset()
            if (!valid && key.watchable() == root) throw IOException()
            keys.entries.removeIf { !it.value.key.isValid }
            events.isNotEmpty() || !valid
        }
    }

    private fun register(service: WatchService, keys: MutableMap<Path, Registration>, boundary: NioFolderBoundary) {
        val next = mutableMapOf<Path, Registration>()
        val pending = ArrayDeque<Path>()
        pending.addLast(root)
        while (pending.isNotEmpty()) {
            val dir = pending.removeLast()
            val identity = boundary.directory(dir).ancestry.last().fileId
            val existing = keys[dir]
            next[dir] = if (existing != null && existing.matches(identity)) {
                existing
            } else {
                Registration(access.register(dir, service), identity)
            }
            boundary.directory(dir)
            access.entries(dir).use { entries ->
                // Opening a stream can race a replacement. Recheck before requesting its iterator.
                boundary.directory(dir)
                for (entry in entries) {
                    val attributes = boundary.attributes(entry)
                    if (attributes.isDirectory && !boundary.isExcluded(attributes)) pending.addLast(entry)
                }
            }
        }
        // Directory mtimes may change during registration. Verify the pinned ancestry before signalling readiness.
        boundary.directory(root)
        val retained = next.values.map { it.key }.toSet()
        for (key in keys.values.map { it.key }.distinct()) {
            if (key !in retained) key.cancel()
        }
        keys.clear()
        keys.putAll(next)
    }
}

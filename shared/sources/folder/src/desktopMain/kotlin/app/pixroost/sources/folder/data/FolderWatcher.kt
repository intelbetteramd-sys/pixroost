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
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchKey
import java.nio.file.WatchService
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext

/** Events are invalidations, never proof that a file disappeared. Every subscription owns its watcher. */
internal class FolderWatcher(root: Path, private val dispatchers: DispatcherProvider) {
    private class Registration(val key: WatchKey, val identity: String?) {
        fun matches(currentIdentity: String?): Boolean =
            currentIdentity != null && identity == currentIdentity && key.isValid
    }

    private val root = root.toAbsolutePath().normalize()

    fun events(): Flow<AppResult<Unit>> = flow<AppResult<Unit>> {
        val context = currentCoroutineContext()
        root.fileSystem.newWatchService().use { service ->
            val keys = mutableMapOf<Path, Registration>()
            val identity = rootIdentity()
            register(service, keys, context)
            emit(AppResult.Success(Unit))
            while (true) {
                context.ensureActive()
                check(rootIdentity() == identity) { "The watched folder identity changed" }
                if (pollChanged(service, keys)) {
                    // Re-register the current tree before handing off the signal, including newly created directories.
                    register(service, keys, context)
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

    private fun rootIdentity(): String? {
        var path = root.root
        for (part in root) {
            path = path.resolve(part)
            val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
            if (!attributes.isDirectory || attributes.isSymbolicLink || attributes.isOther) throw IOException()
        }
        return FolderFileIdentity.read(
            root,
            Files.readAttributes(root, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS),
        )
    }

    private fun register(service: WatchService, keys: MutableMap<Path, Registration>, context: CoroutineContext) {
        val next = mutableMapOf<Path, Registration>()
        Files.walkFileTree(
            root,
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                    context.ensureActive()
                    if (attrs.isSymbolicLink || attrs.isOther) return FileVisitResult.SKIP_SUBTREE
                    val identity = FolderFileIdentity.read(dir, attrs)
                    val existing = keys[dir]
                    next[dir] = if (existing != null && existing.matches(identity)) {
                        existing
                    } else {
                        val key = dir.register(
                            service,
                            StandardWatchEventKinds.ENTRY_CREATE,
                            StandardWatchEventKinds.ENTRY_MODIFY,
                            StandardWatchEventKinds.ENTRY_DELETE,
                        )
                        Registration(key, identity)
                    }
                    return FileVisitResult.CONTINUE
                }
            },
        )
        val retained = next.values.map { it.key }.toSet()
        for (key in keys.values.map { it.key }.distinct()) {
            if (key !in retained) key.cancel()
        }
        keys.clear()
        keys.putAll(next)
    }
}

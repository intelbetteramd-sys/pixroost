package app.pixroost.desktop.library

import app.pixroost.app.library.LibraryConnections
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.desktop.DesktopConstants
import app.pixroost.feature.library.data.OriginalPhotoLoader
import app.pixroost.feature.library.data.RepositoryLibraryDetailsDataSource
import app.pixroost.feature.library.data.RepositoryLibraryFeedDataSource
import app.pixroost.feature.library.ui.LibraryDetailsController
import app.pixroost.feature.library.ui.LibraryFeedController
import app.pixroost.feature.library.ui.LibraryPhotoController
import app.pixroost.sources.previews.data.PreviewImageLoader
import coil3.PlatformContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import okio.Path.Companion.toOkioPath
import java.nio.file.Path
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/** Owns the feed, directory watchers and storage for the lifetime of the desktop window. */
internal class DesktopLibraryRuntime(directory: Path) {
    private val dispatchers = DefaultDispatcherProvider
    private val owner = SupervisorJob()
    private val workerScope = CoroutineScope(owner + dispatchers.io)
    private val database = pixroostDatabaseBuilder(directory.toFile()).applyPixroostDefaults(dispatchers).build()
    val connections = LibraryConnections(database, dispatchers)
    private val folders =
        DesktopFolderSources(database, connections, dispatchers, directory.toAbsolutePath().normalize())
    private val loader = PreviewImageLoader(
        PlatformContext.INSTANCE,
        directory.resolve(DesktopConstants.PREVIEW_CACHE_DIRECTORY).toOkioPath(),
        connections.resolver,
        dispatchers.io,
    )
    val imageLoader get() = loader.imageLoader
    private val originals = OriginalPhotoLoader(connections.resolver, dispatchers.io)
    val photo = LibraryPhotoController(
        connections.repository::observeOriginal,
        originals::load,
        CoroutineScope(owner + dispatchers.default),
    )
    val details = LibraryDetailsController(
        RepositoryLibraryDetailsDataSource(connections.repository),
        CoroutineScope(owner + dispatchers.default),
    )
    val controller = LibraryFeedController(
        RepositoryLibraryFeedDataSource(connections.repository),
        CoroutineScope(owner + dispatchers.default),
        TimeZone.currentSystemDefault(),
    )

    private val selections = ConcurrentLinkedQueue<DesktopFolderSources.Selection>()
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val scanRequested = AtomicBoolean()
    private val restartWatchers = AtomicBoolean()
    private val watchers = DesktopFolderWatchers(workerScope, ::requestScan)
    private val refresh = DesktopLibraryRefresh(connections, folders, watchers)
    val chooser = DesktopFolderChooser(::connect) { connections.reportError(it) }

    fun start() {
        workerScope.launch {
            var restored = false
            while (requests.receiveCatching().isSuccess) {
                debounceRequests()
                val restart = restartWatchers.getAndSet(false)
                val scan = scanRequested.getAndSet(false)
                val result = appCatching({ StorageError() }) {
                    val restore = if (restored) AppResult.Success(Unit) else folders.restore()
                    restored = true
                    val registration = registerSelections()
                    refresh.run(scan, restart)
                    if (registration is AppResult.Failure) connections.reportError(registration.error)
                    if (restore is AppResult.Failure) connections.reportError(restore.error)
                }
                if (result is AppResult.Failure) connections.reportError(result.error)
            }
        }
        requestRefresh()
    }

    fun requestRefresh() {
        restartWatchers.set(true)
        requestScan()
    }

    fun onWindowFocus() {
        restartWatchers.set(true)
        requests.trySend(Unit)
    }

    suspend fun close() {
        requests.close()
        owner.cancelAndJoin()
        try {
            loader.close()
        } finally {
            database.close()
        }
    }

    private fun connect(path: Path) {
        // Pin the choice on I/O before it can wait behind debounce, restore or an earlier scan.
        workerScope.launch {
            when (val choice = appCatching({ StorageError() }) { folders.capture(path) }) {
                is AppResult.Success -> {
                    selections.add(choice.value)
                    requestRefresh()
                }

                is AppResult.Failure -> connections.reportError(choice.error)
            }
        }
    }

    private fun requestScan() {
        scanRequested.set(true)
        requests.trySend(Unit)
    }

    private suspend fun debounceRequests() {
        delay(DesktopConstants.REFRESH_DEBOUNCE_MILLIS)
        requests.tryReceive()
    }

    private suspend fun registerSelections(): AppResult<Unit> {
        var result: AppResult<Unit> = AppResult.Success(Unit)
        while (true) {
            val selection = selections.poll() ?: break
            val connected = appCatching({ StorageError() }) { folders.connect(selection) }
            if (connected is AppResult.Failure) result = connected
        }
        return result
    }
}

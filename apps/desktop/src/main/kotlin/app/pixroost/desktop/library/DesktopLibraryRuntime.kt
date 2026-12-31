package app.pixroost.desktop.library

import androidx.room3.useWriterConnection
import app.pixroost.app.library.LibraryConnections
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.database.DesktopProfileDriver
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.desktop.DesktopConstants
import app.pixroost.desktop.archive.ArchiveInspector
import app.pixroost.desktop.archive.ArchiveStore
import app.pixroost.desktop.archive.DesktopArchive
import app.pixroost.desktop.firstrun.DesktopSetup
import app.pixroost.desktop.firstrun.SetupStep
import app.pixroost.desktop.firstrun.data.SetupEnvironment
import app.pixroost.desktop.firstrun.data.SetupFolders
import app.pixroost.desktop.firstrun.data.SetupProgress
import app.pixroost.desktop.startup.StartupInstallation
import app.pixroost.desktop.video.DesktopVideo
import app.pixroost.desktop.video.DesktopVideoController
import app.pixroost.desktop.video.DesktopVideoSource
import app.pixroost.feature.library.data.OriginalPhotoLoader
import app.pixroost.feature.library.data.RepositoryLibraryDetailsDataSource
import app.pixroost.feature.library.data.RepositoryLibraryFeedDataSource
import app.pixroost.feature.library.ui.LibraryDetailsController
import app.pixroost.feature.library.ui.LibraryFeedController
import app.pixroost.feature.library.ui.LibraryPhotoController
import app.pixroost.sources.previews.data.PreviewImageLoader
import coil3.PlatformContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import okio.Path.Companion.toOkioPath
import java.nio.file.Path
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/** Owns the feed, directory watchers and storage for the lifetime of the desktop window. */
internal class DesktopLibraryRuntime private constructor(
    val directory: Path,
    val initialStep: SetupStep,
    environment: SetupEnvironment,
    private val resources: Resources,
    database: PixroostDatabase,
) : AutoCloseable {
    private val dispatchers = DefaultDispatcherProvider
    private val owner = resources.owner
    private val workerScope = CoroutineScope(owner + dispatchers.io)
    val connections = LibraryConnections(database, dispatchers)
    private val folders =
        DesktopFolderSources(database, connections, dispatchers, directory.toAbsolutePath().normalize())
    val startup by lazy { StartupInstallation.current(directory) }
    val archive = DesktopArchive(
        ArchiveStore(directory),
        ArchiveInspector(directory, folders::connectedPaths, environment.cloud),
        dispatchers,
        environment.locations,
    )
    private val loader = PreviewImageLoader(
        PlatformContext.INSTANCE,
        directory.resolve(DesktopConstants.PREVIEW_CACHE_DIRECTORY).toOkioPath(),
        connections.resolver,
        dispatchers.io,
    ).also { resources.loader = it }
    val imageLoader get() = loader.imageLoader
    private val originals = OriginalPhotoLoader(connections.resolver, dispatchers.io)
    val video =
        DesktopVideoController(workerScope, if (DesktopVideo.available()) DesktopVideoSource(connections) else null)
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

    internal class RegistrationBatch(
        private val items: List<DesktopFolderSources.Selection>,
        val receipt: CompletableDeferred<Boolean>? = null,
    ) {
        suspend fun register(folders: DesktopFolderSources): AppResult<Unit> {
            var result: AppResult<Unit> = AppResult.Success(Unit)
            for (selection in items) {
                val connected = appCatching({ StorageError() }) { folders.connect(selection) }
                if (connected is AppResult.Failure) result = connected
            }
            receipt?.complete(result is AppResult.Success)
            return result
        }
    }

    private val selections = ConcurrentLinkedQueue<RegistrationBatch>()
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val scanRequested = AtomicBoolean()
    private val restartWatchers = AtomicBoolean()
    private val watchers = DesktopFolderWatchers(workerScope) { requests.trySend(Unit) }
    val failedWatcherIds = watchers.failedIds
    val needsReconnection = folders.needsReconnection
    private val refresh = DesktopLibraryRefresh(connections, folders, watchers)
    val chooser = DesktopFolderChooser(
        capture = folders::capture,
        onSelected = { enqueue(RegistrationBatch(listOf(it))) },
        onFailure = connections::reportError,
    )

    val setup by lazy {
        DesktopSetup(
            workerScope,
            initialStep,
            SetupProgress(directory),
            archive,
            SetupFolders(folders, ::connectForSetup, environment),
            { startup },
        )
    }

    private fun enqueue(item: RegistrationBatch) {
        selections.add(item)
        restartWatchers.set(true)
        if (!requests.trySend(Unit).isSuccess) item.receipt?.complete(false)
    }

    private suspend fun connectForSetup(items: List<DesktopFolderSources.Selection>): Boolean {
        if (items.isEmpty()) return true
        val receipt = CompletableDeferred<Boolean>()
        enqueue(RegistrationBatch(items.toList(), receipt))
        return receipt.await()
    }

    private fun start() {
        workerScope.launch {
            var restored = false
            while (requests.receiveCatching().isSuccess) {
                debounceRequests()
                val restart = restartWatchers.getAndSet(false)
                val scan = scanRequested.getAndSet(false)
                val result = appCatching({ StorageError() }) {
                    val restore = appCatching({ StorageError() }) {
                        if (!restored) check(folders.restore() is AppResult.Success)
                        restored = true
                    }
                    val registration = registerSelections()
                    refresh.run(scan, restartStopped = restart || scan)
                    if (registration is AppResult.Failure) connections.reportError(registration.error)
                    if (restore is AppResult.Failure) connections.reportError(restore.error)
                }
                if (result is AppResult.Failure) connections.reportError(result.error)
            }
        }
        requests.trySend(Unit)
    }

    fun requestRefresh() {
        scanRequested.set(true)
        requests.trySend(Unit)
    }

    fun onWindowFocus() {
        restartWatchers.set(true)
        requests.trySend(Unit)
    }

    override fun close() {
        video.close()
        requests.close()
        resources.close()
    }

    private suspend fun debounceRequests() {
        delay(DesktopConstants.REFRESH_DEBOUNCE_MILLIS)
        requests.tryReceive()
    }

    private suspend fun registerSelections(): AppResult<Unit> {
        var result: AppResult<Unit> = AppResult.Success(Unit)
        while (true) {
            val item = selections.poll() ?: break
            val connected = item.register(folders)
            if (connected is AppResult.Failure) result = connected
        }
        return result
    }

    /** The same shutdown order applies even if construction fails halfway through. */
    private class Resources(private val profile: DesktopProfileLock) : AutoCloseable {
        val owner = SupervisorJob()
        val queries = SupervisorJob()
        var driver: DesktopProfileDriver? = null
        var database: PixroostDatabase? = null
        var loader: PreviewImageLoader? = null

        override fun close() {
            profile.use {
                runBlocking { owner.cancelAndJoin() }
                try {
                    loader?.close()
                } finally {
                    // Room runs invalidation and initial connection work in its own child scope.
                    runBlocking { queries.cancelAndJoin() }
                    driver.use { database?.close() }
                }
            }
        }
    }

    companion object {
        /** Null means another instance owns the profile. I/O failures remain storage errors. */
        fun open(
            directory: Path,
            createDriver: (Path) -> DesktopProfileDriver = { DesktopProfileDriver() },
        ): DesktopLibraryRuntime? = open(directory, SetupEnvironment(), createDriver)

        fun open(
            directory: Path,
            environment: SetupEnvironment,
            createDriver: (Path) -> DesktopProfileDriver = { DesktopProfileDriver() },
        ): DesktopLibraryRuntime? {
            val resources = Resources(DesktopProfileLock.tryAcquire(directory) ?: return null)
            var ready = false
            try {
                val initial = SetupProgress(directory).open()
                val driver = createDriver(directory).also { resources.driver = it }
                val database = pixroostDatabaseBuilder(directory.toFile())
                    .applyPixroostDefaults(DefaultDispatcherProvider)
                    .setDriver(driver)
                    .setQueryCoroutineContext(DefaultDispatcherProvider.io + resources.queries)
                    .build().also { resources.database = it }
                // Finish Room's lazy schema/WAL setup before any cancellable observer can trigger it.
                runBlocking { database.useWriterConnection { Unit } }
                val runtime = DesktopLibraryRuntime(directory, initial, environment, resources, database)
                runtime.start()
                ready = true
                return runtime
            } finally {
                if (!ready) resources.close()
            }
        }
    }
}

package app.pixroost.android.library

import android.app.Application
import app.pixroost.app.library.LibraryConnections
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.feature.library.data.OriginalPhotoLoader
import app.pixroost.feature.library.data.RepositoryLibraryDetailsDataSource
import app.pixroost.feature.library.data.RepositoryLibraryFeedDataSource
import app.pixroost.feature.library.ui.LibraryDetailsController
import app.pixroost.feature.library.ui.LibraryFeedController
import app.pixroost.feature.library.ui.LibraryPhotoController
import app.pixroost.sources.gallery.data.GalleryMediaSource
import app.pixroost.sources.previews.data.PreviewImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import okio.Path.Companion.toOkioPath
import java.util.concurrent.atomic.AtomicBoolean

/** The ViewModel owns this runtime across Activity recreation. All scans share one sequential worker. */
internal class AndroidLibraryRuntime(private val application: Application) {
    private val dispatchers = DefaultDispatcherProvider
    private val owner = SupervisorJob()
    private val workerScope = CoroutineScope(owner + dispatchers.io)
    private val database = pixroostDatabaseBuilder(application).applyPixroostDefaults(dispatchers).build()
    val connections = LibraryConnections(database, dispatchers)
    private val gallery = AndroidGallerySource(application, database, connections, dispatchers)
    private val loader = PreviewImageLoader(
        application,
        application.cacheDir.resolve(AndroidLibraryConstants.PREVIEW_CACHE_DIRECTORY).toOkioPath(),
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

    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val connectRequested = AtomicBoolean()

    fun start() {
        owner.invokeOnCompletion {
            try {
                loader.close()
            } finally {
                database.close()
            }
        }
        workerScope.launch {
            var restored = false
            while (requests.receiveCatching().isSuccess) {
                delay(AndroidLibraryConstants.REFRESH_DEBOUNCE_MILLIS)
                requests.tryReceive()
                val result = appCatching({ StorageError() }) {
                    if (!restored) {
                        gallery.restore()
                        restored = true
                    }
                    if (GalleryPermissions.canRead(application)) {
                        if (connectRequested.getAndSet(false)) gallery.connect()
                        if (gallery.isConnected) refreshGallery()
                    } else if (gallery.isConnected) {
                        connections.reportError(PermissionDeniedError())
                    }
                }
                if (result is AppResult.Failure) connections.reportError(result.error)
            }
        }
        requestRefresh()
    }

    fun connect() {
        connectRequested.set(true)
        requestRefresh()
    }

    fun requestRefresh() {
        requests.trySend(Unit)
    }

    fun close() {
        requests.close()
        owner.cancel()
    }

    private suspend fun refreshGallery() = connections.refresh(
        beforePage = { source -> gallery.persistVolumes(source as GalleryMediaSource) },
        afterScan = { source -> gallery.persistVolumes(source as GalleryMediaSource) },
    )
}

package app.pixroost.android.library

import android.app.Application
import android.content.Context
import app.pixroost.app.library.LibraryConnections
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.sources.gallery.data.GalleryMediaSource
import app.pixroost.sources.previews.data.PreviewImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath

/** Process lifetime. No Activity, screen job or permission launcher is retained here. */
internal class AndroidLibraryStorage private constructor(
    private val application: Application,
    private val database: PixroostDatabase,
) {
    private val dispatchers = DefaultDispatcherProvider
    private val owner = SupervisorJob()
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val preferences = application.getSharedPreferences(
        AndroidLibraryConstants.PERMISSIONS_PREFERENCES,
        Context.MODE_PRIVATE,
    )
    val connections = LibraryConnections(database, dispatchers)
    private val gallery = AndroidGallerySource(application, database, connections, dispatchers)
    private val loader = PreviewImageLoader(
        application,
        application.cacheDir.resolve(AndroidLibraryConstants.PREVIEW_CACHE_DIRECTORY).toOkioPath(),
        connections.resolver,
        dispatchers.io,
    )
    val imageLoader get() = loader.imageLoader

    private fun start() {
        CoroutineScope(owner + dispatchers.io).launch {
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
                        if (preferences.getBoolean(AndroidLibraryConstants.CONNECT_GALLERY_PENDING, false)) {
                            gallery.connect()
                            preferences.edit().remove(AndroidLibraryConstants.CONNECT_GALLERY_PENDING).apply()
                        }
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
        // Save intent before the first-run UI can finish. Room registration happens after debounce.
        preferences.edit().putBoolean(AndroidLibraryConstants.CONNECT_GALLERY_PENDING, true).apply()
        requestRefresh()
    }

    fun requestRefresh() {
        requests.trySend(Unit)
    }

    private suspend fun refreshGallery() = connections.refresh(
        beforePage = { source -> gallery.persistVolumes(source as GalleryMediaSource) },
        afterScan = { source -> gallery.persistVolumes(source as GalleryMediaSource) },
    )

    /** Only for an orderly process teardown after all screens have stopped. */
    suspend fun close() {
        requests.close()
        owner.cancelAndJoin()
        closeStorage(database, loader)
    }

    companion object {
        /** Synchronized lazy publishes one fully initialized owner and retries after a failed open. */
        fun forProcess(
            application: Application,
            createDatabase: () -> PixroostDatabase = {
                pixroostDatabaseBuilder(application).applyPixroostDefaults(DefaultDispatcherProvider).build()
            },
        ): Lazy<AndroidLibraryStorage> = lazy {
            val database = createDatabase()
            var storage: AndroidLibraryStorage? = null
            var ready = false
            try {
                storage = AndroidLibraryStorage(application, database)
                storage.start()
                ready = true
                storage
            } finally {
                if (!ready) closeStorage(database, storage?.loader)
            }
        }

        private fun closeStorage(database: PixroostDatabase, loader: PreviewImageLoader?) {
            try {
                loader?.close()
            } finally {
                database.close()
            }
        }
    }
}

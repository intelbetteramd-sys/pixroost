package app.pixroost.android.library

import androidx.sqlite.driver.AndroidSQLiteDriver
import app.pixroost.app.library.LibraryConnections
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.database.DatabaseConstants
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.sources.gallery.data.GalleryMediaSource
import app.pixroost.sources.gallery.data.MediaStoreGateway
import org.robolectric.RuntimeEnvironment

internal class AndroidGalleryReceiptFixture(private val createGateway: ((Long) -> MediaStoreGateway)? = null) :
    AutoCloseable {
    private val application = RuntimeEnvironment.getApplication()
    val gateway = LegacyGalleryGateway()

    init {
        application.deleteDatabase(DatabaseConstants.FILE_NAME)
    }

    suspend fun <T> withSession(block: suspend Session.() -> T): T {
        val dispatchers = DefaultDispatcherProvider
        // The bundled Android driver contains device native libraries, not host JVM libraries.
        val database = pixroostDatabaseBuilder(application).applyPixroostDefaults(dispatchers)
            .setDriver(AndroidSQLiteDriver()).build()
        try {
            val connections = LibraryConnections(database, dispatchers)
            val gallery = AndroidGallerySource(application, database, connections, dispatchers) { id ->
                createGateway?.invoke(id) ?: gateway.also { it.sourceId = id }
            }
            return Session(database, connections, gallery).block()
        } finally {
            database.close()
        }
    }

    override fun close() {
        application.deleteDatabase(DatabaseConstants.FILE_NAME)
    }

    class Session(
        val database: PixroostDatabase,
        val connections: LibraryConnections,
        val gallery: AndroidGallerySource,
    ) {
        suspend fun refresh(afterScan: suspend () -> Unit = {}) {
            connections.refresh(
                beforePage = { source -> gallery.persistVolumes(source as GalleryMediaSource) },
                afterScan = { afterScan() },
            )
        }
    }
}

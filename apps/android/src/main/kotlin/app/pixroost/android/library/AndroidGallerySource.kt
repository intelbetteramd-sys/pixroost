package app.pixroost.android.library

import android.content.Context
import app.pixroost.android.R
import app.pixroost.app.library.LibraryConnections
import app.pixroost.app.library.LibrarySourceConfigs
import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.sources.gallery.data.AndroidMediaStoreGateway
import app.pixroost.sources.gallery.data.GalleryMediaSource
import app.pixroost.sources.gallery.data.MediaStoreGateway

/** One gallery registration and instance for the lifetime of the Android library session. */
internal class AndroidGallerySource(
    private val context: Context,
    database: PixroostDatabase,
    private val connections: LibraryConnections,
    private val dispatchers: DispatcherProvider,
    private val createGateway: (Long) -> MediaStoreGateway = { AndroidMediaStoreGateway(context, it) },
) {
    private val dao = database.sourceDao()
    private var active: GalleryMediaSource? = null
    val isConnected: Boolean get() = active != null

    suspend fun restore() {
        dao.recoverInterruptedSyncs()
        saved().firstOrNull { it.status != SourceStatus.DISABLED }?.let { activate(it) }
    }

    suspend fun connect() {
        if (active == null) {
            val existing = saved().firstOrNull()
            val row = existing ?: SourceEntity(
                kind = SourceKind.DEVICE_GALLERY,
                title = context.getString(R.string.library_device_gallery),
                status = SourceStatus.OK,
            ).let { it.copy(id = dao.insert(it)) }
            if (row.status == SourceStatus.DISABLED) dao.update(row.copy(status = SourceStatus.OK))
            activate(row)
        }
    }

    suspend fun persistVolumes(source: GalleryMediaSource) {
        val volumes = source.knownVolumes()
        val row = checkNotNull(dao.getById(source.id))
        check(row.status != SourceStatus.DISABLED) { "Source disabled during scan" }
        val config = LibrarySourceConfigs.decode(row.configJson)
        val union = config.knownVolumes + volumes
        if (union != config.knownVolumes) {
            dao.update(row.copy(configJson = LibrarySourceConfigs.encode(config.copy(knownVolumes = union))))
        }
    }

    private suspend fun saved() = dao.getAll().filter { it.kind == SourceKind.DEVICE_GALLERY }

    private suspend fun activate(row: SourceEntity) {
        val config = LibrarySourceConfigs.decode(row.configJson)
        val source = GalleryMediaSource(
            row.id,
            createGateway(row.id),
            dispatchers,
            config.knownVolumes,
        )
        connections.activate(source)
        active = source
    }
}

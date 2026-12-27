package app.pixroost.sources.gallery.data

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import app.pixroost.core.result.AppResult
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.gallery.data.model.GallerySnapshot
import app.pixroost.sources.gallery.data.model.GalleryVolume
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.io.RawSource
import kotlinx.io.asSource
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Android edge only. The source executes these blocking provider operations on its injected IO dispatcher. */
@Suppress("TooGenericExceptionCaught") // Provider failures must resume the cancellable boundary with their exception.
class AndroidMediaStoreGateway(context: Context, private val sourceId: Long) : MediaStoreGateway {
    private val context = context.applicationContext
    private val resolver = this.context.contentResolver
    private val thumbnails = AndroidGalleryThumbnails(resolver)
    private val originals = AndroidGalleryOriginals(this.context, sourceId, ::find)

    init {
        require(sourceId > 0) { "Source ID must be positive" }
    }

    override suspend fun snapshot(): GallerySnapshot {
        currentCoroutineContext().ensureActive()
        return guard {
            val access = MediaStoreAccess.current(context)
            val volumes = if (!access.canRead) {
                emptyList()
            } else {
                volumeNames().sorted().map { name ->
                    val version = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.getVersion(context, name)
                    } else {
                        MediaStore.getVersion(context)
                    }
                    val generation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        MediaStore.getGeneration(context, name)
                    } else {
                        null
                    }
                    GalleryVolume(name, version, generation)
                }
            }
            val unavailable = if (access.canRead && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                MediaStore.getRecentExternalVolumeNames(context) - volumes.map { it.name }.toSet()
            } else {
                emptySet()
            }
            GallerySnapshot(access, volumes, unavailable)
        }
    }

    override suspend fun read(volume: GalleryVolume, sinceGeneration: Long?): List<SourceMedia> {
        val operationContext = currentCoroutineContext()
        val access = MediaStoreAccess.current(context)
        if (!access.canRead) throw GalleryAccessException()
        val results = mutableListOf<SourceMedia>()
        for (type in MediaStoreAccess.readableTypes(context)) {
            val selection = if (sinceGeneration != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                "${MediaStore.MediaColumns.GENERATION_MODIFIED} > ?"
            } else {
                null
            }
            results += query(
                MediaStoreKey.collection(volume.name, type),
                MediaStoreColumns.projection(type),
                selection,
                selection?.let { arrayOf(sinceGeneration.toString()) },
            ) { cursor ->
                MediaStoreRows.read(cursor, operationContext) { MediaStoreColumns.media(it, sourceId, volume, type) }
            }
        }
        return results
    }

    override suspend fun readKeys(volume: GalleryVolume): Set<String> {
        val operationContext = currentCoroutineContext()
        val results = mutableSetOf<String>()
        for (type in MediaStoreAccess.readableTypes(context)) {
            results += query(
                MediaStoreKey.collection(volume.name, type),
                arrayOf(MediaStore.MediaColumns._ID),
            ) { cursor ->
                val index = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                MediaStoreRows.read(cursor, operationContext) {
                    val id = it.getLong(index)
                    if (it.isNull(index) || id <= 0) throw IOException()
                    MediaStoreKey(volume.name, type, id).value
                }
            }
        }
        return results
    }

    override suspend fun find(ref: RemoteRef): SourceMedia? {
        val key = ref.takeIf { it.sourceId == sourceId }?.key?.let(MediaStoreKey::parse) ?: return null
        val snapshot = snapshot()
        if (!snapshot.access.canRead) throw GalleryAccessException()
        MediaStoreAccess.requireReadable(context, key.type)
        val volume = snapshot.volumes.singleOrNull { it.name == key.volume }
        val operationContext = currentCoroutineContext()
        return volume?.let {
            query(key.uri(), MediaStoreColumns.projection(key.type)) { cursor ->
                val rows = MediaStoreRows.read(cursor, operationContext) {
                    MediaStoreColumns.media(it, sourceId, volume, key.type)
                }
                check(rows.size <= 1) { "An item query returned multiple rows" }
                rows.singleOrNull()
            }
        }
    }

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): ByteArray {
        val key = ref.takeIf { it.sourceId == sourceId }?.key?.let(MediaStoreKey::parse)
            ?: throw GalleryMissingException()
        return guard {
            MediaStoreAccess.requireReadable(context, key.type)
            val bytes = thumbnails.load(key, sizePx)
            MediaStoreAccess.requireReadable(context, key.type)
            bytes
        }
    }

    /** Call on IO. Transfer ownership safely across dispatchers and close the descriptor after player release. */
    suspend fun openVideo(ref: RemoteRef): AppResult<ParcelFileDescriptor> = originals.openVideo(ref)

    override suspend fun open(ref: RemoteRef): RawSource {
        val key = ref.takeIf { it.sourceId == sourceId }?.key?.let(MediaStoreKey::parse)
            ?: throw GalleryMissingException()
        return ParcelFileDescriptor.AutoCloseInputStream(originals.openDescriptor(key)).asSource()
    }

    private fun volumeNames(): Set<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.getExternalVolumeNames(context)
    } else {
        setOf("external")
    }

    private suspend fun <T> query(
        uri: Uri,
        projection: Array<String>,
        selection: String? = null,
        selectionArgs: Array<String>? = null,
        read: (Cursor) -> T,
    ): T = suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        try {
            val value = guard {
                val cursor =
                    resolver.query(uri, projection, selection, selectionArgs, null, signal) ?: throw IOException()
                cursor.use(read)
            }
            continuation.resume(value)
        } catch (error: Exception) {
            continuation.resumeWithException(error)
        }
    }

    private inline fun <T> guard(block: () -> T): T = try {
        block()
    } catch (_: SecurityException) {
        throw GalleryAccessException()
    } catch (_: FileNotFoundException) {
        throw GalleryMissingException()
    }
}

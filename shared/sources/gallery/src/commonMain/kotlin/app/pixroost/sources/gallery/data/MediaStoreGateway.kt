package app.pixroost.sources.gallery.data

import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.gallery.data.model.GallerySnapshot
import app.pixroost.sources.gallery.data.model.GalleryVolume
import kotlinx.io.RawSource

interface MediaStoreGateway {
    suspend fun snapshot(): GallerySnapshot

    /** A null watermark reads all visible metadata. Failed queries must throw. */
    suspend fun read(volume: GalleryVolume, sinceGeneration: Long? = null): List<SourceMedia>

    /** All currently visible canonical keys on this volume, in the same key space as [read]. */
    suspend fun readKeys(volume: GalleryVolume): Set<String>

    /** Looks up the current item and revision by key, even when [ref] carries an older revision. */
    suspend fun find(ref: RemoteRef): SourceMedia?

    /** Reads a bounded PNG for a canonical item key. The source checks the current row on both sides. */
    suspend fun thumbnail(ref: RemoteRef, sizePx: Int): ByteArray

    /** Transfers ownership of a fresh stream to the caller on success. */
    suspend fun open(ref: RemoteRef): RawSource
}

package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.io.RawSource

/** Blocking filesystem operations run on the caller's I/O dispatcher. */
internal interface FolderFiles {
    suspend fun rootIdentity(): String?
    suspend fun scan(): FolderSnapshot

    suspend fun open(ref: RemoteRef): RawSource

    suspend fun validatePreview(ref: RemoteRef, rootIdentity: String): RemoteRef

    suspend fun thumbnail(ref: RemoteRef, sizePx: Int, rootIdentity: String): ByteArray
}

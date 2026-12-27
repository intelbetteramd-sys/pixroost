package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.io.RawSource
import kotlin.coroutines.CoroutineContext

/** Blocking filesystem operations run on the caller's I/O dispatcher. */
internal interface FolderFiles {
    suspend fun rootIdentity(): String?
    suspend fun scan(verifyRoot: (String?) -> Unit = {}): FolderSnapshot

    suspend fun open(ref: RemoteRef, expectedRoot: String? = null): RawSource

    suspend fun validateOriginal(ref: RemoteRef, maxBytes: Long, rootIdentity: String): RemoteRef =
        throw UnsupportedOperationException()

    suspend fun openOriginal(
        ref: RemoteRef,
        maxBytes: Long,
        rootIdentity: String,
        readerContext: CoroutineContext,
    ): RawSource = throw UnsupportedOperationException()

    suspend fun <T> withVideo(ref: RemoteRef, rootIdentity: String, use: suspend (FolderVideo) -> T): T =
        throw UnsupportedOperationException()

    suspend fun validatePreview(ref: RemoteRef, rootIdentity: String): RemoteRef

    suspend fun thumbnail(ref: RemoteRef, sizePx: Int, rootIdentity: String): ByteArray
}

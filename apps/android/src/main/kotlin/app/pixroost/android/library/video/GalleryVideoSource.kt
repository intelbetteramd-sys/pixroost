package app.pixroost.android.library.video

import android.content.Context
import android.os.ParcelFileDescriptor
import app.pixroost.android.library.GalleryOriginalPermission
import app.pixroost.app.library.LibraryConnections
import app.pixroost.core.result.AppError
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.core.result.errorOrNull
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.library.domain.model.LibraryOriginal
import app.pixroost.sources.gallery.data.AndroidMediaStoreGateway
import app.pixroost.sources.gallery.data.GalleryMediaSource
import app.pixroost.sources.gallery.data.MediaStoreAccess

internal class GalleryVideoSource(private val context: Context, private val connections: LibraryConnections) :
    VideoSource {
    override fun observe(assetId: Long) = connections.repository.observeGalleryVideo(assetId)

    override fun accessFailure(): LibraryVideoFailure? {
        val access = MediaStoreAccess.current(context)
        return when {
            !access.videos && !access.selected -> LibraryVideoFailure.ACCESS
            !GalleryOriginalPermission.granted(context) -> LibraryVideoFailure.METADATA
            else -> null
        }
    }

    override suspend fun open(original: LibraryOriginal): AppResult<ParcelFileDescriptor> {
        val id = original.ref.sourceId
        if (connections.resolver.resolve(id) !is GalleryMediaSource) return AppResult.Failure(NotFoundError())
        return AndroidMediaStoreGateway(context, id).openVideo(original.ref)
    }

    override suspend fun validate(original: LibraryOriginal): LibraryVideoFailure? {
        val source = connections.resolver.resolve(original.ref.sourceId) as? GalleryMediaSource
            ?: return LibraryVideoFailure.MISSING
        return source.validatePreview(original.ref).errorOrNull()?.let(::failure)
    }

    companion object {
        fun failure(error: AppError) = when (error) {
            is PermissionDeniedError -> LibraryVideoFailure.ACCESS
            is NotFoundError -> LibraryVideoFailure.MISSING
            is UnsupportedOperationError -> LibraryVideoFailure.UNSUPPORTED
            else -> LibraryVideoFailure.PLAYBACK
        }
    }
}

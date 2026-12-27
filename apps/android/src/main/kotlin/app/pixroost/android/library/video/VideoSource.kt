package app.pixroost.android.library.video

import android.os.ParcelFileDescriptor
import app.pixroost.core.result.AppError
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.library.domain.model.LibraryOriginal
import kotlinx.coroutines.flow.Flow

internal interface VideoSource {
    fun observe(assetId: Long): Flow<LibraryOriginal?>
    fun hasFullVideoAccess(): Boolean
    fun accessFailure(): LibraryVideoFailure?
    suspend fun open(original: LibraryOriginal): AppResult<ParcelFileDescriptor>
    suspend fun validate(original: LibraryOriginal): LibraryVideoFailure?
}

// A selected-only grant can remain set even after this particular video is deselected.
internal fun VideoSource.missingFailure() =
    if (hasFullVideoAccess()) LibraryVideoFailure.MISSING else LibraryVideoFailure.ACCESS

internal fun VideoSource.failure(error: AppError) = when (error) {
    is PermissionDeniedError -> LibraryVideoFailure.ACCESS
    is NotFoundError -> missingFailure()
    is UnsupportedOperationError -> LibraryVideoFailure.UNSUPPORTED
    else -> LibraryVideoFailure.PLAYBACK
}

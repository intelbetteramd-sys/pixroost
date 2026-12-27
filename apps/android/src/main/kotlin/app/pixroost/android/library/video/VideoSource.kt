package app.pixroost.android.library.video

import android.os.ParcelFileDescriptor
import app.pixroost.core.result.AppResult
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.library.domain.model.LibraryOriginal
import kotlinx.coroutines.flow.Flow

internal interface VideoSource {
    fun observe(assetId: Long): Flow<LibraryOriginal?>
    fun accessFailure(): LibraryVideoFailure?
    suspend fun open(original: LibraryOriginal): AppResult<ParcelFileDescriptor>
    suspend fun validate(original: LibraryOriginal): LibraryVideoFailure?
}

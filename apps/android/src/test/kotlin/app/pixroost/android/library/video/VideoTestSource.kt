package app.pixroost.android.library.video

import android.os.ParcelFileDescriptor
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryOriginal
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.RuntimeEnvironment
import java.io.File

internal class VideoTestSource : VideoSource {
    private val cache = RuntimeEnvironment.getApplication().cacheDir
    private val file = File.createTempFile("video", ".mp4", cache)
    val descriptors = mutableListOf<ParcelFileDescriptor>()
    val item = LibraryItem(1L, MediaType.VIDEO, null, null, null, 20_000L, RemoteRef(1L, "video", "r1"))
    val original = MutableStateFlow<LibraryOriginal?>(LibraryOriginal(1L, item.bestCopy, item.type, "video.mp4"))
    var denied: LibraryVideoFailure? = null
    var lost: LibraryVideoFailure? = null
    var fullAccess = true
    var missing = false
    var beforeValidate: suspend () -> Unit = {}
    var beforeOpen: suspend () -> Unit = {}

    override fun observe(assetId: Long) = original

    override fun hasFullVideoAccess() = fullAccess

    override fun accessFailure() = denied

    override suspend fun open(original: LibraryOriginal): AppResult<ParcelFileDescriptor> {
        beforeOpen()
        val handle = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptors.add(handle)
        return AppResult.Success(handle)
    }

    override suspend fun validate(original: LibraryOriginal): LibraryVideoFailure? {
        beforeValidate()
        return if (missing) failure(NotFoundError()) else lost
    }
}

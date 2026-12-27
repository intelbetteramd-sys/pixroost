package app.pixroost.android.library

import app.pixroost.android.library.video.VideoSession
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.feature.library.data.OriginalPhotoLoader
import app.pixroost.feature.library.data.RepositoryLibraryDetailsDataSource
import app.pixroost.feature.library.data.RepositoryLibraryFeedDataSource
import app.pixroost.feature.library.ui.LibraryDetailsController
import app.pixroost.feature.library.ui.LibraryFeedController
import app.pixroost.feature.library.ui.LibraryPhotoController
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.sources.api.domain.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.datetime.TimeZone

/** Only screen work belongs to the ViewModel. A slow cancellation cannot reopen or close storage. */
internal class AndroidLibraryRuntime(private val storage: AndroidLibraryStorage, screenScope: CoroutineScope) {
    private val dispatchers = DefaultDispatcherProvider
    private val scope = CoroutineScope(screenScope.coroutineContext + dispatchers.default)
    val connections get() = storage.connections
    val imageLoader get() = storage.imageLoader
    private val originals = OriginalPhotoLoader(connections.resolver, dispatchers.io)
    val photo = LibraryPhotoController(
        connections.repository::observeOriginal,
        originals::load,
        scope,
    )
    val details = LibraryDetailsController(
        RepositoryLibraryDetailsDataSource(connections.repository),
        scope,
    )
    val controller = LibraryFeedController(
        RepositoryLibraryFeedDataSource(connections.repository),
        scope,
        TimeZone.currentSystemDefault(),
    )

    fun openItem(item: LibraryItem, video: VideoSession, onPhoto: (LibraryItem) -> Unit) {
        when (item.type) {
            MediaType.VIDEO -> {
                details.close()
                photo.close()
                video.open(item)
            }

            MediaType.PHOTO -> {
                video.close()
                onPhoto(item)
            }

            MediaType.LIVE_PHOTO -> details.open(item)
        }
    }

    fun connect() = storage.connect()

    fun requestRefresh() = storage.requestRefresh()
}

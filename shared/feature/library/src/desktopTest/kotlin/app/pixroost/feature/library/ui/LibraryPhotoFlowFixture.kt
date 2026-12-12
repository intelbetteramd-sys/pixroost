package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.PixroostApp
import app.pixroost.core.result.AppResult
import app.pixroost.feature.library.data.LibraryDetailsDataSource
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.feature.library.ui.model.LibraryPhotoAccess
import app.pixroost.library.domain.model.LibraryAssetDetails
import app.pixroost.library.domain.model.LibraryDateGroup
import app.pixroost.library.domain.model.LibraryOriginal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

internal class LibraryPhotoFlowFixture(private val platform: AppPlatform = AppPlatform.Desktop) : AutoCloseable {
    var feed by mutableStateOf(
        LibraryFeedState(
            groups = listOf(LibraryDateGroup(FeedTestData.february, List(200) { FeedTestData.item(it + 1L) })),
            loading = false,
            selectedColumns = 3,
            totalCount = 200,
        ),
    )
    var fontScale by mutableFloatStateOf(1f)
    val fileName = MutableStateFlow("selected.jpg")
    val originalPresent = MutableStateFlow(true)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val sections = AppSections.forPlatform(platform)
    val photoController = LibraryPhotoController({ id ->
        combine(fileName, originalPresent) { name, present ->
            FeedTestData.item(id).let {
                if (present) LibraryOriginal(id, it.bestCopy.copy(revision = "fixture-r1"), it.type, name) else null
            }
        }
    }, { AppResult.Success(ImageBitmap(4, 2)) }, scope)
    val detailsController = LibraryDetailsController(
        LibraryDetailsDataSource { id ->
            val item = FeedTestData.item(id)
            flowOf(
                LibraryAssetDetails(
                    item.assetId,
                    item.type,
                    item.takenAt,
                    item.width,
                    item.height,
                    item.durationMillis,
                    copies = emptyList(),
                    previewItem = null,
                ),
            )
        },
        scope,
    )
    val photo get() = photoController.state.value
    val details get() = detailsController.state.value

    @Composable
    fun App(modifier: Modifier = Modifier) {
        val photoState by photoController.state.collectAsState()
        val detailsState by detailsController.state.collectAsState()
        CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
            PixroostApp(
                sections,
                platform,
                modifier = modifier,
                immersiveFeed = photoState.selectedItem != null,
                onEscape = { escape() },
            ) {
                LibraryDetailsRoute(detailsController, { _, modifier -> Box(modifier) }) { _, detailsId ->
                    LibraryPhotoRoute(
                        photoController,
                        LibraryPhotoAccess(),
                        detailsController::open,
                        detailsOpen = detailsState.selectedItem != null,
                        onCloseDetails = detailsController::close,
                    ) {
                            onOpen,
                            selected,
                        ->
                        LibraryScreen(
                            feed, {}, {}, {}, {}, thumbnail = { _, modifier -> Box(modifier) },
                            onOpen = onOpen, selectedAssetId = selected ?: detailsId,
                            onViewport = { feed = feed.copy(anchor = it) },
                        )
                    }
                }
            }
        }
    }

    override fun close() {
        scope.cancel()
    }

    private fun escape(): Boolean = detailsController.closeIfOpen() || photoController.closeIfOpen()
}

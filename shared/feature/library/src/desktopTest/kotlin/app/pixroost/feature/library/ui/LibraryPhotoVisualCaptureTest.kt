package app.pixroost.feature.library.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.feature.library.data.OriginalPhotoLoader
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures
import app.pixroost.feature.library.data.OriginalPhotoTestSource
import app.pixroost.feature.library.ui.model.LibraryPhotoState
import app.pixroost.library.domain.model.LibraryOriginal
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.previews.data.PreviewImageLoader
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import coil3.PlatformContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryPhotoVisualCaptureTest {
    @Test
    fun photoMatrix() {
        val previews = LibraryDetailsVisualFixtures.feed.sources.associate {
            it.sourceId to LibraryVisualPreviewSource(it.sourceId, it.kind, LibraryVisualFixtures.photosByReference)
        }
        val item = LibraryDetailsVisualFixtures.state.selectedItem!!
        val source = LibraryPhotoVisualSource(previews.getValue(item.bestCopy.sourceId))
        val original = LibraryOriginal(item.assetId, item.bestCopy, item.type, "IMG_2041.jpg")
        val image = runBlocking {
            OriginalPhotoLoader(PreviewSourceResolver { source }, Dispatchers.IO).load(original)
        }
        val state = LibraryPhotoState(item, original, assertIs<AppResult.Success<ImageBitmap>>(image).value)
        LibraryVisualCacheDirectory().use { cache ->
            PreviewImageLoader(
                PlatformContext.INSTANCE,
                cache.path.toOkioPath(),
                PreviewSourceResolver {
                    previews[it]
                },
                Dispatchers.IO,
            )
                .use { loader ->
                    LibraryVisualCases.normal.forEach { captureVariants(it, state, loader.imageLoader) }
                    captureGeometry(state, loader.imageLoader)
                }
        }
        assertTrue(source.opened.get() > 0)
        assertEquals(source.opened.get(), source.closed.get())
    }

    private fun captureVariants(case: LibraryVisualCase, state: LibraryPhotoState, loader: coil3.ImageLoader) {
        capture(case, state, loader, false, "normal")
        if (case.width == 360 || case.width == 1280) {
            val undated = state.copy(selectedItem = state.selectedItem?.copy(takenAt = null))
            capture(case, undated, loader, false, "undated")
        }
        capturePaging(case, state, loader)
        val russianNormal = case.fontScale == 1f && case.locale.language == "ru"
        val englishLarge = case.fontScale == 2f && case.locale.language == "en"
        val largeWhere = case.fontScale == 2f &&
            case.locale.language == (if (case.width == 360) "ru" else "en")
        if (case.width in listOf(360, 1280) && (russianNormal || largeWhere)) {
            capture(case, state, loader, true, "where")
        }
        if (case.width == 412 && (russianNormal || englishLarge)) {
            captureMessages(case, state, loader)
        }
    }

    private fun capturePaging(case: LibraryVisualCase, state: LibraryPhotoState, loader: coil3.ImageLoader) {
        if (case.fontScale == 1f && case.locale.language == "ru" && case.width in listOf(360, 1280)) {
            for (kind in listOf("zoom", "first", "last", "single")) {
                capture(case, state, loader, false, kind)
            }
            if (case.width == 1280) capture(case, state, loader, false, "focus")
        }
        if (case.width == 360 && case.fontScale == 2f) {
            capture(case, state, loader, false, "navigation-error")
            if (case.locale.language != "en") return
            capture(case, state.copy(image = null, error = StorageError()), loader, false, "file-error")
        }
    }

    private fun captureMessages(case: LibraryVisualCase, state: LibraryPhotoState, loader: coil3.ImageLoader) {
        if (case.fontScale == 1f) {
            capture(case, state.copy(image = null, loading = true), loader, false, "loading")
        } else {
            capture(
                case,
                state.copy(
                    original = state.original?.copy(
                        fileName = "A long holiday photograph filename ".repeat(12) + ".jpg",
                    ),
                ),
                loader,
                false,
                "long-name",
            )
        }
        listOf(
            StorageError(),
            NotFoundError(),
            PermissionDeniedError(),
            UnsupportedOperationError(),
        ).forEach { error ->
            capture(case, state.copy(image = null, error = error), loader, false, error.toString())
        }
        capture(
            case,
            state.copy(image = null, error = PermissionDeniedError()),
            loader,
            false,
            "original-permission",
            true,
        )
    }

    private fun captureGeometry(state: LibraryPhotoState, loader: coil3.ImageLoader) {
        val case = LibraryVisualCases.normal.first {
            it.width == 412 && it.fontScale == 1f && it.locale.language == "ru" && !it.dark
        }
        for (portrait in listOf(false, true)) {
            // EXIF orientation 6 rotates this two-colour fixture into portrait; 1 keeps it landscape.
            val bytes = OriginalPhotoTestFixtures.rotatedJpeg(if (portrait) 6 else 1)
            val source = OriginalPhotoTestSource(bytes)
            val original = LibraryOriginal(1, source.pinned, MediaType.PHOTO, "fit-exif-fixture.jpg")
            val result = runBlocking {
                OriginalPhotoLoader(PreviewSourceResolver { source }, Dispatchers.IO).load(original)
            }
            val bitmap = assertIs<AppResult.Success<ImageBitmap>>(result).value
            assertEquals(if (portrait) 12 else 24, bitmap.width)
            assertEquals(if (portrait) 24 else 12, bitmap.height)
            capture(
                case,
                state.copy(original = original, image = bitmap),
                loader,
                false,
                if (portrait) "portrait" else "landscape",
            )
        }
    }

    private fun capture(
        case: LibraryVisualCase,
        photo: LibraryPhotoState,
        loader: coil3.ImageLoader,
        where: Boolean,
        kind: String,
        permission: Boolean = false,
    ) {
        val previous = Locale.getDefault()
        Locale.setDefault(case.locale)
        try {
            runDesktopComposeUiTest(width = case.width, height = case.height) {
                setContent { LibraryPhotoVisualContent(case, photo, loader, where, permission, kind) }
                waitForIdle()
                if (permission) onNodeWithTag("photo-next").assertDoesNotExist()
                if (kind == "focus") {
                    onNodeWithTag("photo-next").performSemanticsAction(SemanticsActions.RequestFocus)
                    onNodeWithTag("photo-next").assertIsFocused()
                }
                if (kind == "zoom") {
                    repeat(4) { onNodeWithTag("photo-plus").performClick() }
                    onNodeWithTag("library-photo-image").performTouchInput { swipeLeft() }
                }
                if (where) {
                    waitUntil("decoded Where preview", LibraryVisualConstants.PREVIEW_TIMEOUT_MILLIS) {
                        onAllNodes(androidx.compose.ui.test.hasTestTag("where-preview-ready"), useUnmergedTree = true)
                            .fetchSemanticsNodes().isNotEmpty()
                    }
                }
                val frame = onNodeWithTag(LibraryVisualConstants.ROOT_TAG, useUnmergedTree = true).captureToImage()
                assertEquals(case.width, frame.width)
                assertEquals(case.height, frame.height)
                val name = listOf(
                    "photo",
                    case.width,
                    if (case.dark) "dark" else "light",
                    case.locale.language,
                    (case.fontScale * 100).toInt(),
                    kind,
                ).joinToString("-")
                LibraryVisualFrame.writePng(frame, name)
            }
        } finally {
            Locale.setDefault(previous)
        }
    }
}

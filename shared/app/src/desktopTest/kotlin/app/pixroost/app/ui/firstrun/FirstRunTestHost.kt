package app.pixroost.app.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.theme.PixroostTokens
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
internal object FirstRunTestHost {
    // Keep the screen's independently controlled inputs explicit at this test seam.
    @Suppress("LongParameterList")
    fun run(
        case: FirstRunTestCase,
        step: FirstRunStep,
        canSelect: Boolean = true,
        partial: PartialGalleryAccess = PartialGalleryAccess.Selected,
        group: GalleryPermissionGroup = GalleryPermissionGroup.PhotosAndVideos,
        error: Boolean = false,
        busy: Boolean = false,
        check: DesktopComposeUiTest.(MutableList<String>) -> Unit,
    ) {
        val previous = Locale.getDefault()
        try {
            // Process-local, matching the existing desktop resource tests; always restore it.
            Locale.setDefault(Locale.forLanguageTag(case.language))
            runDesktopComposeUiTest(width = case.width, height = case.height) {
                val actions = mutableListOf<String>()
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, case.fontScale)) {
                        PixroostTheme(darkTheme = case.dark, formFactor = PixroostFormFactor.Mobile) {
                            Box(
                                Modifier.fillMaxSize().background(PixroostTokens.colors.background)
                                    .testTag(FirstRunTestConstants.WINDOW),
                            ) {
                                FirstRunScreen(
                                    step = step,
                                    canSelect = canSelect,
                                    partial = partial,
                                    permissionGroup = group,
                                    onPrimary = { actions.add("primary") },
                                    onSecondary = { actions.add("secondary") },
                                    error = error,
                                    busy = busy,
                                )
                            }
                        }
                    }
                }
                waitForIdle()
                assertEquals(emptyList(), actions, "Rendering must not dispatch callbacks")
                check(actions)
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    fun capture(test: DesktopComposeUiTest, case: FirstRunTestCase, name: String) {
        val frame = test.onNodeWithTag(FirstRunTestConstants.WINDOW).captureToImage()
        assertEquals(case.width, frame.width)
        assertEquals(case.height, frame.height)
        val directory = Files.createDirectories(Path.of(FirstRunTestConstants.REPORTS))
        Image.makeFromBitmap(frame.asSkiaBitmap()).use { image ->
            checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { png ->
                Files.write(directory.resolve("${case.name}-$name.png"), png.bytes)
            }
        }
    }
}

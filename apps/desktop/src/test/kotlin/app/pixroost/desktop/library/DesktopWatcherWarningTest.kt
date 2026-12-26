package app.pixroost.desktop.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.PixroostApp
import app.pixroost.feature.library.ui.LibraryScreen
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibrarySourceSummary
import app.pixroost.sources.api.domain.model.SourceKind
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.ResourceBundle
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class DesktopWatcherWarningTest {
    @Test
    fun `watcher warning remains visible in both desktop locales and themes`() {
        val original = Locale.getDefault()
        try {
            for (locale in listOf(Locale.ENGLISH, Locale.forLanguageTag("ru"))) {
                Locale.setDefault(locale)
                for (dark in listOf(false, true)) {
                    for (scale in listOf(1f, 2f)) capture(locale, dark, scale)
                }
            }
        } finally {
            Locale.setDefault(original)
        }
    }

    private fun capture(locale: Locale, dark: Boolean, scale: Float) {
        val warning = ResourceBundle.getBundle("library", locale).getString("folder_watch_warning")
        val platform = AppPlatform.Desktop
        val state = LibraryFeedState(
            loading = false,
            sources = listOf(LibrarySourceSummary(1, SourceKind.LOCAL_FOLDER, "Pictures", 0)),
        )
        runDesktopComposeUiTest(width = 1280, height = 820) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                    PixroostApp(AppSections.forPlatform(platform), platform, Modifier.testTag("shell"), dark) {
                        LibraryScreen(
                            state, {}, {}, {}, {},
                            thumbnail = { _, _ -> },
                            connectAction = LibraryConnectAction.Folder,
                            onConnect = {},
                            onRefresh = {},
                            sourceWarning = warning,
                        )
                    }
                }
            }
            onNodeWithText(warning).assertIsDisplayed()
            val frame = onNodeWithTag("shell", useUnmergedTree = true).captureToImage()
            val path = Files.createDirectories(Path.of("build/reports/watcher-screenshots"))
            val theme = if (dark) "dark" else "light"
            val name = "watcher-${locale.language}-$theme-${(scale * 100).toInt()}.png"
            Image.makeFromBitmap(frame.asSkiaBitmap()).use { image ->
                checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { png ->
                    Files.write(path.resolve(name), png.bytes)
                }
            }
        }
    }
}

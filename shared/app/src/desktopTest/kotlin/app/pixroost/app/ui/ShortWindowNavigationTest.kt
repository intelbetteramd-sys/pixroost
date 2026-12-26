package app.pixroost.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.navigation.NavigationStyle
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ShortWindowNavigationTest {
    @Test
    fun `desktop tabs through the pane and opens settings`() = checkWindows(AppPlatform.Desktop)

    @Test
    fun `mobile tabs through the rail or bottom bar and opens settings`() = checkWindows(AppPlatform.Mobile)

    @Test
    fun `short phone preserves labels and content inside system insets`() {
        val platform = AppPlatform.Mobile
        val sections = AppSections.forPlatform(platform)
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            for (scale in listOf(1f, 2f)) {
                runDesktopComposeUiTest(width = 480, height = 210) {
                    setContent {
                        CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                            Box(Modifier.fillMaxSize().testTag(ROOT).padding(vertical = 24.dp)) {
                                PixroostApp(sections, platform, darkTheme = true)
                            }
                        }
                    }
                    checkContent(AppDestination.Feed)
                    checkTraversal(sections, bottom = true, language = "ru")
                    sections.primary.forEach { destination ->
                        val node = onNodeWithTag(NavigationTestTags.item(destination)).fetchSemanticsNode()
                        assertTrue(node.config[SemanticsProperties.Text].any { it.text.isNotBlank() }, destination.id)
                    }
                    onRoot().performKeyInput { pressKey(Key.Enter) }
                    checkContent(AppDestination.Settings)
                    capture("Mobile-insets-${(scale * 100).toInt()}", 480, 210)
                }
            }
        } finally {
            Locale.setDefault(original)
        }
    }

    private fun checkWindows(platform: AppPlatform) {
        val original = Locale.getDefault()
        try {
            for (locale in listOf(Locale.ENGLISH, Locale.forLanguageTag("ru"))) {
                Locale.setDefault(locale)
                for ((width, height) in listOf(1280 to NORMAL_HEIGHT, 700 to 280, 480 to 210)) {
                    checkVariants(platform, width, height, locale.language)
                }
            }
        } finally {
            Locale.setDefault(original)
        }
    }

    private fun checkVariants(platform: AppPlatform, width: Int, height: Int, language: String) {
        val sections = AppSections.forPlatform(platform)
        val bottom = NavigationStyle.forWindow(platform, width) == NavigationStyle.BottomBar
        for (dark in listOf(false, true)) {
            for (scale in listOf(1f, 2f)) {
                val theme = if (dark) "dark" else "light"
                val name = "$platform-${width}x$height-$theme-$language-${(scale * 100).toInt()}"
                runDesktopComposeUiTest(width = width, height = height) {
                    setContent {
                        CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                            PixroostApp(sections, platform, Modifier.testTag(ROOT), darkTheme = dark)
                        }
                    }
                    capture("$name-feed", width, height)
                    checkContent(AppDestination.Feed)
                    if (height == NORMAL_HEIGHT) checkSettingsAtBottom(height)
                    checkTraversal(sections, bottom, language)
                    onRoot().performKeyInput { pressKey(Key.Enter) }
                    checkContent(AppDestination.Settings)
                    if (!bottom) onNodeWithTag(NavigationTestTags.item(AppDestination.Settings)).assertIsSelected()
                    capture("$name-settings", width, height)
                }
            }
        }
    }

    private fun DesktopComposeUiTest.checkSettingsAtBottom(height: Int) {
        val settings = onNodeWithTag(NavigationTestTags.item(AppDestination.Settings))
            .assertIsDisplayed().fetchSemanticsNode()
        assertTrue(settings.boundsInRoot.bottom >= height - 16f, "Settings moved up: ${settings.boundsInRoot}")
    }

    private fun DesktopComposeUiTest.checkTraversal(sections: AppSections, bottom: Boolean, language: String) {
        // On phones Settings is in the header, before the four bottom tabs.
        val order = if (bottom) sections.secondary + sections.primary else sections.all
        order.forEach { destination ->
            onRoot().performKeyInput { pressKey(Key.Tab) }
            checkFocused(destination)
        }
        order.dropLast(1).asReversed().forEach { destination ->
            onRoot().performKeyInput {
                keyDown(Key.ShiftLeft)
                pressKey(Key.Tab)
                keyUp(Key.ShiftLeft)
            }
            checkFocused(destination)
        }
        if (!bottom) {
            order.drop(1).forEach { destination ->
                onRoot().performKeyInput { pressKey(Key.Tab) }
                checkFocused(destination)
            }
        }
        val label = if (language == "ru") "Настройки" else "Settings"
        val role = if (bottom) Role.Button else Role.Tab
        onNodeWithTag(NavigationTestTags.item(AppDestination.Settings))
            .assert(hasText(label) or hasContentDescription(label))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, role))
    }

    private fun DesktopComposeUiTest.checkFocused(destination: AppDestination) {
        // Never call performScrollTo here. Focus itself must reveal the whole item.
        val node = onNodeWithTag(NavigationTestTags.item(destination))
            .assertIsFocused().assertHasClickAction().assertIsDisplayed().fetchSemanticsNode()
        val semantics = node.config
        val text = semantics.getOrElse(SemanticsProperties.Text) { emptyList() }
        val descriptions = semantics.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
        assertTrue(text.any { it.text.isNotBlank() } || descriptions.any { it.isNotBlank() }, destination.id)
        assertEquals(node.size.width.toFloat(), node.boundsInRoot.width, 0.5f, destination.id)
        assertTrue(node.size.height >= 36, "Collapsed item: ${destination.id}, ${node.size}")
        assertEquals(node.size.height.toFloat(), node.boundsInRoot.height, 0.5f, destination.id)
    }

    private fun DesktopComposeUiTest.checkContent(destination: AppDestination) {
        val bounds = onNodeWithTag(NavigationTestTags.content(destination))
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.height >= 48f && bounds.width >= 200f, "Content of ${destination.id}: $bounds")
    }

    private fun DesktopComposeUiTest.capture(name: String, width: Int, height: Int) {
        val frame = onNodeWithTag(ROOT, useUnmergedTree = true).captureToImage()
        assertEquals(width, frame.width)
        assertEquals(height, frame.height)
        val directory = Files.createDirectories(Path.of("build/reports/navigation-screenshots"))
        Image.makeFromBitmap(frame.asSkiaBitmap()).use { image ->
            checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { png ->
                Files.write(directory.resolve("$name.png"), png.bytes)
            }
        }
    }

    private companion object {
        const val NORMAL_HEIGHT = 820
        const val ROOT = "navigation-window"
    }
}

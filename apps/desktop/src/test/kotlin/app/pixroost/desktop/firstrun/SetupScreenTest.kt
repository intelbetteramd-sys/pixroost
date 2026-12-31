package app.pixroost.desktop.firstrun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.firstrun.ui.SetupScreen
import app.pixroost.desktop.firstrun.ui.model.SetupState
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SetupScreenTest {
    @Test
    fun `resizing keeps the whole folder picker focus ring above the footer`() {
        val original = Locale.getDefault()
        try {
            for (locale in listOf(Locale.forLanguageTag("ru"), Locale.ENGLISH)) {
                Locale.setDefault(locale)
                runDesktopComposeUiTest(width = 800, height = 900) {
                    val model = SetupPreview()
                    val path = Path.of("Photos/a-long-folder-name-on-another-disk/Archive")
                    model.state = model.archive().let { it.copy(archive = it.archive.copy(path = path)) }
                    var compact by mutableStateOf(false)
                    setContent {
                        PixroostTheme(false, PixroostFormFactor.Desktop) {
                            Box(Modifier.size(if (compact) 480.dp else 740.dp, if (compact) 290.dp else 880.dp)) {
                                SetupScreen(model.state, model, true, { null })
                            }
                        }
                    }
                    val picker = onNodeWithTag("setup-archive-pick")
                    picker.performClick()
                    waitForIdle()
                    picker.assertIsFocused()
                    runOnIdle { compact = true }
                    waitForIdle()
                    val button = picker.assertIsFocused().fetchSemanticsNode().boundsInRoot
                    val footer = onNodeWithTag("setup-next").fetchSemanticsNode().boundsInRoot.top - 16f - 1f
                    assertTrue(button.bottom + 10f <= footer, "$locale $button, footer at $footer")
                    assertTrue(button.height >= 32f)
                }
            }
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `cancelling the picker restores focus and invalid templates block confirmation`() =
        runDesktopComposeUiTest(width = 800, height = 600) {
            val model = SetupPreview()
            model.state = model.archive()
            setContent {
                PixroostTheme(false, PixroostFormFactor.Desktop) {
                    SetupScreen(model.state, model, true, { null })
                }
            }
            onNodeWithTag("setup-archive-pick").performClick()
            waitForIdle()
            assertTrue(model.picked)
            onNodeWithTag("setup-archive-pick").assertIsFocused()
            onNodeWithTag("setup-layout-CUSTOM").performScrollTo().performClick()
            onNodeWithTag("setup-custom").performScrollTo().performTextReplacement("../{name}")
            onNodeWithTag("setup-next").assertIsNotEnabled()
            onNodeWithTag("setup-custom").performTextReplacement("{device}/{name}")
            onNodeWithTag("setup-next").assertIsEnabled()
        }

    @Test
    fun `setup actions remain accessible across desktop sizes and locales`() {
        val original = Locale.getDefault()
        try {
            for (locale in listOf(Locale.ENGLISH, Locale.forLanguageTag("ru"))) {
                Locale.setDefault(locale)
                for (dark in listOf(false, true)) {
                    for (scale in listOf(1f, 2f)) {
                        checkSteps(800, 600, dark, scale, locale.language)
                        checkSteps(480, 260, dark, scale, locale.language)
                    }
                }
            }
        } finally {
            Locale.setDefault(original)
        }
    }

    private fun checkSteps(width: Int, height: Int, dark: Boolean, scale: Float, language: String) {
        val prefix = "$language-${if (dark) "dark" else "light"}-$width-${scale.toInt()}"
        runDesktopComposeUiTest(width = width, height = height) {
            val model = SetupPreview()
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                    PixroostTheme(dark, PixroostFormFactor.Desktop) {
                        SetupScreen(model.state, model, true, { null })
                    }
                }
            }
            val blocked = model.archive().let {
                it.copy(archive = it.archive.copy(check = ArchiveCheck.Blocked.REPLACED))
            }
            val states = mapOf(
                "welcome" to model.state,
                "archive" to model.archive(),
                "warning" to model.archive(true),
                "blocked" to blocked,
                "folders" to model.folders(),
                "done" to model.done(),
                "denied" to model.done().copy(startupAvailable = false, notice = SetupState.Notice.Startup),
            )
            for ((name, value) in states) {
                runOnIdle { model.state = value }
                waitForIdle()
                capture("$prefix-$name")
                val next = onNodeWithTag("setup-next")
                if (name == "blocked") next.assertIsNotEnabled() else next.assertIsEnabled()
                if (name == "done") onNodeWithTag("setup-startup").performScrollTo().performClick().assertIsOff()
                if (name == "denied") onNodeWithTag("setup-startup").assertDoesNotExist()
                if (height < 280 * scale) next.performScrollTo()
                val bounds = next.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                assertTrue(bounds.top >= 0f && bounds.bottom <= height && bounds.height >= 32f, "$prefix $name $bounds")
                if (name == "folders") {
                    val skip = onNodeWithTag("setup-skip")
                    if (height < 280 * scale) skip.performScrollTo()
                    skip.assertIsDisplayed()
                }
            }
        }
    }

    private fun DesktopComposeUiTest.capture(name: String) {
        val bitmap = onRoot().captureToImage().asSkiaBitmap()
        val out = Files.createDirectories(Path.of("build/reports/desktop-setup"))
        Image.makeFromBitmap(bitmap).use { image ->
            checkNotNull(image.encodeToData(EncodedImageFormat.PNG, 100, 6)).use { data ->
                Files.write(out.resolve("$name.png"), data.bytes)
            }
        }
    }
}

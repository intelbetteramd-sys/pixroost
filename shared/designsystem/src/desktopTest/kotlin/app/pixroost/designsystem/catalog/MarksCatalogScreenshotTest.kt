package app.pixroost.designsystem.catalog

import app.pixroost.designsystem.theme.PixroostFormFactor
import kotlin.test.Test

class MarksCatalogScreenshotTest {
    @Test
    fun `phone marks in the light theme`() = captureCatalog(
        name = "marks_phone_light",
        darkTheme = false,
        formFactor = PixroostFormFactor.Mobile,
    ) { MarksCatalog() }

    @Test
    fun `phone marks in the dark theme`() = captureCatalog(
        name = "marks_phone_dark",
        darkTheme = true,
        formFactor = PixroostFormFactor.Mobile,
    ) { MarksCatalog() }

    @Test
    fun `desktop marks in the light theme`() = captureCatalog(
        name = "marks_desktop_light",
        darkTheme = false,
        formFactor = PixroostFormFactor.Desktop,
    ) { MarksCatalog() }

    @Test
    fun `desktop marks in the dark theme`() = captureCatalog(
        name = "marks_desktop_dark",
        darkTheme = true,
        formFactor = PixroostFormFactor.Desktop,
    ) { MarksCatalog() }

    @Test
    fun `phone marks at 200 percent text`() = captureCatalog(
        name = "marks_phone_light_200",
        darkTheme = false,
        formFactor = PixroostFormFactor.Mobile,
        fontScale = ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { MarksCatalog() }

    @Test
    fun `desktop marks at 200 percent text`() = captureCatalog(
        name = "marks_desktop_light_200",
        darkTheme = false,
        formFactor = PixroostFormFactor.Desktop,
        fontScale = ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { MarksCatalog() }

    @Test
    fun `phone marks in the dark theme at 200 percent text`() = captureCatalog(
        name = "marks_phone_dark_200",
        darkTheme = true,
        formFactor = PixroostFormFactor.Mobile,
        fontScale = ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { MarksCatalog() }

    @Test
    fun `desktop marks in the dark theme at 200 percent text`() = captureCatalog(
        name = "marks_desktop_dark_200",
        darkTheme = true,
        formFactor = PixroostFormFactor.Desktop,
        fontScale = ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { MarksCatalog() }
}

package app.pixroost.designsystem.catalog

import app.pixroost.designsystem.theme.PixroostFormFactor
import kotlin.test.Test

class ButtonCatalogScreenshotTest {
    @Test
    fun `phone buttons and switches in the light theme`() = captureCatalog(
        name = "buttons_phone_light",
        darkTheme = false,
        formFactor = PixroostFormFactor.Mobile,
    ) { ButtonCatalog() }

    @Test
    fun `phone buttons and switches in the light theme at 200 percent text`() = captureCatalog(
        name = "buttons_phone_light_200",
        darkTheme = false,
        formFactor = PixroostFormFactor.Mobile,
        fontScale = ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { ButtonCatalog() }

    @Test
    fun `phone buttons and switches in the dark theme`() = captureCatalog(
        name = "buttons_phone_dark",
        darkTheme = true,
        formFactor = PixroostFormFactor.Mobile,
    ) { ButtonCatalog() }

    @Test
    fun `phone buttons and switches in the dark theme at 200 percent text`() = captureCatalog(
        name = "buttons_phone_dark_200",
        darkTheme = true,
        formFactor = PixroostFormFactor.Mobile,
        fontScale = ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { ButtonCatalog() }

    @Test
    fun `desktop buttons and switches in the light theme`() = captureCatalog(
        name = "buttons_desktop_light",
        darkTheme = false,
        formFactor = PixroostFormFactor.Desktop,
    ) { ButtonCatalog() }

    @Test
    fun `desktop buttons and switches in the light theme at 200 percent text`() = captureCatalog(
        name = "buttons_desktop_light_200",
        darkTheme = false,
        formFactor = PixroostFormFactor.Desktop,
        fontScale = ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { ButtonCatalog() }

    @Test
    fun `desktop buttons and switches in the dark theme`() = captureCatalog(
        name = "buttons_desktop_dark",
        darkTheme = true,
        formFactor = PixroostFormFactor.Desktop,
    ) { ButtonCatalog() }

    @Test
    fun `desktop buttons and switches in the dark theme at 200 percent text`() = captureCatalog(
        name = "buttons_desktop_dark_200",
        darkTheme = true,
        formFactor = PixroostFormFactor.Desktop,
        fontScale = ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { ButtonCatalog() }
}

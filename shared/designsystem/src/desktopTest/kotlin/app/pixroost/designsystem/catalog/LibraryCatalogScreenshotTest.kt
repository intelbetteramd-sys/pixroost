package app.pixroost.designsystem.catalog

import app.pixroost.designsystem.theme.PixroostFormFactor
import java.util.Locale
import kotlin.test.Test

class LibraryCatalogScreenshotTest {
    @Test
    fun `phone library controls light`() = captureCatalog("library_phone_light", false, PixroostFormFactor.Mobile) {
        LibraryCatalog()
    }

    @Test
    fun `phone library controls dark`() = captureCatalog("library_phone_dark", true, PixroostFormFactor.Mobile) {
        LibraryCatalog()
    }

    @Test
    fun `desktop library controls light`() = captureCatalog(
        "library_desktop_light",
        false,
        PixroostFormFactor.Desktop,
    ) { LibraryCatalog() }

    @Test
    fun `desktop library controls dark`() = captureCatalog("library_desktop_dark", true, PixroostFormFactor.Desktop) {
        LibraryCatalog()
    }

    @Test
    fun `phone library controls large text`() = captureCatalog(
        "library_phone_light_200",
        false,
        PixroostFormFactor.Mobile,
        ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { LibraryCatalog() }

    @Test
    fun `desktop library controls large text`() = captureCatalog(
        "library_desktop_light_200",
        false,
        PixroostFormFactor.Desktop,
        ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { LibraryCatalog() }

    @Test
    fun `phone dark library controls large text`() = captureCatalog(
        "library_phone_dark_200",
        true,
        PixroostFormFactor.Mobile,
        ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { LibraryCatalog() }

    @Test
    fun `desktop dark library controls large text`() = captureCatalog(
        "library_desktop_dark_200",
        true,
        PixroostFormFactor.Desktop,
        ScreenshotConstants.FONT_SCALE_LARGEST,
    ) { LibraryCatalog() }

    @Test
    fun `Russian phone library controls`() = captureCatalog(
        "library_phone_ru",
        false,
        PixroostFormFactor.Mobile,
        locale = Locale.forLanguageTag("ru"),
    ) { LibraryCatalog() }

    @Test
    fun `Russian desktop dark library controls large text`() = captureCatalog(
        "library_desktop_dark_ru_200",
        true,
        PixroostFormFactor.Desktop,
        fontScale = ScreenshotConstants.FONT_SCALE_LARGEST,
        locale = Locale.forLanguageTag("ru"),
    ) { LibraryCatalog() }
}

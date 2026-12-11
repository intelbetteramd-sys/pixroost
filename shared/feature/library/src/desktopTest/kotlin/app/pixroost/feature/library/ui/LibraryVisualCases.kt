package app.pixroost.feature.library.ui

import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.library.domain.model.LibraryFilter
import java.util.Locale

/** Full application frames: exact viewport widths, both themes, languages and font scales. */
internal object LibraryVisualCases {
    private const val NARROW_PHONE = 360
    private const val PHONE = 412
    private const val TABLET = 840
    private const val DESKTOP = 1280
    private const val MOBILE_HEIGHT = 850
    private const val DESKTOP_HEIGHT = 820
    private val russian = Locale.forLanguageTag("ru-RU")

    val normal = buildList {
        for (width in listOf(NARROW_PHONE, PHONE, TABLET, DESKTOP)) {
            for (dark in listOf(false, true)) {
                for (locale in listOf(russian, Locale.ENGLISH)) {
                    for (scale in listOf(1f, 2f)) add(case(width, dark, locale, scale))
                }
            }
        }
    }

    val states = buildList {
        for (dark in listOf(false, true)) {
            val base = case(PHONE, dark, russian, 1f)
            add(
                base.copy(
                    name = "library-empty-${tone(dark)}",
                    state = base.state.copy(
                        groups = emptyList(),
                        timeline = emptyList(),
                        sources = emptyList(),
                        totalCount = 0,
                    ),
                ),
            )
            add(
                base.copy(
                    name = "library-no-photos-${tone(dark)}",
                    state = base.state.copy(
                        groups = emptyList(),
                        timeline = emptyList(),
                        totalCount = 0,
                    ),
                ),
            )
            add(
                base.copy(
                    name = "library-loading-${tone(dark)}",
                    state = base.state.copy(
                        groups = emptyList(),
                        timeline = emptyList(),
                        loading = true,
                        totalCount = 0,
                    ),
                    isSynchronizing = true,
                ),
            )
            add(base.copy(name = "library-limited-${tone(dark)}", limitedAccess = true))
            add(
                base.copy(
                    name = "library-denied-${tone(dark)}",
                    state = base.state.copy(
                        groups = emptyList(),
                        timeline = emptyList(),
                        totalCount = 0,
                    ),
                    connectionError = PermissionDeniedError(),
                    deniedAccess = true,
                ),
            )
            add(
                base.copy(
                    name = "library-error-${tone(dark)}",
                    state = base.state.copy(
                        groups = emptyList(),
                        timeline = emptyList(),
                        error = StorageError(),
                    ),
                ),
            )
            add(
                base.copy(
                    name = "library-startup-error-${tone(dark)}",
                    state = base.state.copy(
                        groups = emptyList(),
                        timeline = emptyList(),
                    ),
                    startupFailure = true,
                ),
            )
            val desktop = case(DESKTOP, dark, Locale.ENGLISH, 2f)
            add(
                desktop.copy(
                    name = "library-empty-filter-${tone(dark)}",
                    state = desktop.state.copy(
                        groups = emptyList(),
                        timeline = emptyList(),
                        filter = LibraryFilter.Videos,
                    ),
                ),
            )
        }
    }

    val videos = case(DESKTOP, false, russian, 1f).copy(
        name = "library-desktop-light-videos",
        state = LibraryVisualFixtures.state(LibraryFilter.Videos),
    )

    private fun case(width: Int, dark: Boolean, locale: Locale, scale: Float): LibraryVisualCase {
        val desktop = width == DESKTOP
        val name = when {
            width == PHONE && locale == russian && scale == 1f -> "library-phone-${tone(dark)}"
            desktop && locale == russian && scale == 1f -> "library-desktop-${tone(dark)}"
            width == PHONE && locale == Locale.ENGLISH && scale == 2f -> "library-phone-${tone(dark)}-en-200"
            else -> "library-$width-${tone(dark)}-${locale.language}-${(scale * 100).toInt()}"
        }
        return LibraryVisualCase(
            name,
            width,
            if (desktop) DESKTOP_HEIGHT else MOBILE_HEIGHT,
            if (desktop) PixroostFormFactor.Desktop else PixroostFormFactor.Mobile,
            dark,
            scale,
            locale,
        )
    }

    private fun tone(dark: Boolean): String = if (dark) "dark" else "light"
}

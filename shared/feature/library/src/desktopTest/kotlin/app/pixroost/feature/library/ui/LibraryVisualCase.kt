package app.pixroost.feature.library.ui

import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryFilter
import java.util.Locale

internal data class LibraryVisualCase(
    val name: String,
    val width: Int,
    val height: Int,
    val formFactor: PixroostFormFactor,
    val dark: Boolean,
    val fontScale: Float = 1f,
    val locale: Locale = Locale.forLanguageTag("ru-RU"),
    val state: LibraryFeedState = LibraryVisualFixtures.state(LibraryFilter.All),
    val limitedAccess: Boolean = false,
    val isSynchronizing: Boolean = false,
    val connectionError: AppError? = null,
    val deniedAccess: Boolean = false,
    val startupFailure: Boolean = false,
)

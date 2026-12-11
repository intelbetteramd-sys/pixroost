package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostSpacing

internal fun libraryGridPadding(phone: Boolean, desktop: Boolean): PaddingValues = PaddingValues(
    horizontal = when {
        desktop -> LibraryGridConstants.DESKTOP_CONTENT_PADDING
        phone -> 0.dp
        else -> PixroostSpacing.space16
    },
)

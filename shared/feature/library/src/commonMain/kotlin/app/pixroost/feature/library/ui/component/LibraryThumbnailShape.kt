package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun libraryThumbnailShape(): Shape =
    if (PixroostTokens.formFactor == PixroostFormFactor.Desktop) PixroostTokens.shapes.small else RectangleShape

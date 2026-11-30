package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun SourceMarkLetter(letter: String, color: Color, thumbnail: Boolean, desktop: Boolean) {
    val bodyStrong = PixroostTokens.typography.bodyStrong
    val fontSize = when {
        !thumbnail -> bodyStrong.fontSize
        desktop -> SourceMarkConstants.DESKTOP_THUMBNAIL_LETTER_SIZE.sp
        else -> SourceMarkConstants.MOBILE_THUMBNAIL_LETTER_SIZE.sp
    }
    // These letters are pictograms in fixed circles. The visible source name follows the user's font scale.
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density)) {
        BasicText(
            text = letter,
            style = bodyStrong.copy(color = color, fontSize = fontSize, lineHeight = TextUnit.Unspecified),
            maxLines = 1,
        )
    }
}

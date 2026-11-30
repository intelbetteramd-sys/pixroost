package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.model.SourceMarkKind

/**
 * A decorative mark for a source. Supply the source name in the surrounding UI.
 * Use [thumbnail] over media, and use [SourceMarkKind.Folder] in desktop UI.
 */
@Composable
fun SourceMark(kind: SourceMarkKind, modifier: Modifier = Modifier, thumbnail: Boolean = false) {
    val colors = PixroostTokens.colors
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val diameter = when {
        thumbnail -> SourceMarkConstants.THUMBNAIL_SIZE
        desktop -> SourceMarkConstants.DESKTOP_SIZE
        else -> SourceMarkConstants.MOBILE_SIZE
    }
    val background = when {
        thumbnail -> Color.White
        kind == SourceMarkKind.Archive -> colors.lampTint
        else -> colors.tonal
    }
    val foreground = if (thumbnail) SourceMarkConstants.THUMBNAIL_INK else colors.onTonal
    val outline = if (thumbnail) {
        Modifier.drawBehind {
            drawCircle(
                color = SourceMarkConstants.THUMBNAIL_OUTLINE,
                radius = size.minDimension / 2 + SourceMarkConstants.THUMBNAIL_OUTLINE_WIDTH.dp.toPx(),
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(diameter.dp)
            .clearAndSetSemantics { hideFromAccessibility() }
            .then(outline)
            .background(background, PixroostTokens.shapes.round),
        contentAlignment = Alignment.Center,
    ) {
        SourceMarkGlyph(kind = kind, color = foreground, thumbnail = thumbnail, desktop = desktop)
    }
}

package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.model.StatusBadgeTone

/** A passive status label with an optional decorative leading [icon]. [tone] selects its appearance. */
@Composable
fun StatusBadge(
    text: String,
    tone: StatusBadgeTone,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
) {
    val colors = PixroostTokens.colors
    val shape = PixroostTokens.shapes.plate
    val caption = PixroostTokens.typography.caption
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val minHeight = if (desktop) StatusBadgeConstants.DESKTOP_MIN_HEIGHT else StatusBadgeConstants.MOBILE_MIN_HEIGHT
    val horizontalPadding = if (desktop) {
        StatusBadgeConstants.DESKTOP_HORIZONTAL_PADDING
    } else {
        StatusBadgeConstants.MOBILE_HORIZONTAL_PADDING
    }
    val palette = StatusBadgePalette.from(tone, colors)
    val outline = if (palette.outlined) {
        Modifier.border(StatusBadgeConstants.OUTLINE_WIDTH.dp, colors.outline, shape)
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .heightIn(min = minHeight.dp)
            .background(palette.background, shape)
            .then(outline)
            .padding(horizontal = horizontalPadding.dp, vertical = StatusBadgeConstants.VERTICAL_PADDING.dp),
        horizontalArrangement = Arrangement.spacedBy(StatusBadgeConstants.ICON_GAP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(StatusBadgeConstants.ICON_SIZE.dp)
                    .clearAndSetSemantics { hideFromAccessibility() },
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides palette.foreground) { icon() }
            }
        }
        Text(
            text = text,
            color = palette.foreground,
            style = caption.copy(
                fontWeight = if (tone == StatusBadgeTone.Neutral) FontWeight.Normal else FontWeight.SemiBold,
                lineHeight = caption.fontSize * StatusBadgeConstants.LINE_HEIGHT_RATIO,
            ),
        )
    }
}

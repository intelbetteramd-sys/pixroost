package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.LabeledIconButton
import kotlin.time.Instant

@Composable
internal fun LibraryViewerTitle(
    title: String,
    closeLabel: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    closeModifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    takenAt: Instant? = null,
) {
    val heading = PixroostTokens.typography.heading
    val firstLine = with(LocalDensity.current) { heading.lineHeight.roundToPx() }
    // Align the target with the first line even when the name wraps or a date appears below it.
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12)) {
        LabeledIconButton(
            closeLabel,
            onClose,
            closeModifier.alignBy { it.measuredHeight / 2 },
        ) { LibraryCloseIcon() }
        Column(
            Modifier.weight(1f).alignBy { minOf(it.measuredHeight, firstLine) / 2 },
            verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
        ) {
            Text(
                title,
                style = heading,
                color = PixroostTokens.colors.text,
                maxLines = maxLines,
                overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
            )
            LibraryPhotoDate(takenAt)
        }
    }
}

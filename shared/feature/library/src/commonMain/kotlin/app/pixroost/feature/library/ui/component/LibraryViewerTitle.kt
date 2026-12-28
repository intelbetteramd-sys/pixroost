package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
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
    val firstLineCenter = remember { HorizontalAlignmentLine(::minOf) }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12)) {
        LabeledIconButton(
            closeLabel,
            onClose,
            closeModifier.alignBy { it.measuredHeight / 2 },
        ) { LibraryCloseIcon() }
        Column(
            Modifier.weight(1f).alignBy(firstLineCenter),
            verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
        ) {
            Text(
                title,
                modifier = Modifier.layout { measurable, constraints ->
                    val text = measurable.measure(constraints)
                    // Measure the actual line box: Android scales text nonlinearly. Exclude extra lines
                    // using their baseline distance, and publish the anchor only from the title, not the date.
                    val lineHeight = text.height - (text[LastBaseline] - text[FirstBaseline])
                    layout(text.width, text.height, mapOf(firstLineCenter to lineHeight / 2)) {
                        text.placeRelative(0, 0)
                    }
                },
                style = heading,
                color = PixroostTokens.colors.text,
                maxLines = maxLines,
                overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
            )
            LibraryPhotoDate(takenAt)
        }
    }
}
